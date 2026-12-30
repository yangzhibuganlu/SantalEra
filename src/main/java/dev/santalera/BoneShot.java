package dev.santalera;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

final class BoneShot extends ThrowableItemProjectile {
    BoneShot(EntityType<? extends BoneShot> type,Level world){super(type,world);}
    BoneShot(Level world,LivingEntity user){
        super(BoneGear.SHOT.get(),user,world);
        var forward=user.getLookAngle().normalize();
        var right=Vec3.directionFromRotation(0,user.getYRot()+90);
        var up=forward.cross(right).normalize();
        double theta=random.nextDouble()*Math.PI*2;
        double radius=Math.tan(Math.toRadians(BoneRules.SPREAD))*Math.sqrt(random.nextDouble());
        var vector=forward.add(right.scale(radius*Math.cos(theta))).add(up.scale(radius*Math.sin(theta)));
        shoot(vector.x,vector.y,vector.z,4.8F,0);
    }
    @Override protected Item getDefaultItem(){return BoneGear.ROUND.get();}
    @Override protected double getDefaultGravity(){return .028;}
    @Override protected boolean canHitEntity(Entity e){
        if(getOwner() instanceof Soldier s && e instanceof Soldier other && s.comrade(other))return false;
        return super.canHitEntity(e);
    }
    static final int PLAYER_DAMAGE=18;
    @Override public void tick(){
        if(tickCount>180 || !BoneBow.loaded(this)){discard();return;}
        super.tick();
        if(level().isClientSide())level().addParticle(ParticleTypes.SMOKE,getX(),getY(),getZ(),0,.004,0);
    }
    @Override protected void onHitEntity(EntityHitResult hit){
        if(!(level() instanceof ServerLevel))return;
        var target=hit.getEntity();
        var source=damageSources().thrown(this,getOwner());
        if(target.isInvulnerableTo(source))return;
        if(target instanceof Soldier defender && defender.covers(position(),getDeltaMovement())
                && BoneRules.intercept(this,defender)){
            defender.restShield();return;
        }
        target.hurt(source,getPersistentData().getBoolean("santalera:gunner")?10:PLAYER_DAMAGE);
    }
    @Override protected void onHit(HitResult hit){
        super.onHit(hit);
        if(level() instanceof ServerLevel world){
            var v=hit.getLocation();
            world.sendParticles(ParticleTypes.CRIT,v.x,v.y,v.z,5,.08,.08,.08,.08);
            discard();
        }
    }
}
