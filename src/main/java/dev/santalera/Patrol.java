package dev.santalera;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.*;
import static dev.santalera.SantalEra.*;

final class Patrol {
    static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(Registries.MOB_EFFECT,ID);
    static final DeferredHolder<MobEffect,MobEffect> TIDE=EFFECTS.register("tide_call",()->new MobEffect(MobEffectCategory.NEUTRAL,0x799550){});
    static final DeferredHolder<MobEffect,MobEffect> IVORY=EFFECTS.register("ivory_call",()->new MobEffect(MobEffectCategory.NEUTRAL,0xd6bc8c){});
    static final DeferredItem<Bottle> ZOMBIE=ITEMS.register("tide_bottle",()->new Bottle(false));
    static final DeferredItem<Bottle> BONE=ITEMS.register("ivory_bottle",()->new Bottle(true));
    static final String PACK="santalera:patrol", CODE="santalera:patrol_flag", WAY="santalera:route";
    static int rank(int v){return v==14?3:v<=3 || v>=8 && v<=10?1:2;}
    static String key(boolean bone){return bone?"santalera:ivory_call":"santalera:tide_call";}
    static boolean valid(int v,boolean bone){return v==14 || v>=1 && v<=13 && (v>=8)==bone;}
    static ItemStack bottle(boolean bone,int v){
        var s=new ItemStack(bone?BONE.get():ZOMBIE.get());
        var tag=new CompoundTag();tag.putInt("Formation",v);
        s.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        s.set(DataComponents.LORE,new ItemLore(List.of(Component.translatable(bone?"effect.santalera.ivory_call":"effect.santalera.tide_call")
            .append(" "+"I".repeat(rank(v))+"  ·  ").append(Component.translatable("company.santalera."+v)))));
        return s;
    }
    static void samples(CreativeModeTab.Output out){
        for(int i=1;i<=14;i++)out.accept(bottle(i>=8,i));
        out.accept(bottle(false,14));
    }
    static final class Bottle extends Item {
        final boolean bone;
        Bottle(boolean bone){super(new Properties().stacksTo(16));this.bone=bone;}
        @Override public UseAnim getUseAnimation(ItemStack s){return UseAnim.DRINK;}
        @Override public int getUseDuration(ItemStack s,LivingEntity user){return 32;}
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand h){return ItemUtils.startUsingInstantly(l,p,h);}
        @Override public ItemStack finishUsingItem(ItemStack s,Level l,LivingEntity user){
            if(user instanceof ServerPlayer p){
                int v=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt("Formation");
                if(!valid(v,bone))v=bone?8:1;
                var effect=bone?IVORY:TIDE;
                p.removeEffect(effect);
                if(p.addEffect(new MobEffectInstance(effect,600,rank(v)-1))){
                    p.getPersistentData().putInt(key(bone),v);
                    s.consume(1,p);
                }
            }
            return s;
        }
    }
    static void expired(MobEffectEvent.Expired e){
        if(!(e.getEntity() instanceof ServerPlayer p) || e.getEffectInstance()==null)return;
        var effect=e.getEffectInstance().getEffect();
        boolean bone=effect.is(IVORY.getKey());
        if(!bone && !effect.is(TIDE.getKey()))return;
        var tag=p.getPersistentData();
        int v=tag.getInt(key(bone));tag.remove(key(bone));
        if(!valid(v,bone) || rank(v)!=e.getEffectInstance().getAmplifier()+1)return;
        if(!Waves.summonNearby(p.serverLevel(),p,v)){
            tag.putBoolean("santalera:await_"+v,true);
            p.sendSystemMessage(Component.literal("附近没有合适的落脚点，移至开阔地后将再次尝试。"));
        }
    }
    static void retry(ServerPlayer p){
        if(p.tickCount%100!=0 || !p.isAlive() || p.isSpectator())return;
        var tag=p.getPersistentData();
        for(int v=1;v<=14;v++)if(tag.getBoolean("santalera:await_"+v) && Waves.summonNearby(p.serverLevel(),p,v))
            tag.remove("santalera:await_"+v);
    }
    static void tick(ServerLevel l,Waves data){
        if(!l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !l.getGameRules().getBoolean(GameRules.RULE_DO_PATROL_SPAWNING))return;
        if(--data.patrolClock>0){if(data.patrolClock%100==0)data.setDirty();return;}
        var r=l.random;
        data.patrolClock=12000+r.nextInt(1200);data.setDirty();
        if(l.getDayTime()/24000<5 || !l.isDay() || r.nextInt(5)!=0 || l.players().isEmpty())return;
        var p=l.players().get(r.nextInt(l.players().size()));
        if(p.isSpectator() || l.isCloseToVillage(p.blockPosition(),2))return;
        int x=p.getBlockX()+(24+r.nextInt(24))*(r.nextBoolean()?1:-1);
        int z=p.getBlockZ()+(24+r.nextInt(24))*(r.nextBoolean()?1:-1);
        if(!l.hasChunksAt(x-10,z-10,x+10,z+10))return;
        var pos=Waves.ground(l,x,z);
        if(l.getBiome(pos).is(BiomeTags.WITHOUT_PATROL_SPAWNS))return;
        boolean bone=r.nextBoolean();
        spawn(l,pos,bone,banner(bone,r));
    }
    static int banner(boolean bone,net.minecraft.util.RandomSource r){
        int roll=r.nextInt(100);
        return roll<5?14:roll<25?(bone?11+r.nextInt(3):4+r.nextInt(4)):(bone?8:1)+r.nextInt(3);
    }
    static void wild(Soldier unit){
        var data=unit.getPersistentData();
        if(data.getBoolean("santalera:wild_roll") || unit.inCompany() || data.hasUUID(PACK))return;
        data.putBoolean("santalera:wild_roll",true);
        if(unit.getRandom().nextInt(100)>=3)return;
        Soldier s=unit instanceof Ivory i && i.horse() && unit.getFirstPassenger() instanceof Soldier rider?rider:unit;
        int v=banner(s instanceof Ivory,s.getRandom());
        s.standard(v);s.getPersistentData().putInt(CODE,v);
        helmet(s);
    }
    static boolean spawn(ServerLevel l,BlockPos origin,boolean bone,int v){
        var types=bone?List.of(LONGBOWMAN,LONGBOWMAN,LONGBOWMAN,MUSKET,MUSKET):List.of(SHOOTER,SHOOTER,GUARD,GUARD,AXEMAN,AXEMAN);
        var used=new ArrayList<AABB>();
        var troops=new ArrayList<Soldier>();
        for(var supplier:types){
            var type=supplier.get();
            var mob=type.create(l);
            if(mob==null)return false;
            for(int i=0;i<32;i++){
                var pos=Waves.ground(l,origin.getX()+l.random.nextInt(11)-5,origin.getZ()+l.random.nextInt(11)-5);
                var state=l.getBlockState(pos);
                var feet=Vec3.atBottomCenterOf(pos);
                if(!NaturalSpawner.isValidEmptySpawnBlock(l,pos,state,state.getFluidState(),EntityType.PILLAGER)
                    || !PatrollingMonster.checkPatrollingMonsterSpawnRules(EntityType.PILLAGER,l,MobSpawnType.PATROL,pos,l.random)
                    || !Waves.fits(l,feet,type.getWidth(),type.getHeight(),used))continue;
                mob.setPos(feet);troops.add(mob);break;
            }
            if(!troops.contains(mob))return false;
        }
        var captain=troops.get(l.random.nextInt(troops.size()));
        captain.standard(v);captain.getPersistentData().putInt(CODE,v);
        for(var m:troops){
            m.getPersistentData().putUUID(PACK,captain.getUUID());
            outfit(m);
            if(!l.addFreshEntity(m)){troops.forEach(Soldier::discard);return false;}
        }
        return true;
    }
    private static final String HELM="santalera:patrol_helm";
    static void outfit(Soldier s){
        var data=s.getPersistentData();
        if(!data.hasUUID(PACK) || data.getBoolean(HELM))return;
        data.putBoolean(HELM,true);
        helmet(s);
    }
    private static void helmet(Soldier s){
        if(!s.getItemBySlot(EquipmentSlot.HEAD).isEmpty())return;
        var helmet=s.prop((s instanceof Ivory?BoneGear.ARMOR:Kit.PIECES).getFirst().get());
        CustomData.update(DataComponents.CUSTOM_DATA,helmet,t->t.putBoolean(HELM,true));
        s.setItemSlot(EquipmentSlot.HEAD,helmet);
        s.setDropChance(EquipmentSlot.HEAD,0);
    }
    static boolean shaded(Soldier s){
        return s.getPersistentData().hasUUID(PACK) && !s.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
    }
    static boolean issued(ItemStack stack){
        return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean(HELM);
    }
    static void march(Soldier s){
        var tag=s.getPersistentData();
        if(!tag.hasUUID(PACK) || s.tickCount%20!=0 || s.getTarget()!=null || Orders.fixed(s) || !(s.level() instanceof ServerLevel l))return;
        if(!(l.getEntity(tag.getUUID(PACK)) instanceof Soldier leader) || !leader.isAlive())return;
        if(s!=leader){
            if(s.distanceToSqr(leader)>16)s.getNavigation().moveTo(leader,1);
        }else if(s.getNavigation().isDone()){
            var r=s.getRandom();
            var dest=BlockPos.of(tag.getLong(WAY));
            if(!tag.contains(WAY) || dest.closerThan(s.blockPosition(),10) || s.tickCount%200==0){
                dest=s.blockPosition().offset(r.nextInt(401)-200,0,r.nextInt(401)-200);
                tag.putLong(WAY,dest.asLong());
            }
            var to=s.position().add(Vec3.atCenterOf(dest).subtract(s.position()).normalize().scale(10));
            if(l.hasChunkAt(BlockPos.containing(to))){
                var g=Waves.ground(l,(int)Math.floor(to.x),(int)Math.floor(to.z));
                s.getNavigation().moveTo(g.getX()+.5,g.getY(),g.getZ()+.5,.82);
            }
        }
    }
    static void fallen(Soldier s){
        int v=s.getPersistentData().getInt(CODE);
        if(v>0 && s.level() instanceof ServerLevel l && l.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))
            s.spawnAtLocation(bottle(s instanceof Ivory,v));
    }
}
