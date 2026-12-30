package dev.santalera;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Local suggestions for formation movement. Never move an entity by teleporting it. */
final class March {
    private static final int[] HEIGHTS={0,1,-1};
    private static final int[][] NEAR={{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1},
        {2,0},{-2,0},{0,2},{0,-2}};
    private static boolean supported(Soldier s,BlockPos floor){
        var l=s.level();
        return l.hasChunkAt(floor) && l.getBlockState(floor).isFaceSturdy(l,floor,Direction.UP);
    }
    private static Vec3 landing(Soldier s,Vec3 point){
        var foot=BlockPos.containing(point);
        var l=s.level();
        if(!l.hasChunksAt(foot.offset(-1,0,-1),foot.offset(1,0,1)))return null;
        for(int dy:HEIGHTS){
            var cell=foot.above(dy);
            if(!supported(s,cell.below()) || !l.getFluidState(cell).isEmpty())continue;
            var dest=new Vec3(point.x,cell.getY(),point.z);
            var box=s.getBoundingBox().move(dest.subtract(s.position())).deflate(.001);
            if(s.getFirstPassenger() instanceof Soldier rider)box=box.expandTowards(0,rider.getBbHeight(),0);
            if(!l.getBlockCollisions(s,box).iterator().hasNext())return dest;
        }
        return null;
    }
    static Vec3 slot(Soldier s,Vec3 ideal){
        Vec3 spot=landing(s,ideal);
        if(spot!=null)return spot;
        // Look along the moving file first. A bank behind the soldier would
        // leave it waiting at the lip until the captain cleared the whole pit.
        var chief=Formation.lead(s);
        if(chief!=null){
            var motion=chief.getRootVehicle().getDeltaMovement().multiply(1,0,1);
            if(motion.horizontalDistanceSqr()>.00012){
                var forward=motion.normalize();
                var side=new Vec3(-forward.z,0,forward.x);
                if(side.dot(chief.position().subtract(ideal))<0)side=side.reverse();
                var ahead=ideal.add(forward.scale(.9));
                for(int i=1;i<=4;i++){
                    var bank=landing(s,ahead.add(side.scale(i)));
                    if(bank!=null)return bank;
                    bank=landing(s,ahead.subtract(side.scale(i)));
                    if(bank!=null)return bank;
                }
            }
        }
        // If no lateral step works, favor a nearby bank on the approaching side.
        double best=Double.MAX_VALUE;
        for(var delta:NEAR){
            var candidate=ideal.add(delta[0],0,delta[1]);
            double cost=candidate.distanceToSqr(ideal)+.16*candidate.distanceToSqr(s.position());
            if(cost>=best)continue;
            var bank=landing(s,candidate);
            if(bank!=null){spot=bank;best=cost;}
        }
        return spot==null?s.position():spot;
    }
    // Protect against inertia, a diagonal path shortcut or a direct steering command.
    // A one-block descent is still legal. Do not cancel falling or knockback.
    static Vec3 edge(Soldier s,Vec3 step){
        if(!s.onGround() || s.hurtTime>0 || step.y>0 || step.horizontalDistanceSqr()<1e-7
                || s.isPassenger() || s.isInWater())return step;
        double x=s.getX(),z=s.getZ();
        if(footing(s,x+step.x,z+step.z))return step;
        // A wide mob on a staircase can already stand on the next step with
        // its centre still over the lower terrace. Permit motion *onto* the
        // support, never use the trailing hooves to walk off a drop.
        if(s.getBbWidth()>1 && !footing(s,x,z)){
            double edge=s.getBbWidth()*.5-.02;
            for(int sx=-1;sx<=1;sx++)for(int sz=-1;sz<=1;sz++){
                if(sx*step.x+sz*step.z<=0)continue;
                var floor=BlockPos.containing(x+step.x+sx*edge,s.getY()-.05,z+step.z+sz*edge);
                if(supported(s,floor))return step;
            }
        }
        boolean slideX=step.x!=0 && footing(s,x+step.x,z);
        boolean slideZ=step.z!=0 && footing(s,x,z+step.z);
        if(slideX && (!slideZ || Math.abs(step.x)>Math.abs(step.z)))return new Vec3(step.x,step.y,0);
        if(slideZ)return new Vec3(0,step.y,step.z);
        return new Vec3(0,step.y,0);
    }
    private static boolean footing(Soldier s,double x,double z){
        var pos=BlockPos.containing(x,s.getY()+.01,z);
        var l=s.level();
        if(!l.hasChunkAt(pos))return false;
        // Collision shapes include stairs, slabs and paths that lack a sturdy top face.
        for(int i=0;i<=2;i++){
            var p=pos.below(i);
            if(!l.getBlockState(p).getCollisionShape(l,p).isEmpty())return true;
        }
        return false;
    }
    // Steer toward parallel lanes instead of sending all ranks to a single entity.
    static Vec3 advance(Soldier s,Vec3 target,double standoff){
        var chief=Formation.lead(s);
        var base=chief==null?s.position():chief.getRootVehicle().position();
        var bearing=target.subtract(base).multiply(1,0,1);
        var own=target.subtract(s.position()).multiply(1,0,1);
        // When the front has passed an enemy or climbed onto another terrace,
        // its bearing can send the rear files to the wrong side of the cliff.
        if(bearing.lengthSqr()<16 || bearing.dot(own)<.65*bearing.length()*own.length())bearing=own;
        var dir=bearing.normalize();
        var tag=s.getPersistentData();
        double side=Mth.clamp(tag.getFloat("Side"),-7,7);
        double depth=Mth.clamp(tag.getFloat("Forward")*.65,-4,4);
        double distance=Math.min(standoff-depth,standoff+1);
        var dest=target.subtract(dir.scale(distance)).add(-dir.z*side,0,dir.x*side);
        if(s.distanceToSqr(dest)<4 || dest.subtract(s.position()).dot(own)<0)
            dest=target.subtract(own.normalize().scale(standoff));
        return spread(s,dest);
    }
    // A small preference, never a spacing requirement or a reason to interrupt a shot.
    static Vec3 spread(Soldier s,Vec3 goal){
        if(!s.inCompany() || !s.gunner() || s.isPassenger())return goal;
        if(s.tickCount>=s.spaceCheck){
            s.spaceCheck=s.tickCount+6;
            Vec3 out=Vec3.ZERO;
            for(var n:s.level().getEntitiesOfClass(Soldier.class,s.getBoundingBox().inflate(1.65,.25,1.65),
                    n->n!=s && n.isAlive() && n.gunner() && !n.isPassenger() && Formation.same(s,n))){
                var away=s.position().subtract(n.position()).multiply(1,0,1);
                double gap=away.length();
                if(gap>=1.65)continue;
                if(gap<.01)away=new Vec3(s.getId()<n.getId()?1:-1,0,0);
                out=out.add(away.normalize().scale(1.65-gap));
            }
            s.spacing=out.lengthSqr()>1?out.normalize():out;
        }
        if(s.spacing.lengthSqr()<.025)return goal;
        var adjusted=goal.add(s.spacing);
        return landing(s,adjusted)==null?goal:adjusted;
    }
}
