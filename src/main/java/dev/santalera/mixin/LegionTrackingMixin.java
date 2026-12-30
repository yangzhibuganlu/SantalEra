package dev.santalera.mixin;

import dev.santalera.Soldier;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// updatePlayer still applies the individual view distance and tracked-chunk check.
@Mixin(targets="net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class LegionTrackingMixin {
    @Shadow @Final private Entity entity;
    @Inject(method="getEffectiveRange",at=@At("RETURN"),cancellable=true)
    private void santalera$watch(CallbackInfoReturnable<Integer> result){
        if(entity instanceof Soldier s && s.inCompany() && result.getReturnValueI()<Soldier.WATCH_RANGE)
            result.setReturnValue(Soldier.WATCH_RANGE);
    }
}
