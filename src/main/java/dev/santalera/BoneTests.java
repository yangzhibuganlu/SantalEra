package dev.santalera;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.gametest.*;
import static dev.santalera.SantalEra.*;

@GameTestHolder(ID)
@PrefixGameTestTemplate(false)
public class BoneTests {
    // Explicitly clear the arena: structure origins can sit below the superflat surface.
    private static void arena(GameTestHelper h) {
        // Freshly placed ceilings can take several light updates. Isolate combat from incidental sunburn.
        h.getLevel().setDayTime(18000);
        h.getLevel().updateSkyBrightness();
        for (int x=1;x<=9;x++) for(int z=1;z<=9;z++) for(int y=2;y<=6;y++)
            h.setBlock(x,y,z,y==2 || y==6 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR);
    }
    static Player user(GameTestHelper h){
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new Vec3(5.5,3,8.5)));
        p.setYRot(180);
        return p;
    }
    static void bullet(GameTestHelper h,Player p,LivingEntity victim){
        var b=new BoneShot(h.getLevel(),p);
        b.setPos(victim.position().add(0,1,2));
        b.setDeltaMovement(0,0,-4);
        h.getLevel().addFreshEntity(b);
    }
    @GameTest(template="field",batch="boneRest",timeoutTicks=135)
    public static void impacts(GameTestHelper h){
        arena(h);
        var p=user(h);
        var guard=h.spawn(GUARD.get(),2,3,3);
        var wall=HEAVY.get().spawn(h.getLevel(),new ItemStack(HEAVY_EGG.get()),null,h.absolutePos(new BlockPos(5,3,3)),MobSpawnType.SPAWN_EGG,false,false);
        var victim=h.spawn(EntityType.COW,8,3,3);
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);victim.setHealth(40);
        for(Mob m:java.util.List.of(guard,wall,victim)){
            m.setNoAi(true);m.setYRot(0);bullet(h,p,m);
        }
        h.runAfterDelay(5,()->{
            h.assertTrue(guard.knife() && guard.getHealth()==30,"guard "+guard.getMainHandItem()+" hp "+guard.getHealth());
            h.assertTrue(victim.getHealth()==22,"round "+victim.getHealth());
            h.assertTrue(wall.hasShield() && wall.getOffhandItem().get(DataComponents.CUSTOM_MODEL_DATA).value()==2,"crack");
            var saved=wall.saveWithoutId(new CompoundTag());
            wall.load(saved);
            wall.setYRot(0);
            h.assertTrue(!wall.shieldReady(),"cooldown lost on reload");
        });
        h.runAfterDelay(105,()->{
            h.assertTrue(wall.shieldReady(),"cooldown did not expire");bullet(h,p,wall);
        });
        h.runAfterDelay(110,()->{
            h.assertTrue(!wall.hasShield() && wall.shattered() && wall.getHealth()==40,"heavy second shot");
            var restored=HEAVY.get().create(h.getLevel());restored.load(wall.saveWithoutId(new CompoundTag()));
            h.assertTrue(!restored.hasShield() && restored.getMainHandItem().is(SABER.get()),"heavy reload");
            h.succeed();
        });
    }
    @GameTest(template="field",batch="bone")
    public static void fracture(GameTestHelper h){
        arena(h);var p=user(h);
        var blade=new ItemStack(BoneGear.SWORD.get());p.setItemSlot(EquipmentSlot.MAINHAND,blade);
        var src=p.damageSources().playerAttack(p);
        var v=h.spawn(EntityType.ZOMBIE,4,3,4);v.setNoAi(true);
        v.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));
        v.hurt(src,10);
        int worn=v.getItemBySlot(EquipmentSlot.CHEST).getDamageValue();
        h.assertTrue(worn==10,"mob armor lost "+worn);
        var guard=h.spawn(GUARD.get(),5,3,4);guard.setYRot(0);guard.setNoAi(true);
        guard.hurt(src,10);
        h.assertTrue(guard.getMainHandItem().getDamageValue()==55,"guard wear "+guard.getMainHandItem().getDamageValue());
        for(Item shield:java.util.List.of(Items.SHIELD,SHIELD.get(),WALL.get())){
            var d=user(h);d.setPos(p.position().add(0,0,-2));d.setYRot(0);
            d.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));
            var held=new ItemStack(shield);d.setItemSlot(EquipmentSlot.MAINHAND,held);
            if(shield==WALL.get())d.setShiftKeyDown(true);
            else d.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
            for(int n=0;n<7;n++)d.tick();
            d.hurt(src,10);
            h.assertTrue(held.getDamageValue()==55,"player "+shield+" wear "+held.getDamageValue()+" blocking "+d.isBlocking());
            h.assertTrue(!d.getItemBySlot(EquipmentSlot.CHEST).isDamaged(),"double wear");
        }
        h.succeed();
    }
    @GameTest(template="field",batch="bone")
    public static void loading(GameTestHelper h){
        arena(h);
        Item[] weapons={Items.BOW,Items.CROSSBOW,BOW.get(),BoneGear.LONGBOW.get(),BoneGear.GUN.get()};
        int[] base={20,25,24,32,80};
        for(int i=0;i<5;i++)for(int pieces=0;pieces<=4;pieces++){
            var p=user(h);
            for(int k=0;k<pieces;k++){
                var part=BoneGear.ARMOR.get(k).get();
                p.setItemSlot(part.getEquipmentSlot(),new ItemStack(part));
            }
            var stack=new ItemStack(weapons[i]);p.setItemSlot(EquipmentSlot.MAINHAND,stack);
            var ammo=new ItemStack(i==4?BoneGear.ROUND.get():Items.ARROW,4);p.setItemSlot(EquipmentSlot.OFFHAND,ammo);
            stack.use(h.getLevel(),p,net.minecraft.world.InteractionHand.MAIN_HAND);
            int ticks=(base[i]*4+3+pieces)/(4+pieces);
            for(int n=0;n<ticks-1;n++)p.tick();
            String key=weapons[i]+" x"+pieces;
            h.assertTrue(p.getTicksUsingItem()<base[i],key+" early");
            p.tick();
            h.assertTrue(p.getTicksUsingItem()>=base[i],key+" late "+p.getTicksUsingItem());
            if(i==4){
                p.releaseUsingItem();
                h.assertTrue(Matchlock.primed(stack) && ammo.getCount()==3,key+" load");
                stack.use(h.getLevel(),p,net.minecraft.world.InteractionHand.MAIN_HAND);
                h.assertTrue(!Matchlock.primed(stack) && p.getCooldowns().isOnCooldown(weapons[i]),key+" fire");
            }
        }
        for(var item:BoneGear.ALL){
            var tool=new ItemStack(item.get());if(!BoneGear.equipment(tool))continue;
            h.assertTrue(tool.getMaxDamage()>=1200,"durability "+tool);
            tool.setDamageValue(600);
            h.assertTrue(Repair.restore(tool,new ItemStack(BoneGear.ESSENCE.get())).getDamageValue()==300,"bone");
            h.assertTrue(Repair.restore(tool,new ItemStack(ESSENCE.get())).isEmpty(),"wrong family");
        }
        h.succeed();
    }
    @GameTest(template="field",batch="bone")
    public static void handling(GameTestHelper h){
        arena(h);
        var p=user(h);
        var gun=new ItemStack(BoneGear.GUN.get());
        p.setItemSlot(EquipmentSlot.MAINHAND,gun);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var world=h.getLevel();
        gun.use(world,p,hand);
        h.assertTrue(!p.isUsingItem(),"loaded without ammo");
        var rounds=new ItemStack(BoneGear.ROUND.get(),3);
        p.setItemSlot(EquipmentSlot.OFFHAND,rounds);
        gun.use(world,p,hand);
        for(int i=0;i<79;i++)p.tick();
        p.releaseUsingItem();
        h.assertTrue(!Matchlock.primed(gun) && rounds.getCount()==3,"early release");
        gun.use(world,p,hand);
        for(int i=0;i<80;i++)p.tick();
        p.releaseUsingItem();
        var saved=ItemStack.parseOptional(world.registryAccess(),(CompoundTag)gun.save(world.registryAccess()));
        h.assertTrue(Matchlock.primed(saved) && rounds.getCount()==2,"load was not persisted");
        double max=0;
        for(int i=0;i<256;i++){
            var b=new BoneShot(world,p);
            double angle=Math.toDegrees(Math.acos(b.getDeltaMovement().normalize().dot(p.getLookAngle().normalize())));
            h.assertTrue(angle<=10.001,"spread "+angle);
            max=Math.max(max,angle);
        }
        h.assertTrue(max>9,"missing spread");
        for(int i=0;i<2;i++){
            var s=new ItemStack(i==0?BoneGear.SWORD.get():BoneGear.DAGGER.get());
            p.setItemSlot(EquipmentSlot.MAINHAND,s);p.tick();
            double dmg=p.getAttributeValue(Attributes.ATTACK_DAMAGE),speed=p.getAttributeValue(Attributes.ATTACK_SPEED);
            h.assertTrue(dmg==(i==0?10:4) && Math.abs(speed-(i==0?.9:2.88))<.001,"blade "+dmg+" "+speed);
            h.assertTrue(s.is(net.minecraft.tags.ItemTags.SWORDS) && !s.is(net.minecraft.tags.ItemTags.AXES),"blade tag");
        }
        h.succeed();
    }
    @GameTest(template="field",batch="bone",timeoutTicks=255)
    public static void disarmedVolley(GameTestHelper h){
        arena(h);
        var world=h.getLevel();
        var heavy=HEAVY.get().spawn(world,new ItemStack(HEAVY_EGG.get()),null,h.absolutePos(new BlockPos(5,3,2)),MobSpawnType.SPAWN_EGG,false,false);
        var victim=h.spawn(EntityType.VILLAGER,5,3,8);victim.setNoAi(true);
        heavy.brokenShield();heavy.setTarget(victim);
        h.assertTrue(heavy.action()==Soldier.Action.UNSHEATHE,"no draw");
        boolean[] seen={false,false,false};
        h.succeedWhen(()->{
            h.assertTrue(!heavy.hasShield(),"shield regenerated");
            if(!seen[0] && heavy.action()==Soldier.Action.LOAD && heavy.getMainHandItem().is(BOW.get()))seen[0]=true;
            if(seen[0] && !seen[1] && victim.getHealth()<20){
                seen[1]=true;
                victim.setPos(heavy.position().add(0,0,1.4));
            }
            if(seen[1] && victim.getHealth()<=4 && heavy.getMainHandItem().is(SABER.get())){
                victim.discard();seen[2]=true;
            }
            h.assertTrue(seen[2] && heavy.action()==Soldier.Action.IDLE && heavy.getMainHandItem().is(SABER.get()),
                "broken heavy "+heavy.action()+" "+victim.getHealth()+" "+heavy.getMainHandItem());
        });
    }
    @GameTest(template="field",batch="bone")
    public static void launchSync(GameTestHelper h){
        arena(h);
        var p=user(h);
        var bow=new ItemStack(BoneGear.LONGBOW.get());
        p.setItemSlot(EquipmentSlot.MAINHAND,bow);
        for(var ammo:java.util.List.of(Items.ARROW,ARROW.get())){
            for(double motion:new double[]{0,-.8}){
                p.setDeltaMovement(0,0,motion);
                p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(ammo,6));
                bow.releaseUsing(h.getLevel(),p,bow.getUseDuration(p)-32);
                var launched=h.getLevel().getEntitiesOfClass(AbstractArrow.class,p.getBoundingBox().inflate(1));
                h.assertTrue(launched.size()==1,"expected arrow "+launched);
                var arrow=launched.getFirst();
                var packet=new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(arrow);
                var v=arrow.getDeltaMovement();
                h.assertTrue(v.length()>3.4 && v.length()<4 && v.distanceTo(new Vec3(packet.getXa(),packet.getYa(),packet.getZa()))<.001,"sync "+v);
                h.assertTrue(arrow.getPersistentData().getFloat(BoneBow.DRAWN)==12,"charge");
                arrow.discard();
            }
        }
        h.succeed();
    }
}
