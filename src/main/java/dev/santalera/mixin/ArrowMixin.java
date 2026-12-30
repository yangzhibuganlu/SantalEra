package dev.santalera.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractArrow.class)
abstract class ArrowMixin {
    @Inject(method="canHitEntity",at=@At("HEAD"),cancellable=true)
    private void santalera$once(Entity victim,CallbackInfoReturnable<Boolean> ci){
        if(dev.santalera.Soldier.friendlyVolley((AbstractArrow)(Object)this,victim) || ((AbstractArrow)(Object)this).getPersistentData().getBoolean("santalera:spent"))ci.setReturnValue(false);
    }
}
