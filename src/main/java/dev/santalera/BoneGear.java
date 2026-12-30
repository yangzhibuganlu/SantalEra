package dev.santalera;

import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.registries.*;
import static net.minecraft.world.item.ArmorItem.Type.*;
import static dev.santalera.SantalEra.*;

/** Player equipment only. Keep the raid armor pool and the two repair families disjoint. */
final class BoneGear {
    static final DeferredItem<Item> ROUND=ITEMS.registerSimpleItem("bone_round",new Item.Properties());
    static final DeferredItem<Item> ESSENCE=ITEMS.register("bone_essence",()->new Item(new Item.Properties()){
        @Override public boolean canGrindstoneRepair(ItemStack stack){return true;}
    });
    static final DeferredItem<BoneBow> LONGBOW=ITEMS.register("bone_longbow",BoneBow::new);
    static final DeferredItem<Matchlock> GUN=ITEMS.register("bone_matchlock",Matchlock::new);
    static final java.util.function.Supplier<EntityType<BoneShot>> SHOT=TYPES.register("bone_shot",()->
        EntityType.Builder.<BoneShot>of(BoneShot::new,MobCategory.MISC).sized(.17F,.17F)
            .clientTrackingRange(10).updateInterval(1).build(id("bone_shot").toString()));
    static final class Blade extends SwordItem {
        Blade(int attack,float speed){
            super(Relics.IRON,new Item.Properties().attributes(SwordItem.createAttributes(Relics.IRON,attack-3,speed-4)));
        }
        @Override public boolean canDisableShield(ItemStack stack,ItemStack shield,LivingEntity defender,LivingEntity attacker){return false;}
        @Override public boolean isValidRepairItem(ItemStack tool,ItemStack material){return false;}
    }
    static final DeferredItem<Blade> SWORD=ITEMS.register("shard_longsword",()->new Blade(10,.9F));
    static final DeferredItem<Blade> DAGGER=ITEMS.register("bone_dagger",()->new Blade(4,1.6F*1.8F));
    static final DeferredHolder<ArmorMaterial,ArmorMaterial> BONE=Kit.MATERIALS.register("bone",()->new ArmorMaterial(
        java.util.Map.of(HELMET,3,CHESTPLATE,8,LEGGINGS,6,BOOTS,3,BODY,0),10,SoundEvents.ARMOR_EQUIP_IRON,
        ()->Ingredient.EMPTY,List.of(new ArmorMaterial.Layer(id("bone"))),1.5F,0));
    static DeferredItem<ArmorItem> plate(ArmorItem.Type type,int durability){
        return ITEMS.register("bone_"+type.getName(),()->new ArmorItem(BONE,type,new Item.Properties().durability(durability)));
    }
    static final List<DeferredItem<ArmorItem>> ARMOR=List.of(plate(HELMET,1200),plate(CHESTPLATE,1600),plate(LEGGINGS,1500),plate(BOOTS,1300));
    static final List<DeferredItem<? extends Item>> ALL=List.of(LONGBOW,GUN,SWORD,DAGGER,ROUND,ESSENCE,
        ARMOR.get(0),ARMOR.get(1),ARMOR.get(2),ARMOR.get(3));
    static boolean equipment(ItemStack s){
        return s.is(LONGBOW.get()) || s.is(GUN.get()) || s.is(SWORD.get()) || s.is(DAGGER.get())
            || ARMOR.stream().anyMatch(piece->s.is(piece.get()));
    }
    static int pieces(LivingEntity user){
        int n=0;
        for(var slot:ARMOR)if(user.getItemBySlot(slot.get().getEquipmentSlot()).is(slot.get()))n++;
        return n;
    }
    static boolean charges(ItemStack stack){
        return stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(BOW.get())
            || stack.is(LONGBOW.get()) || stack.is(GUN.get());
    }
    // A fraction belongs to one use only. Vanilla release, FOV and render predicates all see
    // the same elapsed charge. No client packet with a client-selected power is accepted.
    private static final java.util.Map<LivingEntity,Integer> carry=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    static void begin(LivingEntityUseItemEvent.Start e){carry.remove(e.getEntity());}
    static void draw(LivingEntityUseItemEvent.Tick e){
        if(!(e.getEntity() instanceof Player p) || !charges(e.getItem()) || e.getDuration()<=1)return;
        int extra=carry.getOrDefault(p,0)+pieces(p);
        if(extra>=4)e.setDuration(e.getDuration()-1);
        carry.put(p,extra%4);
    }
    static void register(){
        NeoForge.EVENT_BUS.addListener(Fracture::block);
        NeoForge.EVENT_BUS.addListener(BoneBow::checkFlight);
        NeoForge.EVENT_BUS.addListener(BoneGear::begin);
        NeoForge.EVENT_BUS.addListener(BoneGear::draw);
    }
}
