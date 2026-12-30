package dev.santalera.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class WearMixin {
    @WrapOperation(method="getDamageAfterArmorAbsorb",at=@At(value="INVOKE",
        target="Lnet/minecraft/world/entity/LivingEntity;hurtArmor(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void santalera$wear(LivingEntity target,DamageSource source,float damage,Operation<Void> original){
        if(!dev.santalera.Fracture.wear(target,source,damage))original.call(target,source,damage);
    }
}
