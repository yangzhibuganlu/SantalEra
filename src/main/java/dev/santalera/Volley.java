package dev.santalera;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.UUID;

/** A spot report carries a position, never a moving target or a reference to another level. */
final class Volley {
    record Mark(UUID enemy,Vec3 point,long time){}
    record Path(Vec3 start,Vec3 velocity,int ticks,boolean high){}
    static Mark observe(Ivory s,LivingEntity v){
        return new Mark(v.getUUID(),v.position().add(0,v.getBbHeight()*.56,0),s.level().getGameTime());
    }
    static Mark report(Ivory s){
        if(!s.bow() || !Formation.member(s))return null;
        var world=(ServerLevel)s.level();
        var plan=Orders.plan(s);
        long now=world.getGameTime();
        Mark best=null;
        // When several sight reports are equally fresh, let neighbouring pairs
        // cover different positions. Nothing here reads an unseen target's position.
        var choices=new java.util.TreeMap<UUID,Mark>();
        for(Ivory scout:world.getEntitiesOfClass(Ivory.class,s.getBoundingBox().inflate(112),m->m.isAlive() && Formation.same(m,s))){
            var m=scout.seen;
            if(m==null || now-m.time>=60 || s.distanceToSqr(m.point)>72*72 || best!=null && best.time>m.time)continue;
            if(plan.pin()!=null && !plan.pin().equals(m.enemy))continue;
            if(world.getEntity(m.enemy) instanceof LivingEntity target && Orders.eligible(s,target,plan)){
                if(best==null || m.time>best.time)choices.clear();
                best=m;choices.put(m.enemy,m);
            }
        }
        if(choices.size()<2)return best;
        int pair=Math.floorDiv(s.getId(),2);
        return new java.util.ArrayList<>(choices.values()).get(Math.floorMod(pair,choices.size()));
    }
    static Path solve(Ivory s,Vec3 at,boolean high){
        var from=s.position().add(0,s.muzzle(high),0);
        // At close quarters the grid converges on the upper chest to preserve
        // clearance over kneeling ranks. Never correct a projectile after launch.
        var delta=at.subtract(from);
        if(s.company()==12 && delta.horizontalDistance()<16 && delta.y>-.86 && delta.y<.15)
            delta=delta.add(0,.49,0);
        // Integer flight time makes the end coincide with an actual collision check.
        int ticks=high?(int)Math.ceil(Math.sqrt(52*Math.max(8,delta.horizontalDistance()))):
            Math.max(1,(int)Math.ceil(delta.length()/3.42));
        double sum=(1-Math.pow(.99,ticks))/.01;
        double g=s.gun()?.028:.05;
        Vec3 v=delta.add(0,g*100*(ticks-sum),0).scale(1/sum);
        if(v.length()>3.88)return null;
        var pos=from;var step=v;
        for(int i=0;i<ticks;i++){
            var end=pos.add(step);
            if(!s.level().hasChunksAt(BlockPos.containing(pos),BlockPos.containing(end)) ||
                s.level().clip(new ClipContext(pos,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,s)).getType()!=HitResult.Type.MISS)return null;
            pos=end;step=step.scale(.99).add(0,-g,0);
        }
        return new Path(from,v,ticks,high);
    }
    static Path aim(Ivory s,Vec3 at){
        double range=at.subtract(s.position()).horizontalDistance();
        boolean rear=s.company()==11 && !s.isPassenger() && s.depth()>0 && s.depth()<5;
        if(s.bow() && (range>=(s.action()==Soldier.Action.LOB?32:36) || rear && range>10))return solve(s,at,true);
        var path=solve(s,at,false);
        if(path!=null || !s.bow() || s.company()==12 || s.company()==11 && s.depth()>=5)return path;
        return solve(s,at,true);
    }
    static Vec3 disperse(Ivory s,Path path){
        double theta=s.getRandom().nextDouble()*Math.PI*2;
        double radius=Math.sqrt(s.getRandom().nextDouble());
        var v=path.velocity;
        var side=new Vec3(v.z,0,-v.x).normalize();
        if(s.gun()){
            var up=v.cross(side).normalize();
            double r=radius*v.length()*Math.tan(Math.toRadians(10));
            return v.add(side.scale(Math.cos(theta)*r)).add(up.scale(Math.sin(theta)*r)).normalize().scale(v.length());
        }
        double r=radius*v.horizontalDistance()*(path.high?4:1.8)/60;
        return v.add(side.scale(Math.cos(theta)*r)).add((path.high?new Vec3(v.x,0,v.z).normalize():new Vec3(0,1,0)).scale(Math.sin(theta)*r));
    }
    static boolean launch(Ivory s,Path path){
        var world=(ServerLevel)s.level();
        Projectile shot;
        if(s.gun()){
            shot=new BoneShot(world,s);
            shot.getPersistentData().putBoolean("santalera:gunner",true);
            var smoke=path.start.add(path.velocity.normalize().scale(1.15));
            world.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,smoke.x,smoke.y,smoke.z,6,.13,.06,.13,.02);
            world.sendParticles(ParticleTypes.FLAME,smoke.x,smoke.y,smoke.z,5,.08,.07,.08,.03);
            s.playSound(SoundEvents.GENERIC_EXPLODE.value(),.85F,1.65F);
        }else{
            var arrow=new Arrow(world,s,new ItemStack(Items.ARROW),null);
            arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
            arrow.getPersistentData().putFloat(BoneBow.DRAWN,path.high?4:6);
            arrow.getPersistentData().putBoolean("santalera:volley",true);
            shot=arrow;
            s.playSound(SoundEvents.SKELETON_SHOOT,1,.86F+s.getRandom().nextFloat()*.2F);
        }
        shot.setPos(path.start);
        var v=disperse(s,path);
        shot.shoot(v.x,v.y,v.z,(float)v.length(),0);
        return world.addFreshEntity(shot);
    }
}
