package dev.santalera;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

final class Detonation {
    static final double RADIUS=7;
    static void explode(Soldier corpse,ServerLevel l){
        Vec3 origin=corpse.position();
        l.playSound(null,corpse.blockPosition(),SoundEvents.GENERIC_EXPLODE.value(),SoundSource.HOSTILE,2,.62F);
        l.sendParticles(ParticleTypes.EXPLOSION_EMITTER,origin.x,origin.y+1,origin.z,1,0,0,0,0);
        l.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,origin.x,origin.y+1,origin.z,160,2,.9,2,.12);
        for(var mob:l.getEntitiesOfClass(LivingEntity.class,corpse.getBoundingBox().inflate(RADIUS),LivingEntity::isAlive)){
            Vec3 diff=mob.position().subtract(origin);
            double ratio=1-diff.length()/RADIUS;
            if(ratio<=0)continue;
            float power=(float)(15*ratio);
            if(mob.getType().is(EntityTypeTags.UNDEAD)){
                mob.heal(power);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER,mob.getX(),mob.getY()+1,mob.getZ(),8,.4,.7,.4,0);
                continue;
            }else mob.hurt(l.damageSources().explosion(corpse,corpse),power);
            mob.knockback(ratio*1.4,-diff.x,-diff.z);
            mob.hurtMarked=true;
        }
    }
}
