package dev.santalera;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

final class BoneBow extends BowItem {
    static final String DRAWN="santalera:longbowDamage";
    static final int MAX_HIT=12;
    static final float SPEED=3.65F;
    BoneBow(){super(new Properties().durability(1200));}
    @Override public boolean isValidRepairItem(ItemStack tool,ItemStack material){return false;}
    @Override public int getDefaultProjectileRange(){return 48;}
    @Override public void releaseUsing(ItemStack stack,Level level,LivingEntity entity,int left){
        if(!(entity instanceof Player player))return;
        var ammo=player.getProjectile(stack);
        int ticks=EventHooks.onArrowLoose(stack,level,player,getUseDuration(stack,player)-left,!ammo.isEmpty());
        if(ticks<=0 || ammo.isEmpty() || !(level instanceof ServerLevel world))return;
        float power=BoneRules.draw(ticks);
        if(power<.1F)return;
        var arrows=draw(stack,ammo,player);
        if(arrows.isEmpty())return;
        shoot(world,player,player.getUsedItemHand(),stack,arrows,power*SPEED,.65F,false,null);
        world.playSound(null,player.getX(),player.getY(),player.getZ(),SoundEvents.ARROW_SHOOT,SoundSource.PLAYERS,1,.73F+.3F*power);
        player.awardStat(Stats.ITEM_USED.get(this));
    }
    @Override protected void shootProjectile(LivingEntity user,Projectile projectile,int index,float speed,float spread,float angle,LivingEntity target){
        super.shootProjectile(user,projectile,index,speed,spread,angle,target);
        if(projectile instanceof AbstractArrow arrow){
            // Both spawn and velocity packets clamp each component to +/-3.9.
            // Preserve aim when sprinting or falling adds velocity above the wire limit.
            Vec3 v=arrow.getDeltaMovement();
            double peak=Math.max(Math.abs(v.y),Math.max(Math.abs(v.x),Math.abs(v.z)));
            if(peak>3.89)arrow.setDeltaMovement(v.scale(3.89/peak));
            // Capture charge at release, not the residual velocity on collision.
            var bow=arrow.getWeaponItem();
            var power=user.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.POWER);
            int level=bow==null?0:bow.getEnchantmentLevel(power);
            float bonus=level>0?.5f*(level+1):0;
            arrow.getPersistentData().putFloat(DRAWN,(MAX_HIT+bonus)*Math.min(1,speed/SPEED));
            arrow.setCritArrow(false);
        }
    }
    static boolean loaded(Projectile shot){
        if(!(shot.level() instanceof ServerLevel level))return true;
        var box=shot.getBoundingBox().expandTowards(shot.getDeltaMovement()).inflate(.01);
        return level.hasChunksAt(net.minecraft.core.BlockPos.containing(box.minX,box.minY,box.minZ),
            net.minecraft.core.BlockPos.containing(box.maxX,box.maxY,box.maxZ));
    }
    static void checkFlight(EntityTickEvent.Pre event){
        if(event.getEntity() instanceof AbstractArrow arrow && arrow.getPersistentData().contains(DRAWN)
                && !loaded(arrow)){arrow.discard();event.setCanceled(true);}
    }
}
