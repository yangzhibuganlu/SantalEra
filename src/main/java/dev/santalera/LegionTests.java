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
public class LegionTests {
    // Explicitly clear the arena: structure origins can sit below the superflat surface.
    private static void arena(GameTestHelper h) {
        // Freshly placed ceilings can take several light updates. Isolate combat from incidental sunburn.
        h.getLevel().setDayTime(18000);
        h.getLevel().updateSkyBrightness();
        for (int x=1;x<=9;x++) for(int z=1;z<=9;z++) for(int y=2;y<=6;y++)
            h.setBlock(x,y,z,y==2 || y==6 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR);
    }
    private static String status(Soldier s,LivingEntity target) {
        return " phase="+s.action()+"/"+s.elapsed()+" hp="+s.getHealth()+" foe="+s.getTarget()+" intended="+target.getHealth()
            +" pos="+s.position()+" ground="+s.onGround()+" seen="+s.hasLineOfSight(target)
            +" yaw="+s.getYRot()+" head="+s.yHeadRot+" body="+s.yBodyRot+" goal="+Soldier.yawTo(s,target);
    }
    @GameTest(template="field",batch="lineOfSight",timeoutTicks=210)
    public static void sightThroughOrders(GameTestHelper h) {
        arena(h);
        var stone=net.minecraft.world.level.block.Blocks.STONE;
        for(int x=0;x<=10;x++)for(int y=3;y<=5;y++)h.setBlock(x,y,5,stone);
        var archer=h.spawn(SHOOTER.get(),5,3,3);
        var villager=h.spawn(EntityType.VILLAGER,5,3,8);
        villager.setNoAi(true);
        Formation.join(archer,archer.getUUID(),Formation.layout(3).getFirst(),0,3);
        archer.finishRise();
        archer.setTarget(villager);
        h.assertTrue(archer.getTarget()==null,"order leaked through wall");
        h.runAfterDelay(40,()->{
            h.assertTrue(archer.getTarget()!=villager && villager.getHealth()==20,"locked through wall");
            for(int x=0;x<=10;x++)for(int y=3;y<=5;y++)h.setBlock(x,y,5,net.minecraft.world.level.block.Blocks.AIR);
            h.succeedWhen(()->h.assertTrue(archer.getTarget()==villager && villager.getHealth()<20,"no live shot after opening sight line"));
        });
    }
    @GameTest(template="field",batch="wildSeats")
    public static void independentBrutes(GameTestHelper h) {
        var l=h.getLevel();
        var beast=BRUTE.get().spawn(l,h.absolutePos(new BlockPos(4,4,4)),MobSpawnType.NATURAL);
        h.assertTrue(beast!=null && !Formation.member(beast) && beast.getPassengers().isEmpty(),"wild rider");
        var random=new java.util.Random(88421L);
        int extra=0;
        for(int n=0;n<10000;n++)if(new Census(random.nextLong(),6).rider)extra++;
        h.assertTrue(extra>2350 && extra<2650,"cage chance "+extra);
        System.out.println("SEATS wild=0 cage="+extra+"/10000");
        h.succeed();
    }
    @GameTest(template="field",batch="villagers",timeoutTicks=165)
    public static void takesAimAtVillager(GameTestHelper h) {
        arena(h);
        var l=h.getLevel();
        var shooter=h.spawn(SHOOTER.get(),5,3,5);
        var target=h.spawn(EntityType.VILLAGER,5,3,8);
        target.setNoAi(true);
        Vec3[] origin={null};
        boolean[] turned={false};
        h.succeedWhen(()->{
            h.assertTrue(shooter.getTarget()==target,"villager not targeted"+status(shooter,target));
            // Backpedaling during reload is permitted. The shot itself must be planted.
            if(!turned[0] && shooter.action()==Soldier.Action.READY) {
                // Recenter after the retreat so the target can cross directly behind
                // the muzzle without leaving the loaded test floor.
                origin[0]=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,5)));
                shooter.moveTo(origin[0]);shooter.setDeltaMovement(Vec3.ZERO);
                shooter.setYRot(0);shooter.yBodyRot=0;shooter.setYHeadRot(0);
                target.moveTo(origin[0].add(0,0,-3));
                turned[0]=true;
            }
            h.assertTrue(turned[0] && target.getHealth()<target.getMaxHealth(),"shooter did not hit villager"+status(shooter,target));
            h.assertTrue(shooter.aligned(target) && shooter.action()!=Soldier.Action.EQUIP && shooter.getDeltaMovement().horizontalDistanceSqr()<.001,
                "moved or fired backwards");
            h.assertTrue(target.hasEffect(MobEffects.POISON),"missing poison on mob arrow");
        });
    }
    @GameTest(template="field",batch="guard",timeoutTicks=140)
    public static void villagerBash(GameTestHelper h) {
        arena(h);
        var guard=h.spawn(GUARD.get(),4,3,3);
        var target=h.spawn(EntityType.VILLAGER,4,3,5);
        target.setNoAi(true);
        h.succeedWhen(()->h.assertTrue(guard.getTarget()==target && guard.action()==Soldier.Action.BASH
            && target.getHealth()<target.getMaxHealth(),"guard did not bash villager"+status(guard,target)));
    }
    @GameTest(template="field",batch="bulwark",timeoutTicks=165)
    public static void kneelsToFire(GameTestHelper h) {
        arena(h);
        var l=h.getLevel();
        var pos=h.absolutePos(new BlockPos(3,3,2));
        var heavy=HEAVY.get().spawn(l,new ItemStack(HEAVY_EGG.get()),null,pos,MobSpawnType.SPAWN_EGG,false,false);
        var target=h.spawn(EntityType.VILLAGER,3,3,8);
        target.setNoAi(true);
        Vec3[] origin={null};
        double[] drift={0};
        var seen=java.util.EnumSet.noneOf(Soldier.Action.class);
        h.succeedWhen(()->{
            seen.add(heavy.action());
            if(origin[0]==null && heavy.action()==Soldier.Action.DRAW)origin[0]=heavy.position();
            if(origin[0]!=null && heavy.action()!=Soldier.Action.IDLE)
                drift[0]=Math.max(drift[0],heavy.position().distanceToSqr(origin[0]));
            h.assertTrue(heavy.getTarget()==target && target.getHealth()<target.getMaxHealth(),"bulwark failed to fire"+status(heavy,target)+seen);
            h.assertTrue(seen.containsAll(java.util.List.of(Soldier.Action.DRAW,Soldier.Action.LOAD,
                Soldier.Action.READY,Soldier.Action.RECOIL)),"missing phase "+seen);
            h.assertTrue(origin[0]!=null && drift[0]<.04,"bulwark slid while firing "+drift[0]);
        });
    }
    @GameTest(template="field")
    public static void formation(GameTestHelper h) {
        var l=h.getLevel();
        var center=IvoryTests.ground(h);
        var target=h.makeMockPlayer(GameType.SURVIVAL);
        target.moveTo(Vec3.atCenterOf(center).add(0,0,28));
        int n=Waves.deploy(l,center,target,true,2);
        h.assertTrue(n==16,"expected 16 units, got "+n);
        var troops=l.getEntitiesOfClass(Soldier.class,new net.minecraft.world.phys.AABB(center).inflate(7,12,7));
        h.assertTrue(troops.size()==16 && troops.stream().allMatch(s -> s.getPersistentData().getBoolean(Waves.MARK))
            && troops.stream().filter(Soldier::heavy).count()==1,"bad formation or tags");
        h.succeed();
    }
    @GameTest(template="field",batch="shieldReflection",timeoutTicks=30,attempts=6,requiredSuccesses=6)
    public static void reflection(GameTestHelper h) {
        arena(h);
        var l=h.getLevel();
        var guard=h.spawn(GUARD.get(),5,3,3);
        guard.setNoAi(true);
        guard.setYRot(0);
        guard.setYBodyRot(0);
        guard.setYHeadRot(0);
        var arrow=new Arrow(l,guard.getX(),guard.getY()+1.2,guard.getZ()+3,new ItemStack(Items.ARROW),null);
        arrow.setDeltaMovement(0,0,-1);
        l.addFreshEntity(arrow);
        h.succeedWhen(() -> h.assertTrue(arrow.getOwner()==guard && arrow.getDeltaMovement().z>0 && arrow.getDeltaMovement().z<=.106 && guard.getHealth()==30,
            "expected reflection, velocity="+arrow.getDeltaMovement()+" guard yaw="+guard.getYRot()+" health="+guard.getHealth()+" owner="+arrow.getOwner()+" lastDamage="+guard.getLastDamageSource()+" fire="+guard.getRemainingFireTicks()));
    }
    @GameTest(template="field")
    public static void variants(GameTestHelper h) {
        int[][] expected={{1,3,3,5},{1,5,0,10},{1,0,5,10}};
        for(int i=1;i<=3;i++) {
            var slots=Formation.layout(i);
            int j=0;
            for(var role:java.util.List.of(HEAVY,GUARD,SHOOTER,HUSK))
                h.assertTrue(slots.stream().filter(x->x.type()==role).count()==expected[i-1][j++],"wrong unit count "+i);
        }
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,1,5));
        var egg=new ItemStack(HEAVY_EGG.get());
        var b=HEAVY.get().spawn(level,egg,null,pos,MobSpawnType.SPAWN_EGG,false,false);
        h.assertTrue(b!=null && level.getEntity(b.getUUID())==b && !Formation.member(b),"egg blocked or marked as squad");
        h.succeed();
    }
    @GameTest(template="field")
    public static void roster(GameTestHelper h) {
        var level=h.getLevel();
        Soldier g=h.spawn(GUARD.get(),2,1,2);
        g.setYRot(0);
        Soldier c=h.spawn(SHOOTER.get(),4,1,2);
        Soldier r=h.spawn(HUSK.get(),4,1,4);
        h.assertTrue(g.getHealth()==30 && g.armorAt(new Vec3(0,0,1).yRot(-g.getYRot()*0.017453292F))==6 && g.getMainHandItem().is(SHIELD.get())
            && g.getOffhandItem().isEmpty(),"guard stats/kit");
        h.assertTrue(c.getEyeHeight()>g.getBbHeight(),"shooter too short");
        c.setYRot(0); c.setYHeadRot(0); c.setYBodyRot(0);
        r.moveTo(c.position().add(0,0,-4));
        h.assertTrue(!c.aligned(r),"backwards shot");
        r.moveTo(c.position().add(0,0,4));
        h.assertTrue(c.aligned(r),"front shot");
        h.assertTrue(c.getHealth()==20 && c.getMainHandItem().is(BOW.get()),"shooter stats");
        h.assertTrue(r.getHealth()==15 && r.getAttributeValue(Attributes.ATTACK_DAMAGE)==2,"remnant stats");
        Soldier b=HEAVY.get().create(level);
        b.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6,1,6))));
        h.assertTrue(!level.addFreshEntity(b),"unmarked bulwark accepted");
        var elite=HEAVY.get().create(level);
        elite.moveTo(b.position());
        elite.getPersistentData().putBoolean(Waves.MARK,true);
        h.assertTrue(level.addFreshEntity(elite) && elite.getHealth()==40 && elite.getOffhandItem().has(DataComponents.CUSTOM_MODEL_DATA),"marked bulwark rejected or missing paint");
        CompoundTag tag=new CompoundTag();
        elite.saveWithoutId(tag);
        Soldier copy=HEAVY.get().create(level);
        copy.load(tag);
        h.assertTrue(copy.getPersistentData().getBoolean(Waves.MARK),"tag lost on save");
        elite.hurt(level.damageSources().genericKill(),1000);
        var shields=level.getEntitiesOfClass(ItemEntity.class,elite.getBoundingBox().inflate(2),i->i.getItem().is(WALL.get()));
        h.assertTrue(shields.isEmpty() || shields.size()==1 && !shields.getFirst().getItem().has(DataComponents.CUSTOM_MODEL_DATA)
            && shields.getFirst().getItem().getMaxDamage()==1400,"plain shield drop");
        h.succeed();
    }
    private static Player player(GameTestHelper h) {
        Player p=h.makeMockPlayer(GameType.SURVIVAL);
        p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3,1,3))));
        p.setYRot(0);
        p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(WALL.get()));
        p.setShiftKeyDown(true);
        return p;
    }
    @GameTest(template="field")
    public static void bracing(GameTestHelper h) {
        Player p=player(h);
        var guard=h.spawn(GUARD.get(),3,1,5);
        guard.moveTo(p.position().add(0,0,2));
        h.assertTrue(Arms.planted(p) && Arms.facing(p,Vec3.directionFromRotation(0,74))
            && !Arms.facing(p,Vec3.directionFromRotation(0,76)),"shield angle");
        var source=guard.damageSources().mobAttack(guard);
        p.hurt(source,9);
        h.assertTrue(p.getHealth()==20 && p.getMainHandItem().getDamageValue()==1,"failed to block 9");
        guard.doHurtTarget(p);
        h.assertTrue(p.getHealth()==18 && p.getMainHandItem().getDamageValue()==6,"bash must pierce and cost 5");
        Player threshold=player(h);
        threshold.hurt(source,10);
        h.assertTrue(threshold.getHealth()==10,"10 must penetrate");
        Player rear=player(h);
        rear.setYRot(180);
        rear.hurt(source,4);
        h.assertTrue(rear.getHealth()==16,"rear immunity");
        Player axe=player(h);
        guard.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_AXE));
        axe.hurt(source,5);
        h.assertTrue(!Arms.planted(axe) && axe.getHealth()==15,"axe break");
        h.succeed();
    }
    @GameTest(template="field")
    public static void arrows(GameTestHelper h) {
        var p=player(h);
        var l=h.getLevel();
        for(int n=0;n<3;n++) {
            var victim=h.spawn(EntityType.COW,2+n*2,1,6);
            ItemStack weapon=new ItemStack(n==0?Items.BOW:BOW.get());
            AbstractArrow a=n==2 ? new Arrow(l,p,new ItemStack(Items.ARROW),weapon)
                : ARROW.get().createArrow(l,new ItemStack(ARROW.get()),p,weapon);
            if(n<2) h.assertTrue(a.getType()==BOLT.get(),"vanilla projectile");
            if(n==2) BOW.get().shootProjectile(p,a,0,3,0,0,null);
            victim.hurt(l.damageSources().arrow(a,p),1);
            h.assertTrue(victim.getHealth()==(n==0?7:n==1?1:2),"wrong arrow damage "+n+" hp "+victim.getHealth());
            var effect=victim.getEffect(MobEffects.POISON);
            h.assertTrue(n==2?effect==null:effect!=null && effect.getDuration()==(n==0?60:80),"poison "+n);
        }
        h.succeed();
    }
    @GameTest(template="field")
    public static void reload(GameTestHelper h) {
        Player p=player(h);
        var bow=new ItemStack(BOW.get());
        p.setItemSlot(EquipmentSlot.MAINHAND,bow);
        p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(ARROW.get(),2));
        BOW.get().releaseUsing(bow,h.getLevel(),p,4);
        h.assertTrue(!CrossbowItem.isCharged(bow),"early charge at 23");
        BOW.get().releaseUsing(bow,h.getLevel(),p,3);
        h.assertTrue(CrossbowItem.isCharged(bow) && p.getOffhandItem().getCount()==1,"failed charge at 24");
        h.succeed();
    }

    @GameTest(template="field")
    public static void weaponGrowth(GameTestHelper h){
        var blade=new ItemStack(SABER.get());
        for(var i:java.util.List.of(SABER.get(),BOW.get(),WALL.get(),CLEAVER.get(),AXE.get()))
            h.assertTrue(new ItemStack(i).getMaxDamage()>=1200,"durability "+i);
        h.assertTrue(new ItemStack(AXE.get()).is(net.minecraft.tags.ItemTags.AXES),"missing axe tag");
        h.assertTrue(!new ItemStack(CALL.get()).isDamageableItem(),"consumable horn");
        for(int i=0;i<50;i++)Relics.advance(blade);
        var access=h.getLevel().registryAccess();
        var restored=ItemStack.parseOptional(access,(CompoundTag)blade.save(access));
        h.assertTrue(Relics.kills(restored)==50 && restored.getMaxDamage()==1616,"save/load");
        for(int i=0;i<70;i++)Relics.advance(restored);
        h.assertTrue(Relics.kills(restored)==100 && restored.getMaxDamage()==2031,"cap");
        h.assertTrue(Arms.LOAD==36 && Arms.PLAYER_LOAD==24,"reload separation");
        h.succeed();
    }
    @GameTest(template="field",batch="raised",timeoutTicks=180)
    public static void uprising(GameTestHelper h){
        arena(h);
        var s=h.spawn(AXEMAN.get(),4,3,4);
        s.setNoAi(true);
        s.emerge();
        h.runAfterDelay(95,()->h.assertTrue(s.rising() && !s.hurt(s.damageSources().generic(),1),"early vulnerability"));
        h.runAfterDelay(103,()->{
            h.assertTrue(!s.rising() && s.hurt(s.damageSources().generic(),1),"stuck in ground");
            h.succeed();
        });
    }
    @GameTest(template="field",batch="burst",timeoutTicks=160)
    public static void deathBlast(GameTestHelper h){
        var l=h.getLevel();
        arena(h);
        for(int x=1;x<=9;x++)for(int z=1;z<=9;z++){
            h.setBlock(x,6,z,net.minecraft.world.level.block.Blocks.AIR);
            h.setBlock(x,8,z,net.minecraft.world.level.block.Blocks.STONE);
        }
        var s=h.spawn(BRUTE.get(),4,3,4);
        var rider=h.spawn(SHOOTER.get(),4,5,4);
        var cow=h.spawn(EntityType.COW,6,3,4);
        var ally=h.spawn(HUSK.get(),3,3,4);
        for(var m:java.util.List.of(s,rider,cow,ally)){m.setNoAi(true);m.setNoGravity(true);}
        ally.setHealth(2);
        rider.startRiding(s,true);
        s.hurt(l.damageSources().genericKill(),1000);
        h.assertTrue(!rider.isPassenger(),"rider remained seated");
        h.runAfterDelay(92,()->{
            h.assertTrue(!s.isRemoved() && s.deathTime>85 && cow.isAlive() && ally.getHealth()==2 && ally.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD),"short fuse "+s.deathTime+" health "+ally.getHealth()+" undead "+ally.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD));
        });
        h.runAfterDelay(105,()->{
            h.assertTrue(s.isRemoved() && cow.getHealth()<10 && ally.getHealth()>2,"burst heal or hurt "+cow.getHealth()+"/"+ally.getHealth());
            h.succeed();
        });
    }
    @GameTest(template="field",batch="standards",timeoutTicks=130)
    public static void capture(GameTestHelper h){
        arena(h);
        var a=h.spawn(GUARD.get(),4,3,4);
        var b=h.spawn(AXEMAN.get(),5,3,4);
        var c=h.spawn(HUSK.get(),5,3,5);
        for(var m:java.util.List.of(a,b,c)){
            Formation.join(m,a.getUUID(),Formation.layout(1).getFirst(),0,1);
            m.finishRise();
        }
        a.hurt(a.damageSources().genericKill(),500);
        h.runAfterDelay(28,()->{
            var first=b.standard()>0?b:c;
            var last=first==b?c:b;
            h.assertTrue(first.standard()==1 && last.standard()==0 && Formation.lead(last)==first,"lost first banner");
            first.hurt(first.damageSources().genericKill(),500);
            h.succeedWhen(()->h.assertTrue(last.standard()==1,"second succession "+last.position()+" hp="+last.getHealth()+" follow="+Formation.searching(last)+" tag="+last.getPersistentData()+" drops="+h.getLevel().getEntitiesOfClass(ItemEntity.class,last.getBoundingBox().inflate(15)).stream().map(i->i.getItem()+" @"+i.position()).toList()));
        });
    }
    @GameTest(template="field",batch="elites")
    public static void mounted(GameTestHelper h){
        var l=h.getLevel();
        var center=h.absolutePos(new BlockPos(5,1,5));
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        p.moveTo(Vec3.atCenterOf(center).add(0,0,28));
        for(int x=-4;x<=14;x++)for(int z=-4;z<=14;z++)for(int y=3;y<=10;y++)
            h.setBlock(x,y,z,y==3?net.minecraft.world.level.block.Blocks.STONE:net.minecraft.world.level.block.Blocks.AIR);
        for(int i=4;i<=7;i++){
            int count=Waves.deploy(l,center,p,true,i);
            h.assertTrue(count==new int[]{23,14,20,10}[i-4],"elite "+i+" got "+count);
            int i0=i;
            var all=l.getEntitiesOfClass(Soldier.class,new net.minecraft.world.phys.AABB(center).inflate(10,15,10),m->m.isAlive() && m.rising() && m.getPersistentData().getInt("Company")==i0);
            h.assertTrue(all.size()==count && all.stream().filter(Soldier::isPassenger).count()==(i==5?3:i==6?6:1),"mount count "+i+" total "+all.size()+" riding "+all.stream().filter(Soldier::isPassenger).count());
            h.assertTrue(all.stream().anyMatch(s->s.heavy() && s.isPassenger() && s.standard()>0 && s.getVehicle() instanceof Soldier v && v.brute()),"rider officer");
            h.assertTrue(all.stream().filter(Soldier::brute).allMatch(m->m.getPassengers().size()==1
                    && m.getFirstPassenger() instanceof Soldier r && r.gunner() && Formation.same(m,r)
                    && (r.standard()>0 ? r.heavy() : !r.heavy())), "one matching rider per mount "+i);
            System.out.println("SEATS company="+i+" members="+all.size()+" mounted="+all.stream().filter(Soldier::isPassenger).count());
            all.forEach(Soldier::discard);
        }
        h.succeed();
    }

    @GameTest(template="field",batch="combat",timeoutTicks=95)
    public static void chops(GameTestHelper h){
        arena(h);
        var l=h.getLevel();
        int x=2;
        for(var type:java.util.List.of(BRUTE,AXEMAN,HEAVY)){
            var m=type.get().create(l);
            if(m.heavy())m.getPersistentData().putBoolean("santalera:egg",true);
            var start=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x,3,3)));
            m.moveTo(start);m.setYRot(0);m.setYBodyRot(0);m.setYHeadRot(0);
            m.setNoAi(!m.heavy());
            l.addFreshEntity(m);
            var foe=h.spawn(EntityType.VILLAGER,x,3,5);foe.setNoAi(true);
            m.setTarget(foe);
            if(!m.heavy())m.doHurtTarget(foe);
            if(m.brute()) {
                for(int u=1;u<=3;u++)for(int v=2;v<=4;v++){
                    h.setBlock(u,6,v,net.minecraft.world.level.block.Blocks.AIR);
                    h.setBlock(u,7,v,net.minecraft.world.level.block.Blocks.STONE);
                }
            }
            int hit=m.brute()?10:m.axeman()?5:8;
            h.runAfterDelay(m.strikeTime()-3,()->h.assertTrue(foe.getHealth()==20,"hit before chop"));
            h.runAfterDelay(m.strikeTime()+5,()->{
                h.assertTrue(foe.getHealth()==20-hit && !foe.hasEffect(MobEffects.POISON),"damage "+m+" "+foe.getHealth());
                if(m.heavy())h.assertTrue(m.getMainHandItem().is(SABER.get()),"no melee swap");
            });
            x+=3;
        }
        h.runAfterDelay(40,h::succeed);
    }
    @GameTest(template="field",batch="gear")
    public static void scavenged(GameTestHelper h){
        arena(h);
        var p=player(h);p.setShiftKeyDown(false);
        var axe=new ItemStack(AXE.get());
        p.setItemSlot(EquipmentSlot.MAINHAND,axe);
        var victim=h.spawn(EntityType.COW,3,3,6);
        victim.hurt(p.damageSources().playerAttack(p),2);
        h.assertTrue(victim.hasEffect(MobEffects.POISON) && victim.getEffect(MobEffects.POISON).getDuration()==60,"axe lacks poison");
        var saber=new ItemStack(SABER.get());
        p.setItemSlot(EquipmentSlot.MAINHAND,saber);
        victim.hurt(p.damageSources().playerAttack(p),100);
        h.assertTrue(Relics.kills(saber)==1,"no kill credit");
        var g=h.spawn(GUARD.get(),5,3,4);
        g.setYRot(0);
        h.assertTrue(g.armorAt(new Vec3(0,0,1))==6 && g.armorAt(new Vec3(1,0,0))==2 && g.armorAt(new Vec3(0,0,-1))==0,"armor arcs");
        h.assertTrue(AXE.get().isValidRepairItem(axe,new ItemStack(Items.IRON_INGOT)) && axe.get(DataComponents.TOOL).equals(new ItemStack(Items.IRON_AXE).get(DataComponents.TOOL)),"axe tool");
        h.succeed();
    }
    @GameTest(template="field",batch="distribution")
    public static void shares(GameTestHelper h){
        for(int i=1;i<=3;i++){
            var list=Formation.layout(i).stream().map(slot->slot.type().get().create(h.getLevel())).toList();
            Salvage.allocate(list);
            double blades=0,bows=0,arrows=0;
            for(var m:list){
                int n=m.getPersistentData().getInt("Blades"),k=m.getPersistentData().getInt("Bows");
                if(n>0)blades+=.25/n;
                if(k>0){bows+=.25/k;arrows+=16.0/k;}
                h.assertTrue(!m.axeman() && m.heavy()==(n>0) && m.gunner()==(k>0),"eligibility");
            }
            h.assertTrue(Math.abs(blades-.25)<.00001 && Math.abs(bows-.25)<.00001 && Math.abs(arrows-16)<.00001,"incorrect shares");
        }
        h.succeed();
    }
    @GameTest(template="field",batch="rout")
    public static void rout(GameTestHelper h){
        var s=h.spawn(HUSK.get(),4,3,4);
        Formation.join(s,java.util.UUID.randomUUID(),Formation.layout(1).getLast(),0,1);
        s.finishRise();
        s.getPersistentData().putLong("LostAt",h.getLevel().getGameTime()-399);
        Formation.orders(s);
        h.assertTrue(Formation.member(s) && !Formation.leader(s),"early rout or auto-leader");
        s.getPersistentData().putLong("LostAt",h.getLevel().getGameTime()-400);
        Formation.orders(s);
        h.assertTrue(!Formation.member(s),"formation remained after 20 seconds");
        h.succeed();
    }

    @GameTest(template="field",batch="loadout")
    public static void attributes(GameTestHelper h){
        ItemStack saber=new ItemStack(SABER.get());
        for(int i=0;i<=100;i++){
            var mods=saber.get(DataComponents.ATTRIBUTE_MODIFIERS);
            for(var e:mods.modifiers()){
                if(e.attribute().equals(Attributes.ATTACK_DAMAGE))
                    h.assertTrue(Math.abs(e.modifier().amount()+1-(7+i*.01))<.0001,"saber damage "+i);
                if(e.attribute().equals(Attributes.ATTACK_SPEED))
                    h.assertTrue(Math.abs(e.modifier().amount()+4-(.9+i*.007))<.0001,"saber speed "+i);
            }
            if(i<100)Relics.advance(saber);
        }
        var axe=new ItemStack(AXE.get());
        var vanilla=new ItemStack(Items.IRON_AXE);
        h.assertTrue(axe.get(DataComponents.ATTRIBUTE_MODIFIERS).equals(vanilla.get(DataComponents.ATTRIBUTE_MODIFIERS)),"iron axe attributes");
        var blade=new ItemStack(CLEAVER.get());
        double power=1,speed=4,sweep=0;
        for(var e:blade.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers()){
            if(e.attribute().equals(Attributes.ATTACK_DAMAGE))power+=e.modifier().amount();
            if(e.attribute().equals(Attributes.ATTACK_SPEED))speed+=e.modifier().amount();
            if(e.attribute().equals(Attributes.SWEEPING_DAMAGE_RATIO))sweep=e.modifier().amount();
        }
        h.assertTrue(power==10 && speed<.9 && 1+power*sweep==5,"cleaver numbers");
        h.succeed();
    }
    @GameTest(template="field",batch="riders",timeoutTicks=160)
    public static void fireFromBasket(GameTestHelper h){
        var l=h.getLevel();
        for(int x=1;x<=9;x++)for(int z=1;z<=9;z++)for(int y=2;y<=10;y++)
            h.setBlock(x,y,z,y==2||y==10?net.minecraft.world.level.block.Blocks.STONE:net.minecraft.world.level.block.Blocks.AIR);
        var beast=h.spawn(BRUTE.get(),4,3,2);beast.setNoAi(true);beast.setYRot(0);
        var rider=HEAVY.get().create(l);rider.getPersistentData().putBoolean("santalera:egg",true);
        rider.moveTo(beast.position().add(0,3,0));
        l.addFreshEntity(rider);rider.startRiding(beast,true);beast.positionRider(rider);
        var target=h.spawn(EntityType.VILLAGER,4,3,9);target.setNoAi(true);
        rider.setTarget(target);
        h.succeedWhen(()->h.assertTrue(rider.isPassenger() && target.getHealth()<20,"rider cannot hit "+status(rider,target)));
    }

    private static void volley(GameTestHelper h,int id,int expected){
        var l=h.getLevel();
        var at=h.absolutePos(new BlockPos(5,15,5));
        var chunk=new net.minecraft.world.level.ChunkPos(at);
        var c=new BlockPos(chunk.getMiddleBlockX(),at.getY(),chunk.getMinBlockZ()+2);
        var p=h.makeMockPlayer(GameType.CREATIVE);
        p.moveTo(Vec3.atBottomCenterOf(c).add(0,0,13));
        for(int x=-10;x<=10;x++)for(int z=-9;z<=19;z++){
            l.setBlockAndUpdate(c.offset(x,-1,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(c.offset(x,8,z),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        int n=Waves.deploy(l,c,p,true,id);
        h.assertTrue(n==Formation.layout(id).size(),"missing formation "+id+" deployed "+n);
        var area=new net.minecraft.world.phys.AABB(c).inflate(11,6,11);
        var all=l.getEntitiesOfClass(Soldier.class,area,v->v.rising() && v.getPersistentData().getInt("Company")==id);
        for(int x=-10;x<=10;x++)for(int z=-9;z<=19;z++)
            l.setBlockAndUpdate(c.offset(x,8,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var target=EntityType.VILLAGER.create(l);
        target.setNoAi(true);target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        target.setHealth(1000);target.moveTo(p.position());l.addFreshEntity(target);
        for(var s:all)s.finishRise();
        var shooters=all.stream().filter(Soldier::gunner).toList();
        h.assertTrue(shooters.size()==expected,"shooter count "+shooters.size());
        var shots=new java.util.HashSet<Soldier>();
        h.succeedWhen(()->{
            for(var bolt:l.getEntitiesOfClass(AbstractArrow.class,area.inflate(10)))
                if(bolt.getOwner() instanceof Soldier m && shooters.contains(m) && bolt.getDeltaMovement().length()>1)shots.add(m);
            h.assertTrue(shots.size()==expected,"volley "+id+" fired "+shots.size()+"/"+expected+" missing "+
                shooters.stream().filter(m->!shots.contains(m)).map(m->m.getType().toShortString()+" "+m.isPassenger()+status(m,target)).toList());
            System.out.println("VOLLEY company="+id+" shotsByDistinctShooters="+shots.size());
            all.forEach(Soldier::discard);target.discard();
        });
    }
    @GameTest(template="field",batch="volley4",timeoutTicks=200)
    public static void volley4(GameTestHelper h){volley(h,4,4);}
    @GameTest(template="field",batch="volley5",timeoutTicks=200)
    public static void volley5(GameTestHelper h){volley(h,5,3);}
    @GameTest(template="field",batch="volley6",timeoutTicks=200)
    public static void volley6(GameTestHelper h){volley(h,6,14);}
    @GameTest(template="field",batch="volley7",timeoutTicks=200)
    public static void volley7(GameTestHelper h){volley(h,7,9);}

    @GameTest(template="field",batch="resist")
    public static void setBonus(GameTestHelper h){
        var l=h.getLevel();
        for(int n=0;n<=4;n++){
            var p=h.makeMockPlayer(GameType.SURVIVAL);
            for(int i=0;i<n;i++){
                var item=Kit.PIECES.get(i).get();
                p.setItemSlot(item.getEquipmentSlot(),new ItemStack(item));
            }
            var source=new net.minecraft.world.damagesource.DamageSource(l.holderOrThrow(net.neoforged.neoforge.common.NeoForgeMod.POISON_DAMAGE));
            p.hurt(source,4);
            h.assertTrue(Math.abs(p.getHealth()-(16+n))<.01,"poison resistance "+n+" hp "+p.getHealth());
        }
        h.succeed();
    }
    @GameTest(template="field",batch="arc")
    public static void arc(GameTestHelper h){
        var l=h.getLevel();
        var m=h.spawn(BRUTE.get(),5,3,4);m.setNoAi(true);m.setYRot(0);
        var a=h.spawn(EntityType.COW,6,3,6);
        var b=h.spawn(EntityType.COW,4,3,6);
        var c=h.spawn(EntityType.COW,5,3,1);
        for(var cow:java.util.List.of(a,b,c))cow.setNoAi(true);
        m.doHurtTarget(a);
        h.runAfterDelay(25,()->{
            h.assertTrue(!a.isAlive() && !b.isAlive() && c.isAlive(),"multi-target arc");
            h.succeed();
        });
    }
    @GameTest(template="field",batch="cloth")
    public static void standards(GameTestHelper h){
        var l=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,5,5));
        for(var item:FLAGS){
            var base=item.get().getBlock();
            var wall=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id("wall_"+net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.get()).getPath()));
            h.assertTrue(base.asItem()==item.get() && wall.asItem()==item.get(),"flag item mapping");
            l.setBlockAndUpdate(pos.below(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(pos,base.defaultBlockState());
            l.removeBlock(pos.below(),false);
            h.assertTrue(l.getBlockState(pos).isAir(),"unsupported standing flag");
            l.setBlockAndUpdate(pos.south(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(pos,wall.defaultBlockState().setValue(Standard.Wall.FACE,net.minecraft.core.Direction.NORTH));
            l.removeBlock(pos.south(),false);
            h.assertTrue(l.getBlockState(pos).isAir(),"unsupported wall flag");
        }
        h.succeed();
    }

    @GameTest(template="field",batch="march",timeoutTicks=240)
    public static void patrol(GameTestHelper h){
        var l=h.getLevel();
        var c=h.absolutePos(new BlockPos(5,15,5));
        for(int x=-15;x<=15;x++)for(int z=-15;z<=15;z++){
            l.setBlockAndUpdate(c.offset(x,-1,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(c.offset(x,8,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        }
        var officer=HEAVY.get().create(l);
        var mount=BRUTE.get().create(l);
        var wing=SHOOTER.get().create(l);
        var group=java.util.List.of(officer,mount,wing);
        for(int i=0;i<3;i++){
            var mob=group.get(i);
            Formation.join(mob,officer.getUUID(),Formation.layout(4).get(i),0,4);
            mob.moveTo(Vec3.atBottomCenterOf(c).add(i==2?-1.8:0,0,i==2?2:0));
            l.addFreshEntity(mob);mob.finishRise();
        }
        officer.startRiding(mount,true);
        var start=mount.position();var wingStart=wing.position();
        h.succeedWhen(()->{
            h.assertTrue(mount.distanceToSqr(start)>4 && wing.distanceToSqr(wingStart)>1 && officer.isPassenger()
              && wing.distanceToSqr(mount)<64 && mount.getTarget()==null,"formation not moving together");
            group.forEach(Soldier::discard);
        });
    }
    @GameTest(template="field",batch="stance",timeoutTicks=140)
    public static void stance(GameTestHelper h){
        arena(h);
        var l=h.getLevel();
        var s=HEAVY.get().create(l);
        s.getPersistentData().putBoolean("santalera:egg",true);
        s.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,2))));
        l.addFreshEntity(s);
        var v=h.spawn(EntityType.VILLAGER,5,3,5);v.setNoAi(true);s.setTarget(v);
        h.runAfterDelay(5,()->{
            h.assertTrue(s.getMainHandItem().is(SABER.get()),"no saber");
            v.moveTo(s.position().add(0,0,3.8));
        });
        h.runAfterDelay(14,()->h.assertTrue(s.getMainHandItem().is(SABER.get()),"saber cancelled at boundary"));
        h.succeedWhen(()->h.assertTrue(v.getHealth()<20,"no damage after switching"));
    }
    @GameTest(template="field",batch="pulse")
    public static void pulse(GameTestHelper h){
        var l=h.getLevel();
        var corpse=h.spawn(BRUTE.get(),5,3,5);
        var undead=h.spawn(EntityType.SKELETON,5,3,7);undead.setHealth(2);
        var other=h.spawn(EntityType.COW,5,3,1);
        var before=undead.getDeltaMovement();
        Detonation.explode(corpse,l);
        h.assertTrue(undead.getHealth()>2 && before.equals(undead.getDeltaMovement()),"vanilla undead pushed or not healed");
        h.assertTrue(other.getHealth()<10 && other.getDeltaMovement().lengthSqr()>0,"living victim unaffected");
        h.succeed();
    }

    @GameTest(template="field",batch="sites")
    public static void sitePersistence(GameTestHelper h){
        var ctx=net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext.fromLevel(h.getLevel());
        var o=new BlockPos(-376,70,8);
        for(int i=0;i<=7;i++)for(int turn=0;turn<4;turn++){
            int radius=i==0?24:26;
            var first=new Outpost.Site(o,turn,i,920030L,radius);
            var second=new Outpost.Site(first.createTag(ctx));
            h.assertTrue(second.origin.equals(o) && second.roster==i && second.turn==turn && second.seed==first.seed,
                "site rerolled after reading the structure piece");
            var rotation=net.minecraft.world.level.block.Rotation.values()[turn];
            var road=new Outpost.Road(o,rotation,2);
            var restoredRoad=new Outpost.Road(road.createTag(ctx));
            h.assertTrue(restoredRoad.rotation==rotation && restoredRoad.rise==2 && restoredRoad.origin.equals(o)
                && restoredRoad.getBoundingBox().isInside(o.offset(new BlockPos(0,0,34).rotate(rotation))),
                "approach shifted on reload");
            var box=second.getBoundingBox();
            h.assertTrue(box.isInside(o.offset(-radius,17,radius)) && !box.isInside(o.offset(radius+1,0,0)),
                "structure boundary changed on reload");
        }
        h.succeed();
    }

    @GameTest(template="field",batch="sites")
    public static void garrisonSelection(GameTestHelper h){
        var random=net.minecraft.util.RandomSource.create(88421L);
        int[] counts=new int[8];
        for(int i=0;i<100000;i++)counts[Outpost.company(random)]++;
        h.assertTrue(counts[0]==0,"empty garrison");
        for(int i=1;i<=7;i++){
            double expected=i<=3?88000.0/3:3000;
            h.assertTrue(Math.abs(counts[i]-expected)<expected*.08,"company "+i+" frequency="+counts[i]);
        }
        h.succeed();
    }

    @GameTest(template="field",batch="sites")
    public static void separateIgnition(GameTestHelper h){
        var z=h.spawn(EntityType.ZOMBIE,4,3,4);
        z.igniteForSeconds(8);
        z.getPersistentData().putBoolean(Sunward.SOLAR,true);
        z.igniteForSeconds(5);
        h.assertTrue(!z.getPersistentData().getBoolean(Sunward.SOLAR) && z.isOnFire(),
            "ordinary fire incorrectly attributed to sunlight");
        z.getPersistentData().putBoolean(Sunward.SOLAR,true);
        z.lavaHurt();
        h.assertTrue(!z.getPersistentData().getBoolean(Sunward.SOLAR) && z.getHealth()<20,
            "lava incorrectly treated as sunlight");
        h.succeed();
    }

    @GameTest(template="field",batch="breach",timeoutTicks=55)
    public static void shieldShots(GameTestHelper h){
        arena(h);
        var l=h.getLevel();
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var bow=BOW.get().getDefaultInstance();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,bow);
        var front=new java.util.ArrayList<Soldier>();
        var rear=new java.util.ArrayList<LivingEntity>();
        for(int i=0;i<4;i++){
            int x=i*2+2;
            var s=(i==1?HEAVY:GUARD).get().create(l);
            s.getPersistentData().putBoolean("santalera:egg",true);
            s.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x,3,5))));
            s.setNoAi(true);s.setYRot(0);s.setYBodyRot(0);s.setYHeadRot(0);l.addFreshEntity(s);
            var v=h.spawn(EntityType.VILLAGER,x,3,2);v.setNoAi(true);
            front.add(s);rear.add(v);
            if(i==2)for(int y=3;y<6;y++)h.setBlock(x,y,4,net.minecraft.world.level.block.Blocks.STONE);
            if(i==3)s.setInvulnerable(true);
            player.moveTo(s.position().add(0,0,3));
            AbstractArrow arrow=i==1?new CarrionBolt(l,player,ARROW.get().getDefaultInstance(),bow):
                new Arrow(l,player,Items.ARROW.getDefaultInstance(),bow);
            BOW.get().shootProjectile(player,arrow,0,3,0,0,null);
            arrow.setPos(s.position().add(0,1.15,2.8));arrow.setDeltaMovement(0,0,-3.1);
            l.addFreshEntity(arrow);
        }
        h.runAfterDelay(15,()->{
            for(int i=0;i<4;i++){
                var s=front.get(i);
                h.assertTrue(s.getHealth()==s.getMaxHealth() && rear.get(i).getHealth()==20,
                    "lane "+i+" front="+s.getHealth()+" rear="+rear.get(i).getHealth());
            }
            h.succeed();
        });
    }
    @GameTest(template="field",batch="essence")
    public static void grindstone(GameTestHelper h){
        var l=h.getLevel();
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var access=net.minecraft.world.inventory.ContainerLevelAccess.create(l,h.absolutePos(new BlockPos(4,3,4)));
        var tools=new java.util.ArrayList<Item>(java.util.List.of(SHIELD.get(),WALL.get(),AXE.get(),CLEAVER.get(),BOW.get(),SABER.get()));
        Kit.PIECES.forEach(it->tools.add(it.get()));
        for(var item:tools){
            var stack=item.getDefaultInstance();stack.setDamageValue(500);
            var material=new ItemStack(ESSENCE.get(),3);
            var g=new net.minecraft.world.inventory.GrindstoneMenu(0,p.getInventory(),access);
            h.assertTrue(g.getSlot(1).mayPlace(material),"material rejected");
            g.getSlot(0).set(stack.copy());g.getSlot(1).set(material.copy());
            var result=g.getSlot(2).getItem();
            h.assertTrue(result.is(item) && result.getDamageValue()==200,"wheel "+item+" "+result);
            g.getSlot(2).onTake(p,result);
            h.assertTrue(g.getSlot(1).getItem().getCount()==2 && g.getSlot(0).getItem().isEmpty(),"wheel consumption");
            var anvil=new net.minecraft.world.inventory.AnvilMenu(0,p.getInventory(),access);
            anvil.getSlot(0).set(stack.copy());anvil.getSlot(1).set(material.copy());
            var repaired=anvil.getSlot(2).getItem();
            h.assertTrue(repaired.is(item) && repaired.getDamageValue()==200 && anvil.getCost()==1,"anvil "+item+" "+repaired);
        }
        var sword=Items.DIAMOND_SWORD.getDefaultInstance();sword.setDamageValue(400);
        h.assertTrue(Repair.restore(sword,ESSENCE.get().getDefaultInstance()).isEmpty() && CALL.get().getDefaultInstance().getMaxStackSize()==1,"whitelist / horn");
        h.succeed();
    }

    @GameTest(template="field",batch="census")
    public static void settlements(GameTestHelper h){
        var rng=new java.util.Random(7654);
        var rc=net.minecraft.util.RandomSource.create(726317);
        int[] lots=new int[4],boxes=new int[4],people=new int[4],fac=new int[4],sizes=new int[8];
        for(int k=0;k<30000;k++){
            Census v=new Census(rng.nextLong(),0);
            int count=2,n=0;
            for(var home:v.lots){
                count+=home.people();
                if(home.size()==0 || home.size()==4)continue;
                n++;lots[home.size()]++;people[home.size()]+=home.people();
                if(home.chest())boxes[home.size()]++;
                h.assertTrue(home.people()>0,"vacant house");
            }
            h.assertTrue(n>=9 && n<=11 && count>=30,"village floor");
            int id=Outpost.company(rc);
            int units=Formation.layout(id).size();
            Census c=new Census(rng.nextLong(),id);
            int total=units+9+(c.rider?1:0);
            for(int i=0;i<4;i++){
                total+=c.camp[i];fac[i]+=c.camp[i];
                h.assertTrue(c.camp[i]>=1 && c.camp[i]<=new int[]{6,6,13,10}[i],"invalid facility "+i);
            }
            h.assertTrue(total>=(id==6?55:50) && total<=(id==6?56:51) && total-units-10>=15,"garrison floor");
            sizes[id]++;
        }
        for(int i=1;i<=3;i++)h.assertTrue(Math.abs(boxes[i]/(double)lots[i]-.25*i)<.012
            && people[i]==lots[i]*(i+1),"home mean "+i);
        for(int i=0;i<4;i++)h.assertTrue(Math.abs(fac[i]/30000.0-new int[]{4,4,10,8}[i])<.05,"facility mean "+i);
        System.out.println("CENSUS houses="+java.util.Arrays.toString(lots)+" boxes="+java.util.Arrays.toString(boxes)
            +" facilities="+java.util.Arrays.toString(fac)+" rosters="+java.util.Arrays.toString(sizes));
        h.succeed();
    }

    @GameTest(template="field",batch="supply")
    public static void drops(GameTestHelper h){
        var level=h.getLevel();
        var all=java.util.List.of(GUARD,HEAVY,SHOOTER,AXEMAN,BRUTE,HUSK);
        var captured=new java.util.ArrayList<ItemEntity>();
        int total=0,arrows=0,shields=0;
        for(var unit:all){
            var m=unit.get().create(level);m.captureDrops(captured);m.getRandom().setSeed(4111);
            int essence=0;
            for(int i=0;i<600;i++){
                if(i<4){
                    var gear=Kit.PIECES.get(i).get();
                    m.setItemSlot(gear.getEquipmentSlot(),gear.getDefaultInstance());
                }
                Salvage.drops(m,level,m.damageSources().generic());
                for(var entity:captured){
                    var item=entity.getItem();
                    if(item.is(ESSENCE.get()))essence+=item.getCount();
                    if(item.is(ARROW.get()))arrows+=item.getCount();
                    if(item.is(SHIELD.get()))shields++;
                    if(item.isDamageableItem()){
                        int max=item.getMaxDamage(),left=max-item.getDamageValue();
                        h.assertTrue(max>=1200 && left*5>=max*2 && left*5<=max*3,"unworn "+item);
                        total++;
                    }
                }
                captured.clear();
            }
            h.assertTrue(essence>250 && essence<350,"essence count "+unit.get()+" "+essence);
        }
        h.assertTrue(shields>=12 && shields<=48 && arrows>160 && arrows<255,"arrows="+arrows+" shields="+shields);
        System.out.println("DROPS equipment="+total+" arrows="+arrows+" shields="+shields);
        h.succeed();
    }
    @GameTest(template="field",batch="guardline",timeoutTicks=220)
    public static void forward(GameTestHelper h){breakRanks(h,false);}
    @GameTest(template="field",batch="saddled",timeoutTicks=220)
    public static void saddled(GameTestHelper h){breakRanks(h,true);}
    static void breakRanks(GameTestHelper h,boolean mounted){
        var l=h.getLevel();
        // GameTest only entity-ticks the ticketed chunk. Keep the entire corridor inside it.
        var arena=new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(5,22,5)));
        var c=new BlockPos(arena.getMiddleBlockX(),h.absolutePos(new BlockPos(5,22,5)).getY(),arena.getMinBlockZ()+1);
        for(int x=-6;x<=6;x++)for(int z=-3;z<=20;z++){
            l.setBlockAndUpdate(c.offset(x,-1,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            for(int y=0;y<=7;y++){
                var wall=Math.abs(x)>=2 && z==7 && y<3;
                l.setBlockAndUpdate(c.offset(x,y,z),(wall || y==7?net.minecraft.world.level.block.Blocks.STONE:net.minecraft.world.level.block.Blocks.AIR).defaultBlockState());
            }
        }
        l.setDayTime(16000);
        var lead=HEAVY.get().create(l);
        var group=new java.util.ArrayList<Soldier>();
        group.add(lead);
        if(mounted)group.add(BRUTE.get().create(l));
        for(int i=0;i<9;i++)group.add((i<3?GUARD:i<6?AXEMAN:HUSK).get().create(l));
        var v=EntityType.IRON_GOLEM.create(l);v.setNoAi(true);
        v.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,13)));l.addFreshEntity(v);
        int n=0;
        for(var m:group){
            int k=m.gunner() || m.brute()?-1:n++;
            float side=k<0?0:(k%3-1)*2;
            float row=k<0?0:2+k/3;
            Formation.join(m,lead.getUUID(),new Formation.Slot(HUSK,side,row),0,1);
            m.moveTo(Vec3.atBottomCenterOf(c).add(-side,0,row));
            m.setTarget(v);m.finishRise();
            if(k<0)m.setNoAi(true);
            l.addFreshEntity(m);
        }
        if(mounted)lead.startRiding(group.get(1),true);
        h.succeedWhen(()->{
            h.assertTrue(v.getHealth()<v.getMaxHealth() && group.stream().anyMatch(m->m.escort && m.distanceToSqr(lead.getRootVehicle())<25)
                  && group.stream().anyMatch(m->!m.gunner() && !m.brute() && m.distanceToSqr(v)<9),"advance or escort failed "+v.getHealth()+" target="+v.position()+" alive="+v.isAlive()+" los="+lead.hasLineOfSight(v)+" "+group.stream().map(m->m.tickCount+"/"+m.position().subtract(lead.position())+"/"+m.escort+"/"+(m.getTarget()==v)+"/"+m.isAlive()).toList());
            group.forEach(Entity::discard);v.discard();
        });
    }

    @GameTest(template="field",batch="cadence",timeoutTicks=650)
    public static void cadence(GameTestHelper h){
        arena(h);
        var l=h.getLevel();
        var s=HEAVY.get().create(l);
        s.getPersistentData().putBoolean("santalera:egg",true);
        s.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,3,2))));l.addFreshEntity(s);
        var v=h.spawn(EntityType.VILLAGER,5,3,9);v.setNoAi(true);
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(250);v.setHealth(250);s.setTarget(v);
        int[] ticks={0,0,0,0};
        int[] prev={0,0,0,0};
        h.succeedWhen(()->{
            if(s.action()==Soldier.Action.READY)ticks[0]++;
            if(s.action()==Soldier.Action.LOAD)ticks[1]++;
            if(s.action()==Soldier.Action.RECOIL && s.elapsed()==0){
                // Each completed load has an independent -3..+3 tick offset. Verify the
                // actual duration, the quarter-tick carry and the allowed variation per shot.
                int base=36+ticks[0]-prev[0]+6;
                int expected=36+(base+prev[2])/4;
                int loaded=ticks[1]-prev[1];
                if(loaded!=s.loadTicks() || Math.abs(loaded-expected)>3)
                    throw new IllegalStateException("unexpected load "+loaded+" vs "+s.loadTicks()+" base "+expected);
                prev[0]=ticks[0];prev[1]=ticks[1];prev[2]=(base+prev[2])%4;prev[3]+=loaded-expected;
                ticks[2]++;ticks[3]+=6;
            }
            h.assertTrue(ticks[2]>=6 && v.getHealth()<250,"no sustained fire "+java.util.Arrays.toString(ticks));
            int baseline=36*ticks[2]+ticks[0]+ticks[3],actual=ticks[0]+ticks[1]+ticks[3];
            h.assertTrue(Math.abs(baseline*5-(actual-prev[3])*4)<=3,"cadence "+baseline+" vs "+actual);
            System.out.println("CADENCE old="+baseline+" actual="+actual+" shots="+ticks[2]);
        });
    }
    static Soldier trial(GameTestHelper h,java.util.function.Supplier<EntityType<Soldier>> type,int x,int z,Soldier chief){
        var m=type.get().create(h.getLevel());
        m.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x,3,z))));
        Formation.join(m,chief==null?m.getUUID():chief.getUUID(),new Formation.Slot(type,0,0),0,1);
        m.finishRise();m.setPersistenceRequired();
        h.getLevel().addFreshEntity(m);return m;
    }
    @GameTest(template="field",batch="modes",timeoutTicks=170)
    public static void modes(GameTestHelper h){
        arena(h);
        var a=trial(h,AXEMAN,3,4,null);
        var b=trial(h,HUSK,3,5,a);
        // The wandering exception must not push the otherwise stationary subjects.
        for(int z=1;z<=9;z++)for(int y=3;y<=5;y++)h.setBlock(6,y,z,net.minecraft.world.level.block.Blocks.STONE);
        var p=trial(h,GUARD,8,5,a);
        Orders.apply(a,true,Orders.ACT,Orders.STILL,false);
        Orders.apply(a,true,Orders.HATE,Orders.ALL,false);
        Orders.apply(b,false,Orders.HATE,0,false);
        Orders.apply(p,false,Orders.ACT,Orders.WALK,false);
        var anchor=a.position();
        h.runAfterDelay(24,()->{
            h.assertTrue(a.getTarget()==null && b.getHealth()==15 && a.position().distanceTo(anchor)<.4,"quiet leaked "+status(a,b)+" anchor="+anchor);
            h.assertTrue(Orders.plan(b).hate()==0 && Orders.plan(p).action()==Orders.WALK,"precedence");
            Orders.apply(a,true,Orders.ACT,0,false);
            Orders.apply(b,false,Orders.ACT,Orders.STILL,false);
            var victim=h.spawn(EntityType.COW,3,3,2);victim.setNoAi(true);
            h.assertTrue(!Orders.eligible(a,b,Orders.resolve(a)) && a.comrade(b),"same company selected");
            h.succeedWhen(()->{
                h.assertTrue(victim.getHealth()<10 && b.getHealth()==15,"external target only "+status(a,victim));
                Orders.apply(a,false,Orders.ACT,0,false);
                Orders.apply(a,true,Orders.HATE,0,true);
                h.assertTrue(a.getTarget()==null && !Orders.fighting(a) && Orders.resolve(b).hate()==0,"reset");
            });
        });
    }
    @GameTest(template="field",batch="animals",timeoutTicks=140)
    public static void animalOrders(GameTestHelper h){
        arena(h);
        var cow=h.spawn(EntityType.COW,3,3,3);
        var other=h.spawn(EntityType.COW,3,3,4);other.setNoAi(true);
        var sheep=h.spawn(EntityType.SHEEP,3,3,8);sheep.setNoAi(true);
        Orders.apply(cow,false,Orders.HATE,Orders.OTHER,false);
        var start=cow.position();
        h.succeedWhen(()->{
            h.assertTrue(cow.getTarget()==sheep && cow.distanceTo(sheep)<3 && start.distanceTo(cow.position())>1 && sheep.getHealth()==8,
                "passive chase "+cow.getTarget()+" distance "+cow.distanceTo(sheep));
            Orders.apply(cow,false,Orders.HATE,0,false);
            h.assertTrue(cow.getTarget()==null,"passive reset");
        });
    }
    static void duelTest(GameTestHelper h,int kind){
        arena(h);
        if(kind==2)for(int x=1;x<=9;x++)for(int z=1;z<=9;z++){
            h.setBlock(x,6,z,net.minecraft.world.level.block.Blocks.AIR);
            h.setBlock(x,7,z,net.minecraft.world.level.block.Blocks.STONE);
        }
        var a=trial(h,kind==0?AXEMAN:kind==1?SHOOTER:BRUTE,5,3,null);
        var b=trial(h,HUSK,5,kind==1?9:5,null);b.setHealth(2);
        var ally=trial(h,HUSK,7,4,a);
        var c=trial(h,HUSK,4,5,b);
        Orders.apply(b,true,Orders.ACT,Orders.STILL,false);
        Orders.apply(ally,false,Orders.ACT,Orders.STILL,false);
        Orders.duel(a,b);
        h.assertTrue(Orders.resolve(a).duel().contains(Orders.squad(b)) && Orders.resolve(b).duel().contains(Orders.squad(a)),"two way");
        if(kind!=2)c.discard();
        h.succeedWhen(()->{
            h.assertTrue(b.isDeadOrDying() && (kind!=2 || c.getHealth()==5) && ally.getHealth()==15,"duel "+kind+" "+status(a,b)+" other="+c.getHealth());
            System.out.println("TRIAL duel="+kind+" victim="+b.getHealth()+" secondary="+c.getHealth()+" ally="+ally.getHealth());
            Orders.unpair(Ledger.of(h.getLevel()),Orders.squad(a));
            h.assertTrue(Orders.resolve(b).duel()==null && Orders.resolve(a).duel()==null,"clear duel");
        });
    }
    @GameTest(template="field",batch="duel0",timeoutTicks=140)
    public static void duelSword(GameTestHelper h){duelTest(h,0);}
    @GameTest(template="field",batch="duel1",timeoutTicks=165)
    public static void duelBolt(GameTestHelper h){duelTest(h,1);}
    @GameTest(template="field",batch="duel2",timeoutTicks=140)
    public static void duelCleave(GameTestHelper h){duelTest(h,2);}
    @GameTest(template="field",batch="ledger")
    public static void guideAndTransfer(GameTestHelper h){
        var l=h.getLevel();
        var ledger=new Ledger();
        var leader=trial(h,HEAVY,2,2,null);
        var beast=trial(h,BRUTE,2,2,leader);
        var soldier=trial(h,HUSK,5,4,leader);
        leader.startRiding(beast,true);
        Ledger.enlist(java.util.List.of(leader,beast,soldier));
        var u=java.util.UUID.randomUUID();var v=java.util.UUID.randomUUID();
        Orders.apply(leader,true,Orders.HATE,2,false);
        Orders.apply(soldier,false,Orders.ACT,1,false);
        ledger.record(leader,u);leader.standard(0);soldier.standard(1);
        h.assertTrue(Orders.resolve(soldier).hate()==2 && Orders.resolve(soldier).action()==1,"orders lost with flag");
        Formation.abandon(soldier);
        h.assertTrue(Orders.resolve(soldier).hate()==0 && Orders.resolve(soldier).action()==1,"rout");
        ledger.record(soldier,v);
        h.assertTrue(ledger.pages(u)==8 && ledger.pages(v)==4,"book too early");
        var restored=new Ledger(ledger.save(new CompoundTag(),l.registryAccess()));
        restored.record(beast,null);
        h.assertTrue(restored.pages(u)==392 && restored.pages(v)==260,"kill participation");
        h.succeed();
    }
    @GameTest(template="field",batch="rates")
    public static void rates(GameTestHelper h){
        var level=h.getLevel();
        for(boolean army:new boolean[]{false,true}){
            var items=new java.util.HashMap<Item,Integer>();
            var drops=new java.util.ArrayList<ItemEntity>();
            int n=2400;
            for(var type:java.util.List.of(GUARD,HEAVY,BRUTE,SHOOTER,AXEMAN,HUSK)){
                var m=type.get().create(level);
                if(army){
                    Formation.join(m,java.util.UUID.randomUUID(),Formation.layout(4).getFirst(),0,4);
                    Formation.abandon(m);
                }
                m.getRandom().setSeed(33848);m.captureDrops(drops);
                int meat=0,ess=0;
                for(int i=0;i<n;i++){
                    if(type==HUSK)m.setItemSlot(EquipmentSlot.HEAD,Kit.PIECES.getFirst().get().getDefaultInstance());
                    Salvage.drops(m,level,m.damageSources().generic());
                    for(var drop:drops){
                        var item=drop.getItem();
                        if(item.is(Items.ROTTEN_FLESH))meat+=item.getCount();
                        if(item.is(ESSENCE.get()))ess++;
                        items.merge(item.getItem(),item.getCount(),Integer::sum);
                    }
                    drops.clear();
                }
                h.assertTrue(meat>n*.85 && ess>n*.44 && ess<n*.56,"materials "+type+" "+meat+" "+ess);
            }
            System.out.println("TRIAL gear army="+army+" each="+n+" "+items);
            double ratio=army?.25:1;
            for(var i:java.util.List.of(CLEAVER.get(),WALL.get(),Kit.PIECES.getFirst().get()))
                h.assertTrue(Math.abs(items.get(i)/(double)n-.5*ratio)<.05,"gear rate "+i);
            for(var i:java.util.List.of(BOW.get(),SHIELD.get(),SABER.get(),AXE.get())){
                double base=i==AXE.get()?.15:.05;
                h.assertTrue(Math.abs(items.get(i)/(double)n-base*ratio)<.025,"weapon rate "+i);
            }
            h.assertTrue(Math.abs(items.get(ARROW.get())/(double)n-.34)<.04,"arrow rate");
        }
        h.succeed();
    }
    @GameTest(template="field",batch="practice",timeoutTicks=255)
    public static void practice(GameTestHelper h){
        arena(h);
        var m=trial(h,HEAVY,4,3,null);
        var target=h.spawn(EntityType.VILLAGER,4,3,5);target.setNoAi(true);
        var pos=m.position();
        Orders.apply(m,false,Orders.ACT,Orders.SHOOT,false);
        Orders.train(m,target);
        boolean[] fired={false},cut={false};
        h.succeedWhen(()->{
            if(!fired[0] && target.getHealth()==12 && m.getMainHandItem().is(BOW.get()) && m.position().distanceTo(pos)<.2){
                fired[0]=true;
                Orders.apply(m,false,Orders.ACT,Orders.STILL,false);
                h.runAfterDelay(18,()->{
                    h.assertTrue(target.getHealth()==12 && m.getTarget()==null && !m.isNoAi(),"standby");
                    Orders.apply(m,false,Orders.ACT,Orders.BLADE,false);
                    Orders.train(m,target);
                });
            }
            if(fired[0] && target.getHealth()==4 && m.getMainHandItem().is(SABER.get()))cut[0]=true;
            h.assertTrue(cut[0],"blade after bow fired="+fired[0]+" "+status(m,target));
            Orders.apply(m,false,Orders.ACT,0,false);
            h.assertTrue(Orders.resolve(m).pin()==null && m.getMainHandItem().is(BOW.get()),"clear practice");
        });
    }
    @GameTest(template="field",batch="vanilla",timeoutTicks=180)
    public static void vanillaAggression(GameTestHelper h){
        arena(h);
        var zombie=h.spawn(EntityType.ZOMBIE,5,3,5);
        var sheep=h.spawn(EntityType.SHEEP,5,3,8);sheep.setNoAi(true);
        Orders.apply(zombie,false,Orders.HATE,Orders.ALL,false);
        h.succeedWhen(()->{
            h.assertTrue(sheep.getHealth()<8 && zombie.getTarget()==sheep,"vanilla zombie did not attack sheep");
            Orders.apply(zombie,false,Orders.HATE,0,false);
            h.assertTrue(zombie.getTarget()==null && !Orders.resolve(zombie).active(),"vanilla reset");
        });
    }
    @GameTest(template="field",batch="filter",timeoutTicks=145)
    public static void factionFilter(GameTestHelper h){
        arena(h);
        var a=trial(h,SHOOTER,5,2,null);
        var b=trial(h,AXEMAN,6,3,null);
        var c=trial(h,HUSK,3,2,a);
        var victim=h.spawn(EntityType.COW,5,3,8);victim.setNoAi(true);
        Orders.apply(b,false,Orders.ACT,Orders.STILL,false);
        Orders.apply(c,false,Orders.ACT,Orders.STILL,false);
        Orders.apply(a,false,Orders.HATE,Orders.OTHER,false);
        h.assertTrue(!Orders.eligible(a,b,Orders.resolve(a)) && !Orders.eligible(a,c,Orders.resolve(a)),"faction");
        h.succeedWhen(()->h.assertTrue(victim.getHealth()<10 && a.getTarget()==victim && b.getHealth()==30 && c.getHealth()==15,"other species "+status(a,victim)));
    }
    @GameTest(template="field",batch="staffArrows",timeoutTicks=155)
    public static void friendlyShots(GameTestHelper h){
        arena(h);
        var a=trial(h,SHOOTER,5,2,null);
        var b=trial(h,HUSK,5,8,a);
        Orders.apply(b,false,Orders.ACT,Orders.STILL,false);
        Orders.apply(a,false,Orders.HATE,Orders.ALL,false);
        h.succeedWhen(()->h.assertTrue(b.getHealth()<15 && a.getTarget()==b,"friendly fire "+status(a,b)));
    }
    @GameTest(template="field",batch="lore")
    public static void lore(GameTestHelper h){
        var l=h.getLevel();
        var player=net.neoforged.neoforge.common.util.FakePlayerFactory.get(l,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"SandalTest"));
        var ledger=Ledger.of(l);var id=player.getUUID();
        var unit=trial(h,HUSK,4,3,null);
        var horse=trial(h,BRUTE,5,5,unit);
        var rider=trial(h,SHOOTER,5,5,unit);
        rider.startRiding(horse,true);
        Ledger.enlist(java.util.List.of(unit,horse,rider));
        rider.hurt(l.damageSources().playerAttack(player),100);
        h.assertTrue((ledger.pages(id)&65)==1 && (ledger.pages(id)&256)==0,"rider entry "+ledger.pages(id));
        unit.hurt(l.damageSources().playerAttack(player),100);
        horse.hurt(l.damageSources().genericKill(),1000);
        h.assertTrue((ledger.pages(id)&325)==325,"final kill missing");
        var saved=ledger.save(new CompoundTag(),l.registryAccess());
        h.assertTrue(new Ledger(saved).pages(id)==ledger.pages(id),"save");
        h.succeed();
    }
    @GameTest(template="field",batch="shares15")
    public static void basicShares(GameTestHelper h){
        var l=h.getLevel();var captured=new java.util.ArrayList<ItemEntity>();
        for(int id=1;id<=3;id++){
            int blades=0,bows=0,arrows=0;
            var team=new java.util.ArrayList<Soldier>();int index=0;
            for(var slot:Formation.layout(id)){
                var s=slot.type().get().create(l);
                Formation.join(s,team.isEmpty()?s.getUUID():team.getFirst().getUUID(),slot,0,id);
                team.add(s);s.getRandom().setSeed(9842+71*index++);s.captureDrops(captured);
            }
            Salvage.allocate(team);
            for(int pass=0;pass<1600;pass++)for(var s:team)if(s.gunner() || s.guard()){
                Salvage.drops(s,l,s.damageSources().generic());
                for(var drop:captured){
                    var item=drop.getItem();
                    if(item.is(SABER.get())){h.assertTrue(s.heavy(),"prop sword dropped");blades++;}
                    if(item.is(BOW.get()))bows++;
                    if(item.is(ARROW.get()))arrows+=item.getCount();
                }
                captured.clear();
            }
            System.out.println("TRIAL mean formation="+id+" count=1600 blades="+blades+" bows="+bows+" arrows="+arrows);
            h.assertTrue(Math.abs(blades/1600.0-.25)<.07 && Math.abs(bows/1600.0-.25)<.07 && Math.abs(arrows/1600.0-16)<.45,"mean "+id);
        }
        h.succeed();
    }
    @GameTest(template="field",batch="provenance")
    public static void reloadOrders(GameTestHelper h){
        arena(h);
        var l=h.getLevel();var a=trial(h,AXEMAN,3,3,null);
        var r=trial(h,SHOOTER,4,3,a);
        var b=trial(h,BRUTE,5,3,a);
        r.startRiding(b,true);Ledger.enlist(java.util.List.of(a,r,b));
        Orders.apply(a,true,Orders.HATE,Orders.ALL,false);
        Orders.apply(r,false,Orders.ACT,Orders.SHOOT,false);
        h.assertTrue(!Orders.eligible(r,b,Orders.resolve(r)) && !Orders.eligible(b,r,Orders.resolve(b)),"rider chain");
        var saved=r.saveWithoutId(new CompoundTag());
        var copy=SHOOTER.get().create(l);copy.load(saved);
        var p=Orders.resolve(copy);
        h.assertTrue(p.action()==Orders.SHOOT && p.hate()==Orders.ALL && Formation.same(a,copy) &&
            copy.getAttributeBaseValue(Attributes.FOLLOW_RANGE)==Soldier.SPOT,"orders/range after reload "+p+" "+copy.getAttributeBaseValue(Attributes.FOLLOW_RANGE));
        h.succeed();
    }
    @GameTest(template="field",batch="vanillaLoot")
    public static void vanillaLoot(GameTestHelper h){
        arena(h);
        var l=h.getLevel();
        int count=0;
        for(int k=0;k<50;k++){
            var z=h.spawn(EntityType.ZOMBIE,4,3,4);
            z.hurt(l.damageSources().genericKill(),1000);
            for(var d:l.getEntitiesOfClass(ItemEntity.class,z.getBoundingBox().inflate(1))){
                d.discard();
                if(d.getItem().is(Items.ROTTEN_FLESH))count+=d.getItem().getCount();
                h.assertTrue(!d.getItem().is(ESSENCE.get()),"vanilla dropped essence");
            }
            z.discard();
        }
        h.assertTrue(count>0,"missing vanilla flesh");
        System.out.println("TRIAL vanilla kills=50 flesh="+count+" essence=0");
        h.succeed();
    }

    @GameTest(template="field",batch="coalitions",timeoutTicks=130)
    public static void coalitions(GameTestHelper h){
        arena(h);
        var a=trial(h,AXEMAN,2,3,null);var b=trial(h,HUSK,2,4,null);
        var c=trial(h,HUSK,8,4,null);var d=trial(h,AXEMAN,8,3,null);
        var ledger=Ledger.of(h.getLevel());
        var old=new net.minecraft.nbt.CompoundTag();
        old.putUUID(Orders.DUEL,Orders.squad(b));
        h.assertTrue(Orders.opponents(old).contains(Orders.squad(b)),"old duel");
        Orders.duel(a,b);Orders.duel(a,c);
        h.assertTrue(Orders.resolve(a).duel().size()==2,"lost 1 vs 2");
        Orders.duel(d,b);
        h.assertTrue(!Orders.duel(a,d),"allied fire");
        for(var member:java.util.List.of(a,d))
            h.assertTrue(Orders.resolve(member).duel().equals(java.util.Set.of(Orders.squad(b),Orders.squad(c))),"bad left");
        for(var member:java.util.List.of(b,c))
            h.assertTrue(Orders.resolve(member).duel().equals(java.util.Set.of(Orders.squad(a),Orders.squad(d))),"bad right");
        h.succeedWhen(()->{
            h.assertTrue(b.getHealth()<15 && c.getHealth()<15,"missing actual damage");
            Orders.unpair(ledger,Orders.squad(a));
            h.assertTrue(Orders.resolve(a).duel()==null && Orders.resolve(c).duel().equals(java.util.Set.of(Orders.squad(d))),"leave");
        });
    }
    @GameTest(template="field",batch="breakthrough",timeoutTicks=410)
    public static void shieldBreakthrough(GameTestHelper h){
        arena(h);
        var a=trial(h,HEAVY,5,1,null);var b=trial(h,HEAVY,5,9,null);
        b.setYRot(180);b.setYBodyRot(180);b.setYHeadRot(180);
        Orders.duel(a,b);
        h.succeedWhen(()->{
            h.assertTrue(b.getHealth()<40 || a.getHealth()<40,"shield deadlock "+status(a,b));
            System.out.println("TRIAL shields closed="+a.distanceTo(b)+" hp="+a.getHealth()+"/"+b.getHealth());
        });
    }

    @GameTest(template="field",batch="shortBounce",timeoutTicks=45)
    public static void shortBounce(GameTestHelper h){
        arena(h);
        var guard=h.spawn(GUARD.get(),5,3,3);
        guard.setNoAi(true);guard.setYRot(0);
        var shooter=trial(h,SHOOTER,5,6,null);
        shooter.setNoAi(true); // Two wild soldiers would correctly ignore friendly arrows.
        var l=h.getLevel();
        var arrow=new Arrow(l,guard.getX(),guard.getY()+1.3,guard.getZ()+2,
                new ItemStack(Items.ARROW),null);
        arrow.setOwner(shooter);
        arrow.setDeltaMovement(0,0,-3.15);
        l.addFreshEntity(arrow);
        h.runAfterDelay(20,()->{
            double distance=arrow.getZ()-guard.getZ();
            System.out.println("TRIAL rebound from guard centre="+distance+" hp="+shooter.getHealth());
            h.assertTrue(arrow.getOwner()==guard && distance>.5 && distance<1.95
                && arrow.getY()<guard.getY()+.25 && guard.getHealth()==30 && shooter.getHealth()==20,"rebound "+distance);
            h.succeed();
        });
    }
    @GameTest(template="field",batch="mergeOrders")
    public static void mergeOrders(GameTestHelper h){
        arena(h);
        var a=trial(h,HEAVY,2,3,null);var b=trial(h,HUSK,2,4,null);
        var c=trial(h,HUSK,8,4,null);var d=trial(h,AXEMAN,8,3,null);
        var friend=trial(h,SHOOTER,2,2,a);
        Orders.apply(friend,false,Orders.HATE,Orders.OTHER,false);
        Orders.duel(a,b);Orders.duel(c,d);Orders.duel(a,c);
        var targetSet=java.util.Set.of(Orders.squad(b),Orders.squad(c));
        var tag=Ledger.of(h.getLevel()).save(new CompoundTag(),h.getLevel().registryAccess());
        var restored=new Ledger(tag.copy()).data.getCompound("Orders"+Orders.squad(d));
        h.assertTrue(Orders.opponents(restored).equals(targetSet) && Orders.resolve(a).duel().equals(targetSet)
             && Orders.resolve(friend).duel()==null,"save/exception");
        a.deflected(b);a.penetrated();a.deflected(c);
        h.assertTrue(!a.pressing(c),"successful bolt must reset");
        a.deflected(c);
        h.assertTrue(a.pressing(c) && !a.pressing(b),"wrong shield wall");
        a.deflected(b);
        h.assertTrue(!a.pressing(b),"one block cannot transfer a rush");
        a.deflected(c);a.deflected(c);
        Orders.apply(a,true,Orders.ACT,Orders.SHOOT,false);
        h.assertTrue(!a.pressing(c),"stationary drill priority");
        h.succeed();
    }

    @GameTest(template="field",batch="ledger17")
    public static void readersAndReserves(GameTestHelper h){
        var l=h.getLevel();
        var ledger=Ledger.of(l);
        var a=java.util.UUID.randomUUID();var b=java.util.UUID.randomUUID();
        ledger.bookmark(a,"007",true);ledger.bookmark(b,"015",true);
        ledger.bookmark(a,"003",true);ledger.bookmark(a,"003",false);ledger.bookmark(a,"101",true);
        var boss=trial(h,HEAVY,2,2,null);
        var horse=trial(h,BRUTE,3,3,boss);
        var rider=trial(h,SHOOTER,3,3,boss);
        rider.startRiding(horse,true);
        Ledger.enlist(java.util.List.of(boss,horse,rider));
        rider.stopRiding();
        ledger.record(boss,a);ledger.record(horse,b);ledger.record(horse,a);
        var extra=trial(h,HUSK,4,4,boss);
        Formation.abandon(rider);
        ledger.record(rider,a);
        h.assertTrue(ledger.profile(a).getLong("kills009")==0,"forgot late member");
        var restored=new Ledger(ledger.save(new CompoundTag(),l.registryAccess()));
        restored.record(extra,null);
        var p=restored.profile(a);var q=restored.profile(b);
        h.assertTrue(p.getBoolean("star007") && !p.contains("star003") && !p.contains("star101")
            && !q.contains("star007") && q.getBoolean("star015"),"bookmarks");
        h.assertTrue(p.getLong("kills001")==1 && q.getLong("kills005")==1 && p.getLong("kills005")==0
            && p.getLong("kills007")==1 && q.getLong("kills007")==1 && p.getLong("kills009")==1
            && q.getLong("kills009")==1,"counts "+p+" "+q);
        h.succeed();
    }
    @GameTest(template="field",batch="trueBreak17",timeoutTicks=100)
    public static void trueBreak(GameTestHelper h){
        arena(h);
        var l=h.getLevel();var guard=h.spawn(GUARD.get(),5,3,3);
        guard.setYRot(0);guard.setYHeadRot(0);
        var shield=guard.getMainHandItem();
        h.assertTrue(shield.getMaxDamage()==1200 && !guard.shattered(),"shield");
        shield.setDamageValue(1199);
        var enemy=h.spawn(EntityType.VILLAGER,5,3,5);
        enemy.setNoAi(true);
        var arrow=new Arrow(l,guard.getX(),guard.getY()+1,guard.getZ()+1.15,new ItemStack(Items.ARROW),null);
        arrow.setDeltaMovement(0,0,-1);l.addFreshEntity(arrow);
        h.succeedWhen(()->{
            h.assertTrue(guard.knife() && guard.shattered() && !guard.hasShield() && guard.interval()==18
                && guard.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)==.23 && enemy.getHealth()==14,
                "broken "+guard.shattered()+status(guard,enemy));
            var copy=GUARD.get().create(l);copy.load(guard.saveWithoutId(new CompoundTag()));
            h.assertTrue(copy.shattered() && copy.knife() && copy.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)==.23,"break lost");
        });
    }
    @GameTest(template="field",batch="corner17",timeoutTicks=110)
    public static void cornered(GameTestHelper h){
        arena(h);
        var archer=h.spawn(SHOOTER.get(),5,3,4);
        var target=h.spawn(EntityType.VILLAGER,5,3,5);
        target.setNoAi(true);archer.setTarget(target);
        boolean[] cut={false};
        h.succeedWhen(()->{
            if(!cut[0] && target.getHealth()==14 && archer.knife()){
                cut[0]=true;target.moveTo(archer.position().add(0,0,5));
            }
            h.assertTrue(cut[0] && archer.getMainHandItem().is(BOW.get()) && archer.action()==Soldier.Action.LOAD,
                "no cut or return "+status(archer,target));
        });
    }
    @GameTest(template="field",batch="unstoppable17",timeoutTicks=45)
    public static void unstoppable(GameTestHelper h){
        arena(h);
        for(int x=1;x<=9;x++)for(int z=1;z<=9;z++){
            h.setBlock(x,6,z,net.minecraft.world.level.block.Blocks.AIR);
            h.setBlock(x,7,z,net.minecraft.world.level.block.Blocks.STONE);
        }
        var l=h.getLevel();var brute=h.spawn(BRUTE.get(),5,3,4);
        var target=h.spawn(EntityType.VILLAGER,5,3,6);target.setNoAi(true);
        var second=h.spawn(EntityType.VILLAGER,6,3,6);second.setNoAi(true);
        brute.setYRot(0);brute.setTarget(target);
        h.assertTrue(brute.getAttributeBaseValue(Attributes.KNOCKBACK_RESISTANCE)==.65 && brute.doHurtTarget(target),"start");
        for(int i=1;i<15;i++){
            final int step=i;
            h.runAfterDelay(i,()->{
                float hp=brute.getHealth();brute.invulnerableTime=0;
                var arrow=new Arrow(l,brute.getX(),brute.getY()+1,brute.getZ()+1,new ItemStack(Items.ARROW),null);
                boolean ranged=(step&1)==1;
                brute.hurt(ranged?l.damageSources().arrow(arrow,target):l.damageSources().mobAttack(target),2);
                h.assertTrue(Math.abs(hp-brute.getHealth()-(ranged?1.3:2))<.001 && brute.slicing() && brute.elapsed()==step,
                    "damage/timing "+step+" "+brute.elapsed()+" "+hp+" "+brute.getHealth());
            });
        }
        h.runAfterDelay(16,()->{
            h.assertTrue(target.getHealth()==10 && second.getHealth()==10 && brute.slicing(),"cleave "+status(brute,target));
            h.succeed();
        });
    }
    @GameTest(template="field",batch="registry17")
    public static void pausedSet(GameTestHelper h){
        var registry=h.getLevel().registryAccess();
        h.assertTrue(!registry.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).containsKey(id("homelands")),"placement enabled");
        for(String name:java.util.List.of("zombie_village","zombie_camp"))
            h.assertTrue(registry.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).containsKey(id(name)),"legacy structure missing");
        for(var type:Ledger.TYPES)h.assertTrue(SpawnEggItem.byId(type.get())!=null,"egg missing");
        h.succeed();
    }

    @GameTest(template="field",batch="arrowCredit17")
    public static void finalBlowOnly(GameTestHelper h){
        arena(h);
        var l=h.getLevel();
        var player=net.neoforged.neoforge.common.util.FakePlayerFactory.get(l,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"SandalBow"));
        var ledger=Ledger.of(l);
        var archer=h.spawn(SHOOTER.get(),3,3,4);
        var arrow=new Arrow(l,player,new ItemStack(Items.ARROW),null);
        archer.hurt(l.damageSources().arrow(arrow,player),99);
        var guard=h.spawn(GUARD.get(),4,3,4);
        guard.hurt(l.damageSources().thorns(player),99);
        var husk=h.spawn(HUSK.get(),5,3,4);
        husk.hurt(l.damageSources().playerAttack(player),1);husk.hurt(l.damageSources().genericKill(),1000);
        var t=ledger.profile(player.getUUID());
        h.assertTrue(archer.isDeadOrDying() && guard.isDeadOrDying() && husk.isDeadOrDying()
            && t.getLong("kills001")==1 && t.getLong("kills002")==0 && t.getLong("kills003")==0,"wrong credit "+t);
        h.succeed();
    }
    @GameTest(template="field",batch="line17",timeoutTicks=165)
    public static void coveredFire(GameTestHelper h){
        arena(h);
        var cover=h.spawn(GUARD.get(),5,3,6);cover.setNoAi(true);
        var shooter=h.spawn(SHOOTER.get(),5,3,4);
        var foe=h.spawn(EntityType.VILLAGER,5,3,9);
        foe.setNoAi(true);shooter.setTarget(foe);
        h.onEachTick(()->h.assertTrue(!shooter.knife() && shooter.getZ()<cover.getZ(),"overtook front"));
        h.succeedWhen(()->h.assertTrue(foe.getHealth()<20 && foe.hasEffect(MobEffects.POISON),"no cover shot "+status(shooter,foe)));
    }
    @GameTest(template="field",batch="loot17")
    public static void noPropSwords(GameTestHelper h){
        arena(h);var l=h.getLevel();
        var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(l,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"LootTest"));
        var weapon=Items.IRON_SWORD.getDefaultInstance();
        weapon.enchant(l.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOOTING),3);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,weapon);
        for(var type:java.util.List.of(GUARD,SHOOTER)){
            var m=h.spawn(type.get(),3,3,4);
            m.getPersistentData().putInt("Blades",1);
            m.setItemSlot(EquipmentSlot.MAINHAND,SABER.get().getDefaultInstance());
            m.setDropChance(EquipmentSlot.MAINHAND,2);
            var loot=new java.util.ArrayList<ItemEntity>();m.captureDrops(loot);
            m.hurt(l.damageSources().playerAttack(p),500);
            h.assertTrue(m.isDeadOrDying() && loot.stream().noneMatch(e->e.getItem().is(SABER.get())),"prop leaked");
        }
        h.succeed();
    }

    @GameTest(template="field",batch="staged",timeoutTicks=160)
    public static void stagedArmies(GameTestHelper h){
        arena(h);
        var a=trial(h,AXEMAN,2,3,null);var b=trial(h,HUSK,2,4,null);
        var c=trial(h,HUSK,8,4,null);var d=trial(h,AXEMAN,8,3,null);
        var friend=trial(h,SHOOTER,1,5,a);
        var draft=new BattleDraft(true);
        h.assertTrue(!draft.add(friend,true),"non-leader edited a legion");
        Orders.apply(a,true,Orders.ACT,Orders.STILL,false);
        draft.add(a,true);draft.add(d,true);draft.add(c,false);draft.add(b,false);
        draft.add(b,false);
        h.assertTrue(draft.roster.size()==4,"duplicate");
        h.runAfterDelay(15,()->{
            for(var v:java.util.List.of(a,b,c,d,friend))
                h.assertTrue(Orders.resolve(v).duel()==null && v.getTarget()==null,"started while staging");
            d.standard(0);
            h.assertTrue(draft.start(h.getLevel())!=null && Orders.resolve(b).duel()==null && Orders.resolve(a).quiet(),"lost leader partial start");
            d.standard(1);
            h.assertTrue(draft.start(h.getLevel())==null,"start denied");
            for(var v:java.util.List.of(a,d,friend))
                h.assertTrue(Orders.resolve(v).duel().equals(java.util.Set.of(Orders.squad(b),Orders.squad(c))) && !Orders.resolve(v).quiet(),"alliance incomplete");
            var conflict=new BattleDraft(true);
            conflict.add(a,true);conflict.add(d,false);
            h.assertTrue(conflict.start(h.getLevel())!=null && Orders.resolve(a).duel().size()==2,"alliance split");
            h.succeedWhen(()->{
                h.assertTrue(!Orders.permittedHit(a,d) && !Orders.permittedHit(c,b) && Orders.permittedHit(a,c),"friendly fire");
                h.assertTrue(b.getHealth()<15 && c.getHealth()<15,"no actual hits");
                System.out.println("STAGED 2v2 hit both targets, hp="+b.getHealth()+"/"+c.getHealth());
            });
        });
    }
    @GameTest(template="field",batch="direct",timeoutTicks=170)
    public static void directedAttack(GameTestHelper h){
        arena(h);
        var a=trial(h,AXEMAN,3,3,null);var b=trial(h,HUSK,3,4,a);
        var bystander=trial(h,HUSK,4,3,a);
        var draft=new BattleDraft(false);
        draft.add(a,true);draft.add(b,false);
        h.assertTrue(!Orders.resolve(a).active() && draft.start(h.getLevel())==null,"individual start");
        h.assertTrue(!Orders.resolve(b).active() && Orders.permittedHit(a,b) && !Orders.permittedHit(a,bystander),"wrong side");
        h.succeedWhen(()->{
            h.assertTrue(b.getHealth()<15 && bystander.getHealth()==15,"did not hit chosen target");
            Orders.individual(a,Orders.AUTO,java.util.Set.of());
            h.assertTrue(!Orders.resolve(a).active() && a.getTarget()==null && !Orders.permittedHit(a,b),"reset failed");
            System.out.println("DIRECT selected hp="+b.getHealth()+" bystander="+bystander.getHealth());
        });
    }
    @GameTest(template="field",batch="mutual",timeoutTicks=160)
    public static void stagedMobs(GameTestHelper h){
        arena(h);
        var a=h.spawn(EntityType.ZOMBIE,3,3,3);
        var b=h.spawn(EntityType.ZOMBIE,3,3,5);
        var c=h.spawn(EntityType.COW,5,3,5);
        var draft=new BattleDraft(false);draft.mutual=true;
        draft.add(a,true);draft.add(c,true);draft.add(b,false);
        h.assertTrue(draft.start(h.getLevel())==null && !Orders.permittedHit(a,c) && Orders.permittedHit(b,c),"mutual roster");
        h.succeedWhen(()->{
            h.assertTrue(a.getHealth()<20 && b.getHealth()<20 && c.getTarget()==b,"ordinary mobs did not fight");
            System.out.println("MUTUAL vanilla zombies hp="+a.getHealth()+"/"+b.getHealth()+" cow chase OK");
        });
    }

    @GameTest(template="field",batch="releaseEgg")
    public static void adults(GameTestHelper h){
        var level=h.getLevel();var p=h.makeMockPlayer(GameType.CREATIVE);
        var eggs=new java.util.ArrayList<>(java.util.List.of(ARCHER_EGG,GUARD_EGG,REMNANT_EGG,HEAVY_EGG,BRUTE_EGG,AXE_EGG));
        eggs.addAll(IVORY_EGGS);
        for(var egg:eggs){
            var stack=new ItemStack(egg.get());
            var type=java.util.stream.Stream.concat(Ledger.TYPES.stream(),HOST.stream()).map(t->t.get()).filter(t->t==egg.get().getType(stack)).findFirst().orElseThrow();
            var unit=(Soldier)type.create(level);
            h.assertTrue(egg.get().spawnOffspringFromSpawnEgg(p,unit,type,level,unit.position(),stack).isEmpty(),"egg child "+type);
            var nbt=new CompoundTag();unit.addAdditionalSaveData(nbt);
            nbt.putBoolean("IsBaby",true);unit.readAdditionalSaveData(nbt);
            h.assertTrue(!unit.isBaby(),"baby NBT "+type);
        }
        var zombie=EntityType.ZOMBIE.create(level);zombie.setBaby(true);
        h.assertTrue(zombie.isBaby(),"changed vanilla zombie");h.succeed();
    }
    @GameTest(template="field",batch="releaseBook")
    public static void discovery(GameTestHelper h){
        var l=h.getLevel();
        var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(l,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Reader"));
        var book=Ledger.of(l);var id=p.getUUID();
        h.assertTrue(Ledger.known(book.view(id,true),28) && Ledger.known(book.view(id,true),318),"creative");
        h.assertTrue(!Ledger.known(book.view(id,false),28) && !Ledger.known(book.view(id,false),318),"leaked creative view");
        for(var entry:ItemIndex.PAGES.values()){
            var stack=entry.stack();p.getInventory().setItem(0,stack);
            net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),stack);
            p.getInventory().setItem(0,ItemStack.EMPTY);
            h.assertTrue(Ledger.known(book.view(id,false),entry.code()),entry.path());
        }
        var rider=SHOOTER.get().create(l);var mount=BRUTE.get().create(l);
        Ledger.pair(rider,mount);book.record(rider,id);
        h.assertTrue(Ledger.known(book.view(id,false),0) && !Ledger.known(book.view(id,false),6),"partial ride");
        book.record(mount,null);
        var restored=new Ledger(book.save(new CompoundTag(),l.registryAccess()));
        var view=restored.view(id,false);
        h.assertTrue(Ledger.known(view,6) && !Ledger.known(view,4) && Ledger.known(view,318),"save");
        h.assertTrue(!Ledger.known(restored.view(java.util.UUID.randomUUID(),false),318),"shared");h.succeed();
    }
    @GameTest(template="field",batch="releaseSun",timeoutTicks=135)
    public static void noon(GameTestHelper h){
        var l=h.getLevel();var c=IvoryTests.ground(h);
        l.setDayTime(6000);l.updateSkyBrightness();
        var units=new java.util.ArrayList<Soldier>();
        for(int i=0;i<4;i++){
            var mob=(i%2==0?HUSK:PIKET).get().create(l);
            var at=c.offset(0,0,8*i);
            mob.moveTo(Vec3.atBottomCenterOf(at));mob.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
            if(i<2){
                for(int x=3;x<=7;x++)for(int z=-2;z<=2;z++)l.setBlockAndUpdate(at.offset(x,3,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                h.assertTrue(mob.isSunSensitive(),"sun disabled for lone unit");
            }else{
                mob.getPersistentData().putUUID(Formation.UNIT,mob.getUUID());
                mob.getPersistentData().putUUID(Formation.LEAD,mob.getUUID());
                mob.standard(i==2?1:8);
                mob.getPersistentData().putInt("Company",i==2?1:8);
                h.assertTrue(!mob.isSunSensitive(),"legion vulnerable");
            }
            l.addFreshEntity(mob);units.add(mob);
        }
        h.runAfterDelay(85,()->{
            for(int i=0;i<4;i++){
                var m=units.get(i);
                h.assertTrue(m.isAlive() && (i<2?!l.canSeeSky(m.blockPosition()):!m.isOnFire() && m.getHealth()==m.getMaxHealth()),"daylight "+i+" "+m.position()+" health "+m.getHealth());
                m.discard();
            }
            l.setDayTime(17600);l.updateSkyBrightness();h.succeed();
        });
    }
}
