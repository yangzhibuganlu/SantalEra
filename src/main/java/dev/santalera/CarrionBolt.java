package dev.santalera;

import net.minecraft.core.Position;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;
import static dev.santalera.SantalEra.*;

public final class CarrionBolt extends AbstractArrow {
    private static final DustParticleOptions MOTE = new DustParticleOptions(new Vector3f(.54F,.67F,.22F),.68F);
    CarrionBolt(EntityType<? extends CarrionBolt> type,Level level) { super(type,level); }
    CarrionBolt(Level l, LivingEntity owner, ItemStack arrow, ItemStack bow) {
        super(BOLT.get(),owner,l,arrow.copyWithCount(1),bow);
    }
    CarrionBolt(Level l, Position p,ItemStack arrow) {
        super(BOLT.get(),p.x(),p.y(),p.z(),l,arrow.copyWithCount(1),null);
        pickup=Pickup.ALLOWED;
        Arms.tune(this,3,60);
    }
    @Override protected ItemStack getDefaultPickupItem() { return new ItemStack(ARROW.get()); }
    @Override protected boolean canHitEntity(Entity target) {
        if (getOwner() instanceof Soldier shooter && target instanceof Soldier ally && shooter.comrade(ally)) return false;
        return super.canHitEntity(target);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide() && !inGround && !isRemoved())
            level().addParticle(MOTE,getX(),getY(),getZ(),0,.01,0);
    }
}
