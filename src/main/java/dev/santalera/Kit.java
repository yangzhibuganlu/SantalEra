package dev.santalera;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.*;
import static net.minecraft.world.item.ArmorItem.Type.*;
import static dev.santalera.SantalEra.*;

final class Kit {
    static final DeferredRegister<ArmorMaterial> MATERIALS=DeferredRegister.create(Registries.ARMOR_MATERIAL,ID);
    static final DeferredHolder<ArmorMaterial,ArmorMaterial> METAL=MATERIALS.register("zombie",()->new ArmorMaterial(
        Map.of(HELMET,3,CHESTPLATE,8,LEGGINGS,6,BOOTS,3,BODY,0),10,SoundEvents.ARMOR_EQUIP_IRON,
        ()->Ingredient.of(Items.IRON_INGOT),List.of(new ArmorMaterial.Layer(id("zombie"))),1.5F,0));
    static DeferredItem<ArmorItem> piece(ArmorItem.Type t,int uses){
        return ITEMS.register("zombie_"+t.getName(),()->new ArmorItem(METAL,t,new Item.Properties().durability(uses)));
    }
    static final List<DeferredItem<ArmorItem>> PIECES=List.of(piece(HELMET,1200),piece(CHESTPLATE,1600),piece(LEGGINGS,1500),piece(BOOTS,1300));
    static void register(IEventBus bus){
        MATERIALS.register(bus);
        NeoForge.EVENT_BUS.addListener(Kit::poison);
    }
    static void poison(LivingIncomingDamageEvent e){
        if(!e.getSource().is(NeoForgeMod.POISON_DAMAGE))return;
        int pieces=0;
        for(var item:PIECES)if(e.getEntity().getItemBySlot(item.get().getEquipmentSlot()).is(item.get()))pieces++;
        if(pieces==4)e.setCanceled(true);
        else if(pieces>0)e.setAmount(e.getAmount()*(1-pieces*.25F));
    }
    static void issue(Soldier mob,int company,int index){
        if(company==14 && index==0){
            for(var piece:BoneGear.ARMOR){
                var slot=piece.get().getEquipmentSlot();
                mob.setItemSlot(slot,new ItemStack(piece.get()));
                mob.setDropChance(slot,0);
            }
        }else if(mob instanceof Ivory i){
            if(!i.knight() && !i.horse())equip(i,company>=11);
        }else equip(mob,company>3);
    }
    static void equip(Soldier mob,boolean elite){
        if(mob.getRandom().nextFloat()>=(elite?.4F:.2F))return;
        var piece=(mob instanceof Ivory?BoneGear.ARMOR:PIECES).get(mob.getRandom().nextInt(4)).get();
        var slot=piece.getEquipmentSlot();
        mob.setItemSlot(slot,new ItemStack(piece));
        mob.setDropChance(slot,0);
    }
    static void drop(Soldier mob){
        for(var group:List.of(PIECES,BoneGear.ARMOR))for(var type:group){
            var slot=type.get().getEquipmentSlot();
            var stack=mob.getItemBySlot(slot);
            if(!stack.is(type.get()) || Patrol.issued(stack))continue;
            if(mob.getRandom().nextBoolean())Salvage.worn(mob,new ItemStack(type.get()));
            if(!(mob instanceof Ivory i && i.knight()))mob.setItemSlot(slot,ItemStack.EMPTY);
        }
    }
}
