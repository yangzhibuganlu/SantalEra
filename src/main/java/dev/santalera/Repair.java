package dev.santalera;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import static dev.santalera.SantalEra.*;

final class Repair {
    static boolean essence(ItemStack material){
        return material.is(ESSENCE.get()) || material.is(BoneGear.ESSENCE.get());
    }
    static ItemStack restore(ItemStack tool,ItemStack material){
        if(!essence(material) || !tool.isDamaged())return ItemStack.EMPTY;
        if(material.is(BoneGear.ESSENCE.get())){
            if(!BoneGear.equipment(tool))return ItemStack.EMPTY;
        }else if(!(tool.is(SHIELD.get()) || tool.is(WALL.get()) || tool.is(BOW.get()) || tool.is(AXE.get())
            || tool.is(CLEAVER.get()) || tool.is(SABER.get()) || Kit.PIECES.stream().anyMatch(p->tool.is(p.get()))))return ItemStack.EMPTY;
        var result=tool.copyWithCount(1);
        result.setDamageValue(Math.max(0,tool.getDamageValue()-300));
        return result;
    }
    static void anvil(AnvilUpdateEvent e){
        if(!essence(e.getRight()))return;
        var result=restore(e.getLeft(),e.getRight());
        if(result.isEmpty()){e.setCanceled(true);return;}
        e.setOutput(result);e.setMaterialCost(1);e.setCost(1);
    }
    static void place(GrindstoneEvent.OnPlaceItem e){
        boolean top=essence(e.getTopItem());
        if(!top && !essence(e.getBottomItem()))return;
        var result=top?restore(e.getBottomItem(),e.getTopItem()):restore(e.getTopItem(),e.getBottomItem());
        if(result.isEmpty()){e.setCanceled(true);return;}
        e.setOutput(result);e.setXp(0);
    }
    static void take(GrindstoneEvent.OnTakeItem e){
        boolean top=essence(e.getTopItem());
        if(!top && !essence(e.getBottomItem()))return;
        var material=top?e.getTopItem():e.getBottomItem();
        var rest=material.copyWithCount(material.getCount()-1);
        e.setNewTopItem(top?rest:ItemStack.EMPTY);
        e.setNewBottomItem(top?ItemStack.EMPTY:rest);
        e.setXp(0);
    }
}
