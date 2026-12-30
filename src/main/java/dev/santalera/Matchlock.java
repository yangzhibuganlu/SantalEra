package dev.santalera;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;
import java.util.function.Predicate;

/** Loading commits exactly one round on release. Loaded state travels with the item. */
final class Matchlock extends CrossbowItem {
    @Override public boolean supportsEnchantment(ItemStack s,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> e){
        return e.is(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING)
            || e.is(net.minecraft.world.item.enchantment.Enchantments.MENDING);
    }
    @Override public boolean isPrimaryItemFor(ItemStack s,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> e){
        return supportsEnchantment(s,e);
    }
    Matchlock(){super(new Properties().durability(1200).component(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY));}
    @Override public boolean isValidRepairItem(ItemStack s,ItemStack m){return false;}
    @Override public Predicate<ItemStack> getAllSupportedProjectiles(){return s->s.is(BoneGear.ROUND.get());}
    @Override public Predicate<ItemStack> getSupportedHeldProjectiles(){return getAllSupportedProjectiles();}
    @Override public int getUseDuration(ItemStack stack,LivingEntity user){return BoneRules.LOAD+3;}
    static boolean primed(ItemStack stack){
        return stack.getOrDefault(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY).contains(BoneGear.ROUND.get());
    }
    private static ItemStack ammo(Player p){
        if(p.getOffhandItem().is(BoneGear.ROUND.get()))return p.getOffhandItem();
        for(int i=0;i<p.getInventory().items.size();i++){
            var s=p.getInventory().items.get(i);
            if(s.is(BoneGear.ROUND.get()))return s;
        }
        return ItemStack.EMPTY;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
        var gun=p.getItemInHand(hand);
        if(p.getCooldowns().isOnCooldown(this))return InteractionResultHolder.fail(gun);
        if(!primed(gun)){
            if(!BoneRules.free(p) && ammo(p).isEmpty())return InteractionResultHolder.fail(gun);
            p.startUsingItem(hand);
            return InteractionResultHolder.consume(gun);
        }
        if(level instanceof ServerLevel world){
            var shot=new BoneShot(world,p);
            if(!world.addFreshEntity(shot))return InteractionResultHolder.fail(gun);
            gun.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY);
            gun.hurtAndBreak(1,p,LivingEntity.getSlotForHand(hand));
            p.getCooldowns().addCooldown(this,BoneRules.RECOIL);
            p.awardStat(Stats.ITEM_USED.get(this));
            var tip=p.getEyePosition().add(p.getLookAngle().scale(.8));
            world.sendParticles(ParticleTypes.POOF,tip.x,tip.y,tip.z,9,.07,.07,.07,.08);
            world.sendParticles(ParticleTypes.FLAME,tip.x,tip.y,tip.z,4,.04,.04,.04,.05);
            world.playSound(null,p.blockPosition(),SoundEvents.GENERIC_EXPLODE.value(),SoundSource.PLAYERS,.85F,1.53F);
            world.playSound(null,p.blockPosition(),SoundEvents.IRON_TRAPDOOR_CLOSE,SoundSource.PLAYERS,.8F,.65F);
        }
        return InteractionResultHolder.consume(gun);
    }
    @Override public void onUseTick(Level l,LivingEntity user,ItemStack stack,int left){
        if(l.isClientSide())return;
        int elapsed=getUseDuration(stack,user)-left;
        if(elapsed<2 || elapsed/2==BoneRules.LOAD/4 || elapsed/2==BoneRules.LOAD/2){
            if(left%2==1)l.playSound(null,user.blockPosition(),SoundEvents.CROSSBOW_LOADING_MIDDLE.value(),SoundSource.PLAYERS,.6F,.65F);
        }
    }
    @Override public void releaseUsing(ItemStack gun,Level level,LivingEntity entity,int left){
        if(!(level instanceof ServerLevel world) || !(entity instanceof Player p) || primed(gun)
            || getUseDuration(gun,p)-left<BoneRules.LOAD || p.getCooldowns().isOnCooldown(this))return;
        if(!BoneRules.free(p)){
            var rounds=ammo(p);
            if(rounds.isEmpty())return;
            rounds.shrink(1);
        }
        gun.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(new ItemStack(BoneGear.ROUND.get())));
        world.playSound(null,p.blockPosition(),SoundEvents.CROSSBOW_LOADING_END.value(),SoundSource.PLAYERS,.85F,.75F);
    }
}
