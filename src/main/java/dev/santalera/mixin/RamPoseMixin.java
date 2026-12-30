package dev.santalera.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.model.AnimationUtils;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AnimationUtils.class)
abstract class RamPoseMixin {
    @ModifyExpressionValue(method="animateCrossbowCharge",at=@At(value="INVOKE",
        target="Lnet/minecraft/world/item/CrossbowItem;getChargeDuration(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)I"))
    private static int santalera$ramTime(int original,@Local(argsOnly=true) LivingEntity user){
        return dev.santalera.Client.chargeTime(user,original);
    }
}
