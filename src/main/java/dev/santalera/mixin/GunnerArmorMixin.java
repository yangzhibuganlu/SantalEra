package dev.santalera.mixin;

import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(CombatRules.class)
abstract class GunnerArmorMixin {
    // Change only the armor argument of this computation, including a guard's directional bonus.
    @ModifyVariable(method="getDamageAfterAbsorb", at=@At("HEAD"), argsOnly=true, index=3)
    private static float santalera$gunner(float value,LivingEntity target,float damage,DamageSource source,float armor,float toughness){
        return dev.santalera.Soldier.gunnerRound(source)?value*.5F:value;
    }
}
