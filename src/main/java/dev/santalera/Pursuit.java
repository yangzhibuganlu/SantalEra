package dev.santalera;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** Short-lived movement orders for melee engagements. Never a source of attack targets. */
final class Pursuit {
    private BlockPos lastSeen, planned;
    private int expires, replan, sampleAt, retry, enemy;
    private Vec3 sample;
    private double pace;
    private boolean investigating;
    boolean investigating(){return investigating;}

    // Use only the horizontal arrival direction, never the hidden shooter's position.
    void incoming(Soldier feet, Vec3 velocity){
        if(!feet.inCompany() || feet.isPassenger() || feet.escort || feet.stunned()
            || Orders.fixed(feet) || Orders.plan(feet).quiet() || Formation.searching(feet)
            || feet.getTarget()!=null && feet.hasLineOfSight(feet.getTarget())
            || lastSeen!=null && feet.tickCount<expires && (!investigating || feet.tickCount<expires-100)
            || velocity.horizontalDistanceSqr()<.0001)return;
        var axis=velocity.multiply(-1,0,-1).normalize();
        var side=new Vec3(-axis.z,0,axis.x);
        var l=feet.level();
        // Prefer the upper terrace when hit by plunging fire. Vanilla pathfinding
        // still has to find stairs; air, leaves and solid walls aren't waypoints.
        for(int d=23;d>=8;d-=5)for(int flank:new int[]{0,-3,3}){
            var at=BlockPos.containing(feet.position().add(axis.scale(d)).add(side.scale(flank)));
            if(!l.hasChunkAt(at))continue;
            for(int y=velocity.y<-.08?16:5;y>=-3;y--){
                var cell=at.above(y);
                var floor=l.getBlockState(cell.below());
                if(!floor.isFaceSturdy(l,cell.below(),net.minecraft.core.Direction.UP)
                    || floor.is(net.minecraft.tags.BlockTags.LEAVES) || !l.getFluidState(cell).isEmpty()
                    || !l.getBlockState(cell).isAir() || !l.getBlockState(cell.above()).isAir())continue;
                clear();investigating=true;lastSeen=cell;
                expires=feet.tickCount+220;pace=1.04;
                return;
            }
        }
    }
    private Path route;

    void clear(){
        investigating=false;lastSeen=planned=null;
        sample=null;route=null;
        expires=replan=sampleAt=retry=0;
    }

    void approach(Soldier feet,LivingEntity target,double speed){
        if(!feet.inCompany() || feet.isPassenger() || Orders.fixed(feet) || Orders.plan(feet).quiet())return;
        var observer=feet.getFirstPassenger() instanceof Ivory rider?rider:feet;
        if(!observer.hasLineOfSight(target))return;
        if(investigating || enemy!=target.getId())clear();
        // Use the ground occupied by a visible riding pair, not the rider's elevated feet.
        lastSeen=target.getRootVehicle().blockPosition();
        enemy=target.getId();
        expires=feet.tickCount+(Math.abs(feet.getY()-lastSeen.getY())>=7?260:160);
        pace=speed;
        steer(feet);
    }

    boolean resume(Soldier feet){
        if(lastSeen==null)return false;
        var observer=feet.getFirstPassenger() instanceof Ivory rider?rider:feet;
        var chief=Formation.lead(observer);
        double tether=feet instanceof Ivory i && i.horse()?46:feet instanceof Ivory?36:28;
        var order=Orders.plan(observer);
        // Check liveness only. Never read the hidden enemy's position or set a target.
        var original=investigating?null:feet.level().getEntity(enemy);
        if(feet.tickCount>=expires || !feet.inCompany() || feet.isPassenger()
            || !investigating && (original==null || !original.isAlive()) || !feet.level().hasChunkAt(lastSeen)
            || order.quiet() || Orders.fixed(observer) || Orders.fixed(feet)
            || observer.escort || Formation.searching(observer) || observer.stunned()
            || chief!=null && chief!=observer && feet.position().subtract(chief.position()).horizontalDistanceSqr()>tether*tether
            || lastSeen.closerToCenterThan(feet.position(),1.4)){
            if(feet.getNavigation().getPath()==route)feet.getNavigation().stop();
            clear();return false;
        }
        steer(feet);
        return true;
    }

    private void steer(Soldier s){
        var nav=s.getNavigation();
        int now=s.tickCount;
        if(!s.level().hasChunkAt(lastSeen))return;
        boolean stuck=false;
        if(now>=sampleAt){
            stuck=sample!=null && sample.distanceToSqr(s.position())<.16 && !lastSeen.closerToCenterThan(s.position(),2);
            sample=s.position();sampleAt=now+25;
        }
        // Keep an existing detour even if the enemy shifts slightly or the
        // next bend initially takes us farther from the enemy.
        boolean moved=planned==null || !planned.closerThan(lastSeen,2);
        if(!stuck && !nav.isDone() && route==nav.getPath() && (!moved || now<replan))return;
        if((!stuck && now<retry) || (!s.onGround() && !s.isInWater()))return;
        if(stuck || nav.getPath()!=route)nav.stop();
        int phase=Math.floorMod(s.getId(),5);
        planned=lastSeen;replan=now+9+phase;
        var path=nav.createPath(planned,0);
        if(path==null || !path.canReach() || stuck){
            // The nearest node on a partial path may be directly below the
            // target. Search for an approach on the same terrace, with a
            // larger but bounded node budget. Never request chunk tickets.
            var goals=new HashSet<BlockPos>();
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                var cell=planned.offset(dx,0,dz);
                var l=s.level();
                if(!l.hasChunkAt(cell) || l.getBlockState(cell.below()).getCollisionShape(l,cell.below()).isEmpty()
                        || !l.getFluidState(cell).isEmpty() || !l.getBlockState(cell).getCollisionShape(l,cell).isEmpty())continue;
                goals.add(cell);
            }
            if(!goals.isEmpty()){
                nav.stop();
                nav.setMaxVisitedNodesMultiplier(2);
                try{
                    var alternate=nav.createPath(goals,0);
                    if(alternate!=null && alternate.canReach())path=alternate;
                }finally{nav.resetMaxVisitedNodesMultiplier();}
            }
        }
        retry=now+(path==null || !path.canReach()?25+phase:4);
        if(path==null || path.getNodeCount()<1)return;
        nav.moveTo(path,pace);route=nav.getPath();
    }
}
