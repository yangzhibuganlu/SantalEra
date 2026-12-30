package dev.santalera;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import static dev.santalera.SantalEra.*;

final class Relics {
    // TieredItem resets durability from its tier in 1.21.1, even if properties set a different value.
    record Salvage(int getUses) implements Tier {
        public float getSpeed(){return Tiers.IRON.getSpeed();}
        public float getAttackDamageBonus(){return Tiers.IRON.getAttackDamageBonus();}
        public TagKey<Block> getIncorrectBlocksForDrops(){return Tiers.IRON.getIncorrectBlocksForDrops();}
        public int getEnchantmentValue(){return Tiers.IRON.getEnchantmentValue();}
        public Ingredient getRepairIngredient(){return Tiers.IRON.getRepairIngredient();}
    }
    static final Tier IRON=new Salvage(1200);
    static final class Cleaver extends SwordItem {
        Cleaver(){
            super(new Salvage(1600),new Item.Properties().attributes(
                SwordItem.createAttributes(IRON,7,-3.35F).withModifierAdded(Attributes.SWEEPING_DAMAGE_RATIO,
                new AttributeModifier(id("cleave"),.4,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)));
        }
        @Override public boolean canDisableShield(ItemStack stack,ItemStack shield,LivingEntity entity,LivingEntity attacker){return true;}
    }
    static final class Saber extends SwordItem {
        Saber(){super(IRON,new Item.Properties().attributes(SwordItem.createAttributes(IRON,4,-3.1F)));}
        @Override public int getEnchantmentValue(ItemStack stack){return Math.round(14+kills(stack)*.01F);}
        @Override public boolean isValidRepairItem(ItemStack s,ItemStack material){
            return kills(s)>=100?Tiers.NETHERITE.getRepairIngredient().test(material):super.isValidRepairItem(s,material);
        }
    }
    static int kills(ItemStack stack){
        return Math.clamp(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt("santalera:kills"),0,100);
    }
    static void advance(ItemStack stack){
        int n=kills(stack);
        if(n>=100)return;
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putInt("santalera:kills",n+1));
        float f=(n+1)*.01F;
        stack.set(DataComponents.MAX_DAMAGE,1200+Math.round(831*f));
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS,SwordItem.createAttributes(IRON,4+f,-3.1F+.7F*f));
        if(n==99) {
            stack.set(DataComponents.FIRE_RESISTANT,net.minecraft.util.Unit.INSTANCE);
            stack.set(DataComponents.TOOL,Items.NETHERITE_SWORD.components().get(DataComponents.TOOL));
        }
    }
    static void kill(LivingDeathEvent e){
        if(e.isCanceled() || e.getEntity().level().isClientSide() || !(e.getSource().getDirectEntity() instanceof Player p)
                || !e.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK))return;
        var s=p.getMainHandItem();
        if(s.is(SABER.get())) advance(s);
    }
}
