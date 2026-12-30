package dev.santalera.mixin;

import dev.santalera.Sunward;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class IgnitionMixin {
    // A later ignition from lava, fire or an attack supersedes the daylight-only marker.
    @Inject(method="igniteForTicks",at=@At("HEAD"))
    private void santalera$forgetSun(int ticks,CallbackInfo ci){
        if((Object)this instanceof Zombie z)z.getPersistentData().remove(Sunward.SOLAR);
    }
}
