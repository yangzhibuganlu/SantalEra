package dev.santalera;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import static dev.santalera.SantalEra.*;

final class Arms {
    static final int ARROW_DAMAGE=8, ROT_DAMAGE=9;
    static final int LOAD = 36, PLAYER_LOAD=24;
    static final String POWER = "santalera:power", VENOM = "santalera:venom";
    static void tune(AbstractArrow a, int damage, int poison) {
        a.getPersistentData().putInt(POWER, damage);
        a.getPersistentData().putInt(VENOM, poison);
        a.setCritArrow(false);
    }
    static class RotArrow extends ArrowItem {
        RotArrow() { super(new Properties()); }
        @Override public Projectile asProjectile(Level l,net.minecraft.core.Position pos,ItemStack ammo,net.minecraft.core.Direction dir) {
            return new CarrionBolt(l,pos,ammo);
        }
        @Override public AbstractArrow createArrow(Level level, ItemStack ammo, LivingEntity owner, ItemStack weapon) {
            var arrow = new CarrionBolt(level, owner, ammo, weapon);
            boolean special = weapon != null && weapon.is(BOW.get());
            tune(arrow, special ? ROT_DAMAGE : 3, special ? 80 : 60);
            return arrow;
        }
    }
    static class RustBow extends CrossbowItem {
        RustBow() { super(new Properties().durability(1200)); }
        @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return ticks(stack,user)+3; }
        static int ticks(ItemStack stack,LivingEntity user){
            return user instanceof Player?Math.max(1,Math.round(PLAYER_LOAD*getChargeDuration(stack,user)/25f)):LOAD;
        }
        @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
            if (getUseDuration(stack,user) - left >= ticks(stack,user)) super.releaseUsing(stack,level,user,getUseDuration(stack,user)-getChargeDuration(stack,user));
        }
        @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
            int elapsed = getUseDuration(stack,user) - left;
            int vanilla = getChargeDuration(stack,user);
            super.onUseTick(level,user,stack,getUseDuration(stack,user) - elapsed * vanilla / ticks(stack,user));
        }
        @Override protected void shootProjectile(LivingEntity user, Projectile p, int index, float speed,
                                                  float spread, float angle, LivingEntity target) {
            super.shootProjectile(user,p,index,speed,spread,angle,target);
            p.getPersistentData().putBoolean(RUST_SHOT,true);
            if(p instanceof AbstractArrow a){
                if(!a.getPersistentData().contains(POWER))tune(a,ARROW_DAMAGE,0);

            }
        }
    }
    private static final String RUST_SHOT="santalera:rust_shot";
    static void essence(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event){
        var victim=event.getEntity();
        if(event.isCanceled() || !(victim.level() instanceof ServerLevel)
                || !(event.getSource().getDirectEntity() instanceof Projectile p)
                || p.getPersistentData().getBoolean("santalera:spent"))return;
        // The firing weapon travels with the projectile, even after a hand swap.
        if(p.getPersistentData().getBoolean(RUST_SHOT) ||
                p instanceof AbstractArrow a && a.getWeaponItem()!=null && a.getWeaponItem().is(BOW.get()))
            victim.spawnAtLocation(ESSENCE.get());
    }
    static boolean planted(Player p) {
        return p.isShiftKeyDown() && !p.isPassenger() && !p.isSpectator() && p.getMainHandItem().is(WALL.get())
            && !p.getCooldowns().isOnCooldown(WALL.get());
    }
    static void immobilize(PlayerTickEvent.Pre e) {
        var p = e.getEntity();
        if (planted(p)) {
            p.setSprinting(false);
            p.setDeltaMovement(0, Math.min(p.getDeltaMovement().y,0), 0);
        }
    }
    static boolean facing(LivingEntity defender, Vec3 toSource) {
        var front = Vec3.directionFromRotation(0,defender.getYRot());
        return front.dot(toSource.multiply(1,0,1).normalize()) >= Math.cos(Math.toRadians(75));
    }
    static void impact(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof AbstractArrow a) || !(e.getRayTraceResult() instanceof EntityHitResult hit)
            || !(hit.getEntity() instanceof Soldier s)) return;
        if (a.getOwner() instanceof Soldier shooter && shooter.comrade(s)) {
            e.setCanceled(true);
            return;
        }
        Vec3 v=a.getDeltaMovement();
        if(!s.covers(a.position(),v))return;
        e.setCanceled(true);
        if (!s.level().isClientSide()) {
            if(!a.getPersistentData().getBoolean("santalera:spent")){
                s.absorbArrow(a);s.restShield();
            }
            blocked(a,s);
            a.setOwner(s);
            var origin=a.position();
            var contact=s.getBoundingBox().inflate(.3).clip(origin,origin.add(v)).orElse(origin);
            a.setPos(contact);
            a.setDeltaMovement(v.multiply(1,0,1).normalize().scale(-Math.min(.105,v.horizontalDistance()*.1)).add(0,.055,0));
            a.hasImpulse = true;
            s.playSound(SoundEvents.SHIELD_BLOCK,1,.83F);
        }
    }
    private static void blocked(AbstractArrow a,LivingEntity target){
        if(a.getPersistentData().getBoolean("santalera:spent"))return;
        if(a.getOwner() instanceof Soldier shooter)shooter.deflected(target);
        a.getPersistentData().putBoolean("santalera:spent",true);
    }
    static void raised(net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent e){
        if(e.getEntity() instanceof Player p && !p.level().isClientSide() && !e.isCanceled() && e.getBlocked()
                && e.getBlockedDamage()>0 && e.getDamageSource().getDirectEntity() instanceof AbstractArrow a
                && a.getOwner() instanceof Soldier)blocked(a,p);
    }
    static void incoming(LivingIncomingDamageEvent e) {
        var source = e.getSource();
        if(source.getDirectEntity() instanceof AbstractArrow a){
            var tag=a.getPersistentData();
            if(tag.contains(BoneBow.DRAWN))e.setAmount(tag.getFloat(BoneBow.DRAWN));
            else if(tag.contains(POWER))e.setAmount(tag.getInt(POWER));
        }
        if(e.getEntity() instanceof Soldier victim && victim.brute()
                && source.getDirectEntity() instanceof Projectile && !source.is(DamageTypeTags.IS_EXPLOSION)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC))e.setAmount(e.getAmount()*.65F);
        if (!(e.getEntity() instanceof Player p) || !planted(p) || p.level().isClientSide()) return;
        if (source.getDirectEntity() instanceof Soldier s && s.bashing) {
            wear(p,5);
            return;
        }
        if (source.is(DamageTypeTags.BYPASSES_SHIELD) || source.getSourcePosition() == null) return;
        Vec3 dir = source.getDirectEntity() instanceof Projectile proj ? proj.getDeltaMovement().reverse()
                        : source.getSourcePosition().subtract(p.position());
        if (!facing(p,dir)) return;
        if (source.getDirectEntity() instanceof LivingEntity attacker && (attacker.getMainHandItem().getItem() instanceof AxeItem || attacker.getMainHandItem().is(CLEAVER.get()))) {
            p.getCooldowns().addCooldown(WALL.get(),100);
            p.playSound(SoundEvents.SHIELD_BREAK,1,.85F);
            return;
        }
        if (e.getAmount() < 10) {
            e.setCanceled(true);
            if(source.getDirectEntity() instanceof AbstractArrow a && a.getOwner() instanceof Soldier)blocked(a,p);
            wear(p,Fracture.sword(source)?5:1);
            p.playSound(SoundEvents.SHIELD_BLOCK,1,.72F);
        }
    }
    static void poison(LivingDamageEvent.Post e) {
        if(e.getNewDamage()>0 && e.getEntity() instanceof Soldier s && s.inCompany()
                && e.getSource().getDirectEntity() instanceof Projectile shot && shot.getOwner() instanceof LivingEntity source
                && !s.level().isClientSide() && Orders.eligible(s,source,Orders.plan(s)) && !s.hasLineOfSight(source)){
            var feet=s.getRootVehicle() instanceof Soldier base?base:s;
            if(!Orders.fixed(s) && !Orders.plan(s).quiet())feet.pursuit.incoming(feet,shot.getDeltaMovement());
        }
        if (e.getNewDamage()>0 && e.getSource().getDirectEntity() instanceof Player p && p.getMainHandItem().is(AXE.get())
                && e.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK))
            e.getEntity().addEffect(new MobEffectInstance(MobEffects.POISON,60,0),p);
        if (e.getNewDamage() > 0 && e.getSource().getDirectEntity() instanceof AbstractArrow a) {
            if(a.getOwner() instanceof Soldier shooter)shooter.penetrated();
            int ticks = a.getPersistentData().getInt(VENOM);
            if (ticks > 0) e.getEntity().addEffect(new MobEffectInstance(MobEffects.POISON,ticks,0),a.getOwner());
        }
    }
    private static void wear(Player p, int amount) {
        p.getMainHandItem().hurtAndBreak(amount,p,EquipmentSlot.MAINHAND);
    }
}
