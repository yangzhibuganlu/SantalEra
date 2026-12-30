package dev.santalera.mixin;

import dev.santalera.Ledger;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryChangeTrigger.class)
abstract class InventoryMixin {
    // Vanilla dispatches this for the player's actual inventory slots, excluding crafting results.
    @Inject(method="trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V",at=@At("HEAD"))
    private void santalera$obtained(ServerPlayer player,Inventory inventory,ItemStack stack,CallbackInfo ci){
        Ledger.obtain(player,stack);
    }
}
