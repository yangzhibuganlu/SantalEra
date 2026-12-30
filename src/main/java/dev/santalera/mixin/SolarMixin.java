package dev.santalera.mixin;

import dev.santalera.Sunward;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Zombie.class)
abstract class SolarMixin {
    @Inject(method="isSunSensitive",at=@At("HEAD"),cancellable=true)
    private void santalera$shade(CallbackInfoReturnable<Boolean> ci){
        if(Sunward.inside((Zombie)(Object)this))ci.setReturnValue(false);
    }
    @Redirect(method="aiStep",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/monster/Zombie;igniteForSeconds(F)V"))
    private void santalera$daylight(Zombie mob,float seconds){
        boolean sunlight=mob.getRemainingFireTicks()<=0 || mob.getPersistentData().getBoolean(Sunward.SOLAR);
        mob.igniteForSeconds(seconds);
        if(sunlight)mob.getPersistentData().putBoolean(Sunward.SOLAR,true);
    }
}
