package dev.santalera;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import static dev.santalera.SantalEra.*;

final class Salvage {
    // Record the original denominators. Casualties and a lost banner must not change drop odds.
    static void allocate(List<Soldier> troops){
        Ledger.enlist(troops);
        int blades=0,bows=0,axes=0;
        // Basic corps share the zombie budget per weapon type, including the bowman's sidearm.
        var owners=new java.util.HashMap<Item,Integer>();
        for(var s:troops)if(s instanceof Ivory i && !i.horse()){
            owners.merge(arm(i),1,Integer::sum);
            if(i.bow())owners.merge(BoneGear.DAGGER.get(),1,Integer::sum);
        }
        for(var s:troops){
            if(s.heavy())blades++;
            if(s.gunner())bows++;
            if(s.axeman())axes++;
        }
        for(var s:troops){
            var tag=s.getPersistentData();
            int company=tag.getInt("Company");
            if(company>=8 && company<=10 && s instanceof Ivory i && !i.horse()){
                tag.putInt("santalera:issued_main",owners.get(arm(i)));
                if(i.bow())tag.putInt("santalera:issued_side",owners.get(BoneGear.DAGGER.get()));
            }
            if(company>3)continue;
            if(s.heavy())tag.putInt("Blades",blades);
            if(s.gunner())tag.putInt("Bows",bows);
            if(s.axeman())tag.putInt("Axes",axes);
        }
    }
    static void worn(Soldier mob,ItemStack item){
        // This gate runs once after every original successful equipment roll (including looting).
        if(mob.getPersistentData().getBoolean(Waves.MARK) && mob.getRandom().nextInt(4)!=0)return;
        int cap=item.getMaxDamage();
        int low=(cap*2+4)/5;
        item.setDamageValue(low+mob.getRandom().nextInt(cap-2*low+1));
        mob.spawnAtLocation(item);
    }
    // Same eligibility gates for the book and combat. Worn armor is deliberately omitted.
    static List<Item> possible(Soldier s,boolean basic){
        if(s instanceof Ivory i){
            var loot=new java.util.ArrayList<Item>();
            loot.add(Items.BONE);loot.add(BoneGear.ESSENCE.get());
            if(i.gun())loot.add(BoneGear.ROUND.get());
            if(!i.horse())loot.add(arm(i));
            if(i.bow())loot.add(BoneGear.DAGGER.get());
            return loot;
        }
        var all=new java.util.ArrayList<Item>();
        all.add(Items.ROTTEN_FLESH);all.add(ESSENCE.get());
        if(s.guard() && s.hasShield())all.add(SHIELD.get());
        if(s.heavy()){if(s.hasShield())all.add(WALL.get());all.add(SABER.get());}
        if(s.gunner()){
            if(basic || !s.heavy())all.add(BOW.get());
            all.add(ARROW.get());
        }
        if(s.brute())all.add(CLEAVER.get());
        if(s.axeman())all.add(AXE.get());
        return all;
    }
    static Item arm(Ivory i){
        return i.gun()?BoneGear.GUN.get():i.bow()?BoneGear.LONGBOW.get():i.knight()?BoneGear.SWORD.get():BoneGear.DAGGER.get();
    }
    static int rounds(net.minecraft.util.RandomSource random,int bonus){
        return Math.min(5,2+random.nextInt(4)+random.nextInt(1+Math.min(5,Math.max(0,bonus))));
    }
    static void bone(Ivory i,ServerLevel level,DamageSource cause){
        int bonus=cause.getEntity() instanceof LivingEntity killer?
            EnchantmentHelper.getItemEnchantmentLevel(level.holderOrThrow(Enchantments.LOOTING),killer.getMainHandItem()):0;
        if(i.getRandom().nextDouble()<.50+.05*bonus)i.spawnAtLocation(BoneGear.ESSENCE.get());
        if(i.gun())i.spawnAtLocation(new ItemStack(BoneGear.ROUND.get(),rounds(i.getRandom(),bonus)));
        if(i.horse())return;
        Kit.drop(i);
        roll(i,arm(i),i.getPersistentData().getInt("santalera:issued_main"),i.gunner()?BOW_RATE.get():.05,bonus);
        if(i.bow())roll(i,BoneGear.DAGGER.get(),i.getPersistentData().getInt("santalera:issued_side"),.05,bonus);
    }
    static void drops(Soldier s,ServerLevel level,DamageSource cause) {
        int bonus=cause.getEntity() instanceof LivingEntity killer?
            EnchantmentHelper.getItemEnchantmentLevel(level.holderOrThrow(Enchantments.LOOTING),killer.getMainHandItem()):0;
        var tag=s.getPersistentData();
        if(s.getRandom().nextDouble()<.50+.05*bonus)s.spawnAtLocation(ESSENCE.get());
        var eligible=possible(s,tag.getInt("Bows")>0);
        if(eligible.contains(WALL.get()) && s.getRandom().nextBoolean())worn(s,new ItemStack(WALL.get()));
        if(eligible.contains(SHIELD.get()) && s.getRandom().nextDouble()<.05)worn(s,new ItemStack(SHIELD.get()));
        Kit.drop(s);
        if(eligible.contains(SABER.get())) roll(s,SABER.get(),tag.getInt("Blades")>0?1:0,.05,bonus);
        if(eligible.contains(AXE.get()))roll(s,AXE.get(),tag.getInt("Axes"),.15,bonus);
        if(s.gunner()){
            int n=tag.getInt("Bows");
            if(eligible.contains(BOW.get()))roll(s,BOW.get(),n,BOW_RATE.get(),bonus);
            if(n==0)roll(s,ARROW.get(),0,.17,bonus);
            else {
                int arrows=0;
                for(int i=0;i<16+bonus*2;i++) if(s.getRandom().nextInt(n)==0) arrows++;
                if(arrows>0)s.spawnAtLocation(new ItemStack(ARROW.get(),arrows));
            }
        }
        if(s.getType()==HUSK.get())s.spawnAtLocation(new ItemStack(Items.ROTTEN_FLESH,1+s.getRandom().nextInt(2)));
        if(!s.brute() && s.getType()!=HUSK.get()){
            int flesh=s.getRandom().nextInt(3)+s.getRandom().nextInt(bonus+1);
            if(flesh>0)s.spawnAtLocation(new ItemStack(Items.ROTTEN_FLESH,flesh));
        }
        if(eligible.contains(CLEAVER.get())){
            s.spawnAtLocation(new ItemStack(Items.ROTTEN_FLESH,2+s.getRandom().nextInt(3)));
            if(s.getRandom().nextBoolean())worn(s,new ItemStack(CLEAVER.get()));
        }
    }
    private static void roll(Soldier s,Item item,int n,double normal,int bonus){
        if(s.getRandom().nextDouble()<(n>0 ? 1.0/n:normal)*(1+.15*bonus)){
            var stack=new ItemStack(item);
            if(stack.isDamageableItem())worn(s,stack);else s.spawnAtLocation(stack);
        }
    }
}
