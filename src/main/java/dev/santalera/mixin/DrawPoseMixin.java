package dev.santalera.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ItemInHandRenderer.class)
abstract class DrawPoseMixin {
    @ModifyConstant(method="renderArmWithItem",constant=@Constant(floatValue=20F))
    private float santalera$drawTime(float original,@Local(argsOnly=true) ItemStack stack){
        return dev.santalera.Client.bowTime(stack,original);
    }
}
