package dev.santalera;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

/** Change durability at the original wear boundary. Do not simulate a second damage event. */
public final class Fracture {
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.FEET,EquipmentSlot.LEGS,EquipmentSlot.CHEST,EquipmentSlot.HEAD};
    static boolean sword(DamageSource src){
        return src.getDirectEntity() instanceof LivingEntity a && !(a instanceof Ivory) && a.getMainHandItem().is(BoneGear.SWORD.get())
            && (src.is(DamageTypes.PLAYER_ATTACK) || src.is(DamageTypes.MOB_ATTACK) || src.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
    }
    static void block(LivingShieldBlockEvent e){
        if(!e.getBlocked() || !sword(e.getDamageSource()))return;
        float damage=e.shieldDamage();
        if(damage<3)return;
        // Player.hurtCurrentlyUsedShield adds one after flooring.
        int wear=(1+(int)damage)*5;
        if(e.getEntity() instanceof Player)e.setShieldDamage(wear-1);
        else if(!e.getEntity().level().isClientSide()){
            var defender=e.getEntity();
            defender.getUseItem().hurtAndBreak(wear,defender,LivingEntity.getSlotForHand(defender.getUsedItemHand()));
            e.setShieldDamage(0);
        }
    }
    public static boolean wear(LivingEntity target,DamageSource source,float damage){
        if(!sword(source) || damage<=0 || source.is(DamageTypeTags.BYPASSES_ARMOR) || target.level().isClientSide())return false;
        if(BoneRules.frontWear(target,source,damage))return true;
        CommonHooks.onArmorHurt(source,SLOTS,5*Math.max(1,(int)(damage/4)),target);
        return true;
    }
}
