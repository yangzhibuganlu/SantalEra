package dev.santalera;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
import static dev.santalera.SantalEra.*;

@GameTestHolder(ID)
@PrefixGameTestTemplate(false)
public class IvoryTests {
    static BlockPos ground(GameTestHelper h){
        var l=h.getLevel();
        l.setDayTime(17600);l.updateSkyBrightness();
        var at=h.absolutePos(new BlockPos(5,24,5));
        var chunk=new net.minecraft.world.level.ChunkPos(at);
        // These extended ranges exceed the 11x11 test template. GameTestRunner releases
        // the tickets after the batch. No force loading in the shipped AI or projectiles.
        for(int a=-1;a<=1;a++)for(int b=-1;b<=3;b++)l.setChunkForced(chunk.x+a,chunk.z+b,true);
        var c=new BlockPos(chunk.getMiddleBlockX(),at.getY(),chunk.getMinBlockZ()+5);
        for(int x=-10;x<=10;x++)for(int z=-11;z<=48;z++)
            l.setBlockAndUpdate(c.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        return c;
    }
    static LivingEntity target(GameTestHelper h,BlockPos pos){
        var v=EntityType.VILLAGER.create(h.getLevel());v.setNoAi(true);
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);v.setHealth(1000);
        v.moveTo(Vec3.atBottomCenterOf(pos));h.getLevel().addFreshEntity(v);return v;
    }
    @GameTest(template="field",batch="ivoryArmy")
    public static void rolls(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,22)));
        int[][] expect={{10,5,2,1,0},{15,0,2,5,0},{15,3,0,0,3},{6,16,0,0,1},{0,0,15,3,3},{0,2,0,7,9}};
        for(int i=8;i<=13;i++){
            int n=Waves.deploy(l,c,p,true,i);int[] counts=new int[5];
            var all=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11,6,11),m->m.company()!=0 && m.isAlive() && Math.abs(m.getY()-c.getY())<3);
            h.assertTrue(n>0 && n==all.size(),"deploy "+i+" n="+n+" found="+all.size());
            var leader=all.stream().filter(x->x.standard()>0).findFirst().orElseThrow();
            h.assertTrue(leader.standard()==i && leader.isPassenger()==(i>=10) && (i==10||i==11?leader.bow():leader.knight()),"officer "+i);
            for(var s:all){
                counts[HOST.stream().map(t->t.get()).toList().indexOf(s.getType())]++;
                h.assertTrue(Formation.lead(s)==leader && s.rising() && s.getPersistentData().getInt(Ledger.COUNT)==n,"registry");
                if(s.horse())h.assertTrue(s.getFirstPassenger() instanceof Ivory,"empty mount");
                else if(i<=10){
                    int[] expected=expect[i-8];
                    int total=s.knight()?expected[3]:s.bow()?expected[1]:s.gun()?expected[2]:expected[0]+expected[1];
                    h.assertTrue(s.getPersistentData().getInt("santalera:issued_main")==total,"equipment pool "+i);
                    if(s.bow())h.assertTrue(s.getPersistentData().getInt("santalera:issued_side")==expected[0]+expected[1],"sidearm pool");
                }
                for(var a:BoneGear.ARMOR)h.assertTrue(!s.knight() || s.getItemBySlot(a.get().getEquipmentSlot()).is(a.get()),"issued armor");
            }
            h.assertTrue(Arrays.equals(counts,expect[i-8]),"roster "+i+" "+Arrays.toString(counts));
            System.out.println("IVORY roster "+i+" "+n+" "+leader.getType()+" "+Arrays.toString(counts));
            all.forEach(Entity::discard);
        }
        for(int i=0;i<100;i++){
            var horse=(Ivory)STEED.get().create(l);
            horse.finalizeSpawn(l,l.getCurrentDifficultyAt(c),MobSpawnType.NATURAL,null);
            h.assertTrue(horse.getPassengers().size()==1 && horse.getFirstPassenger() instanceof Ivory v &&
                (v.bow() || v.knight()) && !Formation.member(v),"wild riders");
        }
        h.succeed();
    }
    static void ranks(GameTestHelper h,int id){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,22)));
        h.assertTrue(Waves.deploy(l,c,p,true,id)==(id==11?23:21),"deployment");
        var all=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11,6,11),m->m.company()!=0 && m.isAlive() && Math.abs(m.getY()-c.getY())<3);
        var dummy=target(h,c.offset(0,0,21));
        for(var s:all){s.finishRise();if(!s.horse())s.setTarget(dummy);if(!s.gunner() && !s.horse() && !s.knight())Orders.apply(s,false,Orders.ACT,Orders.STILL,false);}
        Set<Ivory> shooters=new HashSet<>();Set<Ivory> high=new HashSet<>();
        h.succeedWhen(()->{
            for(var shot:l.getEntitiesOfClass(Projectile.class,new AABB(c).inflate(30))){
                if(shot.getOwner() instanceof Ivory m && all.contains(m)){
                    shooters.add(m);
                    if(shot.getPersistentData().getFloat(BoneBow.DRAWN)==4)high.add(m);
                }
            }
            h.assertTrue(shooters.size()==(id==11?16:15),"fired "+shooters.size()+" missing "+all.stream().filter(m->m.gunner()&&!shooters.contains(m)).map(m->m.action()+" "+m.position()+" ticks="+m.tickCount+" "+m.getTarget()).toList());
            h.assertTrue(high.size()==(id==11?10:0),"arcs "+high.size());
            h.assertTrue(dummy.getHealth()<1000,"no hits "+dummy.position()+" "+dummy.tickCount+" "+all.get(1).getTarget());
            System.out.println("IVORY volley "+id+" "+shooters.size()+" arc="+high.size()+" health="+dummy.getHealth());
            all.forEach(Entity::discard);dummy.discard();
        });
    }
    @GameTest(template="field",batch="ivory11",timeoutTicks=196)
    public static void archers(GameTestHelper h){ranks(h,11);}
    @GameTest(template="field",batch="ivory12",timeoutTicks=218)
    public static void muskets(GameTestHelper h){ranks(h,12);}

    @GameTest(template="field",batch="ivoryPierce")
    public static void gunDamage(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var gun=(Ivory)MUSKET.get().create(l);gun.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(gun);
        var v=target(h,c.offset(0,0,4));v.getAttribute(Attributes.ARMOR).setBaseValue(16);
        var bullet=new BoneShot(l,gun);
        bullet.getPersistentData().putBoolean("santalera:gunner",true);
        bullet.setDeltaMovement(0,0,3.2);l.addFreshEntity(bullet);
        h.succeedWhen(()->{
            h.assertTrue(Math.abs(v.getHealth()-991.2)<.01,"expected 8.8 loss "+v.getHealth());
            v.discard();gun.discard();
        });
    }
    @GameTest(template="field",batch="ivoryLiveFire",timeoutTicks=145)
    public static void matchlock(GameTestHelper h){
        var l=h.getLevel();var c=ground(h).above(105);
        // Isolate the firing lane from projectiles still flying out of the brigade tests.
        for(int x=-2;x<=2;x++)for(int z=-2;z<=6;z++)l.setBlockAndUpdate(c.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var gun=(Ivory)MUSKET.get().create(l);
        gun.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(gun);
        var v=EntityType.IRON_GOLEM.create(l);
        v.setNoAi(true);v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);v.setHealth(1000);
        v.moveTo(gun.position().add(0,0,3.4));l.addFreshEntity(v);Orders.apply(gun,false,Orders.ACT,Orders.SHOOT,false);
        v.getAttribute(Attributes.ARMOR).setBaseValue(16);
        int[] prime={-1};
        h.runAfterDelay(139,()->{gun.discard();v.discard();});
        h.succeedWhen(()->{
            if(gun.action()==Soldier.Action.PRIME && prime[0]<0)prime[0]=gun.tickCount;
            h.assertTrue(prime[0]>=0 && gun.tickCount-prime[0]>=Ivory.LOAD && Math.abs(v.getHealth()-991.2)<.01 && v.getLastHurtByMob()==gun,
                    "no loaded AI hit "+gun.action()+" "+prime[0]+" "+v.getHealth());
            System.out.println("IVORY live gun tick "+prime[0]+" to "+gun.tickCount+" armor16 health="+v.getHealth());
            v.discard();gun.discard();
        });
    }
    @GameTest(template="field",batch="ivoryRide",timeoutTicks=280)
    public static void charge(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var horse=(Ivory)STEED.get().create(l);horse.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(horse);
        var rider=(Ivory)KNIGHT.get().create(l);rider.moveTo(horse.position());l.addFreshEntity(rider);rider.startRiding(horse,true);
        var v=target(h,c.offset(0,0,6));rider.setTarget(v);
        boolean[] flags=new boolean[4];
        h.succeedWhen(()->{
            if(horse.getZ()<c.getZ()-3)flags[0]=true;
            if(flags[0] && horse.action()==Soldier.Action.CHARGE)flags[1]=true;
            if(flags[1] && v.getHealth()==998)flags[2]=true;
            if(flags[2] && v.getHealth()<=938 && horse.action()==Soldier.Action.RETREAT)flags[3]=true;
            h.assertTrue(flags[3],"charge "+Arrays.toString(flags)+" "+horse.action()+" "+horse.position()+" "+v.position()+" "+v.getHealth()+" "+rider.action());
            System.out.println("IVORY charge+5 strikes "+v.getHealth());
            v.discard();rider.discard();horse.discard();
        });
    }
    @GameTest(template="field",batch="ivoryIntel",timeoutTicks=124)
    public static void indirect(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var dummy=target(h,c.offset(0,0,14));
        var scout=(Ivory)PIKET.get().create(l);
        scout.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,10)));l.addFreshEntity(scout);
        Formation.join(scout,scout.getUUID(),new Formation.Slot(PIKET,0,10),0,8);scout.finishRise();
        scout.setNoAi(true);scout.setTarget(dummy);scout.seen=Volley.observe(scout,dummy);
        var bow=(Ivory)LONGBOWMAN.get().create(l);bow.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(bow);
        Formation.join(bow,scout.getUUID(),new Formation.Slot(LONGBOWMAN,0,0),0,8);bow.finishRise();
        var wild=(Ivory)LONGBOWMAN.get().create(l);wild.moveTo(Vec3.atBottomCenterOf(c.offset(2,0,0)));l.addFreshEntity(wild);Orders.apply(wild,false,Orders.ACT,Orders.SHOOT,false);
        for(int x=-6;x<=6;x++)for(int y=0;y<3;y++)l.setBlockAndUpdate(c.offset(x,y,7),Blocks.STONE.defaultBlockState());
        h.assertTrue(!bow.hasLineOfSight(dummy) && Volley.report(wild)==null && Volley.report(bow)!=null,"sight");
        boolean[] fired={false};
        h.succeedWhen(()->{
            for(var shot:l.getEntitiesOfClass(AbstractArrow.class,new AABB(c).inflate(21)))
                if(shot.getOwner()==bow && shot.getY()>c.getY()+3 && shot.getZ()>c.getZ()+7)fired[0]=true;
            h.assertTrue(fired[0] && bow.tickCount>62 && Volley.report(bow)==null && wild.getTarget()==null,"indirect "+bow.action()+" fired="+fired[0]+" wild="+wild.getTarget());
            System.out.println("IVORY wall cleared, report expired");
            for(var m:List.of(dummy,bow,wild,scout))m.discard();
        });
    }

    @GameTest(template="field",batch="ivoryScout",timeoutTicks=148)
    public static void mountedArchery(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var horse=(Ivory)STEED.get().create(l);horse.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(horse);
        var rider=(Ivory)LONGBOWMAN.get().create(l);rider.moveTo(horse.position());l.addFreshEntity(rider);rider.startRiding(horse,true);
        var v=target(h,c.offset(0,0,14));rider.setTarget(v);
        boolean[] ok={false,false};
        h.succeedWhen(()->{
            if(horse.distanceToSqr(Vec3.atBottomCenterOf(c))>6 && horse.distanceTo(v)>14)ok[0]=true;
            if(l.getEntitiesOfClass(AbstractArrow.class,new AABB(c).inflate(26)).stream().anyMatch(a->a.getOwner()==rider))ok[1]=true;
            h.assertTrue(ok[0] && ok[1] && horse.action()!=Soldier.Action.CHARGE && rider.getVehicle()==horse,
                "skirmish "+horse.position()+" "+Arrays.toString(ok));
            System.out.println("IVORY mounted skirmish "+horse.distanceTo(v));
            rider.discard();horse.discard();v.discard();
        });
    }
    @GameTest(template="field",batch="ivoryBanner",timeoutTicks=170)
    public static void succession(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var king=(Ivory)KNIGHT.get().create(l);king.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(king);
        var foot=(Ivory)PIKET.get().create(l);foot.moveTo(king.position().add(.75,0,0));l.addFreshEntity(foot);
        Formation.join(king,king.getUUID(),Formation.layout(8).getFirst(),0,8);
        Formation.join(foot,king.getUUID(),new Formation.Slot(PIKET,2,0),0,8);
        king.finishRise();foot.finishRise();
        var zombie=HUSK.get().create(l);zombie.moveTo(king.position().add(0,0,12));l.addFreshEntity(zombie);
        Formation.join(zombie,zombie.getUUID(),new Formation.Slot(HUSK,0,0),180,1);
        zombie.finishRise();
        h.assertTrue(!Orders.eligible(foot,zombie,Orders.NORMAL) && !Orders.eligible(zombie,foot,Orders.NORMAL),"hostile by default");
        h.assertTrue(Orders.duel(king,zombie),"duel refused");
        king.hurt(king.damageSources().genericKill(),500);
        h.succeedWhen(()->{
            h.assertTrue(foot.standard()==8 && Formation.lead(foot)==foot && (zombie.getHealth()<=12 || !zombie.isAlive())
                && foot.getHealth()<=8,"flag="+foot.standard()+" pos="+foot.position()+" "+foot.getPersistentData()+" health="+foot.getHealth()+"/"+zombie.getHealth());
            System.out.println("IVORY flag inherited, duel damage "+foot.getHealth()+" "+zombie.getHealth());
            foot.discard();zombie.discard();
        });
    }
    @GameTest(template="field",batch="ivoryDrops")
    public static void equipment(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);int[] hp={10,15,30,30,50},armor={0,0,2,0,0}; // before the first equipment attribute update
        for(int i=0;i<5;i++){
            var s=(Ivory)HOST.get(i).get().create(l);
            h.assertTrue(s.getMaxHealth()==hp[i] && s.getArmorValue()==armor[i] && SpawnEggItem.byId(s.getType())!=null,"attributes "+i);
            s.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(s);
            h.assertTrue(!s.canAddPassenger(h.makeMockPlayer(GameType.SURVIVAL)),"player rider");
            s.hurt(s.damageSources().genericKill(),500);
        }
        for(var item:l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(c).inflate(3)))
            h.assertTrue(BoneGear.ARMOR.stream().anyMatch(x->item.getItem().is(x.get()))
                || List.of(BoneGear.LONGBOW.get(),BoneGear.DAGGER.get(),BoneGear.SWORD.get(),BoneGear.GUN.get()).contains(item.getItem().getItem())
                || item.getItem().is(Items.BONE) || item.getItem().is(BoneGear.ESSENCE.get()) || item.getItem().is(BoneGear.ROUND.get()) && item.getItem().getCount()>=2 && item.getItem().getCount()<=5,"unexpected item "+item.getItem());
        h.succeed();
    }
    @GameTest(template="field",batch="ivoryLanes")
    public static void lines(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,22)));
        h.assertTrue(Waves.deploy(l,c,p,true,12)==21,"missing grid");
        var all=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11,6,11),m->m.company()!=0 && m.isAlive() && Math.abs(m.getY()-c.getY())<3);
        for(int distance:new int[]{10,14,18,24,36,45}){
        var v=target(h,c.offset(0,0,distance));
        for(var m:all)m.finishRise();
        for(var m:all){m.setTarget(v);m.drill();}
        int clear=0;
        for(var m:all)if(m.gunner() && m.depth()>5){
            var path=Volley.aim(m,Volley.observe(m,v).point());
            h.assertTrue(path!=null && path.high()==(m.bow() && v.position().subtract(m.position()).horizontalDistance()>=36),"incorrect path "+distance+" from "+m.position()+" target "+v.position());
            var start=path.start();var step=path.velocity();
            for(int k=0;k<path.ticks();k++){
                var end=start.add(step);
                for(var other:all)if(other!=m)
                    h.assertTrue(other.getBoundingBox().clip(start,end).isEmpty(),"line obstructed at "+distance+" from "+m.position()+" to "+other.position());
                start=end;step=step.scale(.99).add(0,m.gun()?-.028:-.05,0);
            }
            clear++;
        }
        h.assertTrue(clear==5,"lost lanes");
        System.out.println("IVORY grid nominal clear lines "+clear+" at "+distance);v.discard();
        }
        all.forEach(Entity::discard);h.succeed();
    }

    @GameTest(template="field",batch="ivoryAlternation",timeoutTicks=398)
    public static void alternating(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,32)));
        Waves.deploy(l,c,p,true,12);
        var all=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11));
        var v=target(h,c.offset(0,0,21));
        for(var m:all){m.finishRise();if(!m.gunner())Orders.apply(m,false,Orders.ACT,Orders.STILL,false);}
        Set<UUID> shots=new HashSet<>();
        Map<Ivory,Integer> guns=new HashMap<>();
        Set<Ivory> reloading=new HashSet<>();
        List<Integer> waves=new ArrayList<>();
        h.succeedWhen(()->{
            for(var m:all)if(m.gun() && m.action()==Soldier.Action.PRIME && m.getZ()-c.getZ()<5.75)reloading.add(m);
            for(var b:l.getEntitiesOfClass(BoneShot.class,new AABB(c).inflate(35))){
                if(b.getOwner() instanceof Ivory gun && all.contains(gun) && shots.add(b.getUUID())){
                    h.assertTrue(gun.getZ()-c.getZ()>5.75,"shot from back "+gun.position());
                    guns.merge(gun,1,Integer::sum);
                    int wave=gun.depth()>5?1:gun.depth()>3?2:3;
                    if(waves.isEmpty() || waves.getLast()!=wave)waves.add(wave);
                }
            }
            h.assertTrue(guns.size()==15 && reloading.size()==15 && guns.values().stream().allMatch(n->n>=2)
                && waves.equals(List.of(1,2,3,1,2,3)),"rotation "+waves+" "+guns.values()+" reloading "+reloading.size()+
                all.stream().filter(Ivory::gun).map(m->m.action()+" z="+(m.getZ()-c.getZ())).toList());
            System.out.println("IVORY alternating "+waves+" "+guns.values()+" reload="+reloading.size());
            all.forEach(Entity::discard);v.discard();
        });
    }
    @GameTest(template="field",batch="ivorySwitch",timeoutTicks=162)
    public static void rangeSwitch(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var archer=(Ivory)LONGBOWMAN.get().create(l);
        archer.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(archer);
        var v=target(h,c.offset(0,0,42));
        boolean[] state=new boolean[3];
        h.succeedWhen(()->{
            if(archer.action()==Soldier.Action.LOB && archer.stance()==2)state[0]=true;
            for(var arrow:l.getEntitiesOfClass(AbstractArrow.class,new AABB(c).inflate(20))){
                if(arrow.getOwner()!=archer)continue;
                if(!state[1] && arrow.getPersistentData().getFloat(BoneBow.DRAWN)==4){
                    state[1]=true;arrow.discard();v.moveTo(archer.position().add(0,0,5));
                }
                if(arrow.getPersistentData().getFloat(BoneBow.DRAWN)==6)state[2]=true;
            }
            h.assertTrue(state[0] && state[1] && state[2] && v.getHealth()<=994,"range switch "+Arrays.toString(state)+" hp="+v.getHealth());
            System.out.println("IVORY 42m lob to 5m hit "+v.getHealth());
            v.discard();archer.discard();
        });
    }
    @GameTest(template="field",batch="ivoryClose",timeoutTicks=158)
    public static void breakRanks(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var leader=(Ivory)KNIGHT.get().create(l);
        var unit=(Ivory)PIKET.get().create(l);
        var v=target(h,c.offset(0,0,17));
        for(var m:List.of(leader,unit)){
            m.moveTo(Vec3.atBottomCenterOf(c.offset(m==unit?2:0,0,0)));l.addFreshEntity(m);
            Formation.join(m,leader.getUUID(),new Formation.Slot(m==leader?KNIGHT:PIKET,0,0),0,11);m.finishRise();
        }
        Orders.apply(leader,false,Orders.ACT,Orders.STILL,false);
        int[] start={0};
        h.succeedWhen(()->{
            if(start[0]==0 && unit.slicing())start[0]=unit.tickCount;
            h.assertTrue(leader.getArmorValue()==16 && start[0]>0 && unit.tickCount-start[0]>=7 && v.getHealth()<=997,
                "advance "+unit.position()+" hp="+v.getHealth()+" armor="+leader.getArmorValue()+" range="+unit.distanceTo(v)+" action="+unit.action()+" target="+unit.getTarget());
            System.out.println("IVORY infantry advance "+unit.distanceTo(leader)+" windup="+(unit.tickCount-start[0])+" armor="+leader.getArmorValue());
            v.discard();leader.discard();unit.discard();
        });
    }
    @GameTest(template="field",batch="ivoryRecord")
    public static void reading(GameTestHelper h){
        var l=h.getLevel();var ledger=new Ledger();var who=UUID.randomUUID();
        for(int id=8;id<=14;id++){
            List<Soldier> group=new ArrayList<>();
            var slots=Formation.layout(id);
            for(var slot:slots){
                var m=slot.type().get().create(l);group.add(m);
                Formation.join(m,group.getFirst().getUUID(),slot,0,id);
            }
            Formation.mountAll(slots,group);Ledger.enlist(group);
            for(var m:group){ledger.record(m,who);ledger.record(m,who);}
            h.assertTrue(ledger.profile(who).getLong("kills"+Ledger.IDS.get(id+14))==1,"company record "+id);
            group.forEach(Entity::discard);
        }
        h.assertTrue(ledger.profile(who).getLong("kills021")==6 && ledger.profile(who).getLong("kills022")==12 &&
            ledger.profile(who).getLong("kills020")==18,"pair record "+ledger.profile(who));
        h.succeed();
    }
    @GameTest(template="field",batch="mountedCrossbow",timeoutTicks=200)
    public static void mountedOnly(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var mount=BRUTE.get().create(l);mount.moveTo(Vec3.atBottomCenterOf(c));mount.setNoAi(true);l.addFreshEntity(mount);
        var rider=HEAVY.get().create(l);
        Formation.join(rider,rider.getUUID(),new Formation.Slot(HEAVY,0,0),0,7);rider.finishRise();
        Formation.join(mount,rider.getUUID(),new Formation.Slot(BRUTE,0,0),0,7);mount.finishRise();
        rider.moveTo(mount.position().add(0,3,0));
        h.assertTrue(l.addFreshEntity(rider) && rider.startRiding(mount,true),"spawn rider");mount.positionRider(rider);
        rider.brokenShield();
        var v=target(h,c.offset(0,0,2));rider.setTarget(v);
        boolean[] blade={false};
        h.succeedWhen(()->{
            if(rider.slicing() || rider.getMainHandItem().is(SABER.get()))blade[0]=true;
            h.assertTrue(!blade[0] && rider.isPassenger() && rider.getMainHandItem().is(BOW.get()) &&
                (v.getHealth()<1000 || l.getEntitiesOfClass(AbstractArrow.class,new AABB(c).inflate(10)).stream().anyMatch(a->a.getOwner()==rider)),
                "mounted crossbow "+blade[0]+" "+rider.action()+" "+v.getHealth());
            v.discard();rider.discard();mount.discard();
        });
    }

    @GameTest(template="field",batch="ivoryDay",timeoutTicks=110)
    public static void daylight(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);l.setDayTime(6000);l.updateSkyBrightness();
        var unit=(Ivory)KNIGHT.get().create(l);
        unit.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(unit);
        h.succeedWhen(()->{
            h.assertTrue(unit.tickCount>=40 && !unit.isOnFire() && unit.getArmorValue()==16,"issued helmet failed daylight or defense");
            unit.discard();l.setDayTime(17600);l.updateSkyBrightness();
        });
    }
    @GameTest(template="field",batch="ivoryWings",timeoutTicks=165)
    public static void flanking(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,26)));
        Waves.deploy(l,c,p,true,13);
        var all=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11));
        var enemies=new ArrayList<LivingEntity>();
        for(int dx=-6;dx<=6;dx+=3)enemies.add(target(h,c.offset(dx,0,11)));
        for(var m:all){
            m.finishRise();
            if(!m.knight() && !m.horse())Orders.apply(m,false,Orders.ACT,Orders.STILL,false);
        }
        Set<UUID> targets=new HashSet<>();
        double[] far={0};
        h.succeedWhen(()->{
            for(var m:all)if(m.horse()){
                var rider=(Ivory)m.getFirstPassenger();
                if(m.action()==Soldier.Action.CHARGE && rider!=null && rider.getTarget()!=null)targets.add(rider.getTarget().getUUID());
                far[0]=Math.max(far[0],m.position().subtract(Vec3.atBottomCenterOf(c)).horizontalDistance());
            }
            long hits=enemies.stream().filter(v->v.getHealth()<1000).count();
            h.assertTrue(targets.size()>=4 && hits>=3 && far[0]<23,"flanks "+targets.size()+" hit "+hits+" max "+far[0]);
            System.out.println("IVORY flank targets="+targets.size()+" hit="+hits+" max="+far[0]);
            all.forEach(Entity::discard);enemies.forEach(Entity::discard);
        });
    }

    @GameTest(template="field",batch="ivoryScreen",timeoutTicks=260)
    public static void screen(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        // A 15-wide formation requires an apron on BOTH flanks for two lateral steps.
        for(int x=-18;x<=18;x++)for(int z=-11;z<=18;z++)
            l.setBlockAndUpdate(c.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,22)));
        Waves.deploy(l,c,p,true,12);
        var all=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11));
        var v=target(h,c.offset(0,0,9));
        for(var m:all){m.finishRise();if(!m.gunner())Orders.apply(m,false,Orders.ACT,Orders.STILL,false);}
        Set<Ivory> mobile=new HashSet<>(),fired=new HashSet<>();
        h.succeedWhen(()->{
            for(var m:all)if(m.gun() && m.action()==Soldier.Action.PRIME &&
                Math.abs(m.getX()-c.getX()-.5+m.getPersistentData().getFloat("Side"))>1.1)mobile.add(m);
            for(var b:l.getEntitiesOfClass(BoneShot.class,new AABB(c).inflate(24))){
                if(b.getOwner() instanceof Ivory gun && all.contains(gun))fired.add(gun);
            }
            h.assertTrue(mobile.size()>=4 && fired.size()==15,"screen shifted="+mobile.size()+" shots="+fired.size()+all.stream().filter(m->m.gun()&&!fired.contains(m)).map(m->m.action()+" "+m.position()+" "+m.elapsed()).toList());
            System.out.println("IVORY close screen shifted="+mobile.size()+" fired="+fired.size());
            all.forEach(Entity::discard);v.discard();
        });
    }

    @GameTest(template="field",batch="union14",timeoutTicks=214)
    public static void union(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,25)));
        h.assertTrue(Waves.deploy(l,c,p,true,14)==25,"combined deployment");
        var team=l.getEntitiesOfClass(Soldier.class,new AABB(c).inflate(11));
        var captain=team.stream().filter(m->m.standard()==14).findFirst().orElseThrow();
        h.assertTrue(team.size()==25 && captain.heavy() && captain.getVehicle() instanceof Soldier b && b.brute()
            && team.stream().filter(Entity::isPassenger).count()==5,"combined seats");
        for(var a:BoneGear.ARMOR)h.assertTrue(captain.getItemBySlot(a.get().getEquipmentSlot()).is(a.get()),"captain gear");
        var v=target(h,c.offset(0,0,26));
        for(var m:team){
            h.assertTrue(Formation.lead(m)==captain,"union command");
            m.finishRise();if(!m.isVehicle())m.setTarget(v);
        }
        var shots=new HashSet<Soldier>();
        h.succeedWhen(()->{
            for(var b:l.getEntitiesOfClass(Projectile.class,new AABB(c).inflate(30)))
                if(b.getOwner() instanceof Soldier owner && team.contains(owner))shots.add(owner);
            h.assertTrue(shots.stream().filter(m->m instanceof Ivory).count()==10 && shots.stream().anyMatch(Soldier::heavy)
                    && v.getHealth()<1000,"union fired "+shots.size()+" hp "+v.getHealth());
            System.out.println("UNION seats=5 troops=25 firing="+shots.size()+" hp="+v.getHealth());
            v.discard();team.forEach(Entity::discard);
        });
    }
    @GameTest(template="field",batch="p5Close",timeoutTicks=80)
    public static void pointBlank(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var g=(Ivory)MUSKET.get().create(l);var a=(Ivory)LONGBOWMAN.get().create(l);
        g.moveTo(Vec3.atBottomCenterOf(c));a.moveTo(Vec3.atBottomCenterOf(c.offset(6,0,0)));
        var left=target(h,c.offset(0,0,3));var right=target(h,c.offset(6,0,3));
        l.addFreshEntity(g);l.addFreshEntity(a);g.setTarget(left);a.setTarget(right);
        g.act(Soldier.Action.PRIME);a.act(Soldier.Action.LOB);
        h.succeedWhen(()->{
            h.assertTrue(left.getHealth()==995 && right.getHealth()==997 && a.getMainHandItem().is(BoneGear.DAGGER.get()),
                "butt and dagger "+left.getHealth()+" "+right.getHealth());
            System.out.println("CLOSE 3m gun="+left.getHealth()+" dagger="+right.getHealth());
            g.discard();a.discard();left.discard();right.discard();
        });
    }
    @GameTest(template="field",batch="p5Spent",timeoutTicks=300)
    public static void quiver(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var m=(Ivory)STEED.get().create(l);var a=(Ivory)LONGBOWMAN.get().create(l);
        m.moveTo(Vec3.atBottomCenterOf(c));a.moveTo(m.position());
        l.addFreshEntity(m);l.addFreshEntity(a);a.startRiding(m,true);
        a.getPersistentData().putInt(Ivory.SPENT,19);
        var v=target(h,c.offset(0,0,14));a.setTarget(v);
        Set<UUID> shots=new HashSet<>();boolean[] steps=new boolean[2];
        h.succeedWhen(()->{
            for(var arrow:l.getEntitiesOfClass(AbstractArrow.class,new AABB(c).inflate(36)))
                if(arrow.getOwner()==a)shots.add(arrow.getUUID());
            if(m.action()==Soldier.Action.CHARGE)steps[0]=true;
            if(a.slicing())steps[1]=true;
            h.assertTrue(a.empty() && shots.size()==1 && steps[0] && steps[1] && a.getMainHandItem().is(BoneGear.DAGGER.get()),
                "quiver "+shots.size()+" "+Arrays.toString(steps)+" "+m.action()+" "+a.position());
            var copy=(Ivory)LONGBOWMAN.get().create(l);
            copy.load(a.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            h.assertTrue(copy.empty(),"arrows replenished on load");
            v.discard();a.discard();m.discard();
        });
    }
    @GameTest(template="field",batch="p5Loot")
    public static void salvage(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var m=(Ivory)MUSKET.get().create(l);
        m.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(m);
        m.hurt(m.damageSources().genericKill(),500);
        int found=l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(c).inflate(2))
            .stream().filter(e->e.getItem().is(BoneGear.ROUND.get())).mapToInt(e->e.getItem().getCount()).sum();
        h.assertTrue(found>=2 && found<=5,"actual rounds "+found);
        var random=net.minecraft.util.RandomSource.create(5);
        int sum=0;
        for(int k=0;k<2000;k++){
            int plain=Salvage.rounds(random,0),bonus=Salvage.rounds(random,3);
            h.assertTrue(plain>=2 && plain<=5 && bonus>=2 && bonus<=5,"rounds outside bounds");
            sum+=bonus-plain;
        }
        h.assertTrue(sum>0,"looting");h.succeed();
    }

    @GameTest(template="field",batch="p5Lob",timeoutTicks=138)
    public static void holdKneel(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var archer=(Ivory)LONGBOWMAN.get().create(l);
        archer.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(archer);
        var v=target(h,c.offset(0,0,43));archer.setTarget(v);
        Set<UUID> fired=new HashSet<>();boolean[] rose={false};
        h.succeedWhen(()->{
            for(var a:l.getEntitiesOfClass(AbstractArrow.class,new AABB(c).inflate(24)))
                if(a.getOwner()==archer)fired.add(a.getUUID());
            if(!fired.isEmpty() && archer.stance()!=2)rose[0]=true;
            h.assertTrue(fired.size()>=2 && !rose[0],"kneeling "+fired.size()+" stood="+rose[0]);
            v.discard();archer.discard();
        });
    }
    @GameTest(template="field",batch="p5Guard",timeoutTicks=215)
    public static void patrolLine(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,25)));
        h.assertTrue(Waves.deploy(l,c,p,true,12)==21,"deploy guard");
        var team=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(10),m->m.company()==12);
        var rider=team.stream().filter(Ivory::commander).findFirst().orElseThrow();
        var horse=(Ivory)rider.getVehicle();
        team.forEach(Soldier::finishRise);
        var base=horse.position();var v=target(h,c.offset(0,0,31));rider.setTarget(v);
        double[] far={0};boolean[] charged={false};
        h.succeedWhen(()->{
            far[0]=Math.max(far[0],rider.position().distanceTo(base));
            if(rider.tickCount==87){
                horse.hurt(horse.damageSources().genericKill(),500);
                rider.setTarget(v);
            }
            if(horse.action()==Soldier.Action.CHARGE)charged[0]=true;
            h.assertTrue(!rider.isPassenger() && rider.tickCount>185 && far[0]>3 && far[0]<11 && !charged[0],"patrol "+far[0]+" charge="+charged[0]);
            System.out.println("PATROL dismounted="+!rider.isPassenger()+" maxDistance="+far[0]);
            v.discard();team.forEach(Entity::discard);
        });
    }
    @GameTest(template="field",batch="p5ArcherRush",timeoutTicks=116)
    public static void bowDisperse(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,25)));
        h.assertTrue(Waves.deploy(l,c,p,true,11)==23,"deploy archers");
        var team=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(10),m->m.company()==11);
        var v=target(h,c.offset(0,0,5));var start=new HashMap<Ivory,Vec3>();
        for(var m:team){
            m.finishRise();
            if(m.bow() && !m.isPassenger()){start.put(m,m.position());m.setTarget(v);}
            else Orders.apply(m,false,Orders.ACT,Orders.STILL,false);
        }
        Set<Ivory> firing=new HashSet<>();boolean[] contact={false};
        h.succeedWhen(()->{
            long moved=start.keySet().stream().filter(m->m.position().distanceTo(start.get(m))>2).count();
            for(var m:start.keySet())if(m.slicing() && m.getMainHandItem().is(BoneGear.DAGGER.get()))contact[0]=true;
            for(var a:l.getEntitiesOfClass(AbstractArrow.class,new AABB(c).inflate(20)))
                if(a.getOwner() instanceof Ivory archer && start.containsKey(archer))firing.add(archer);
            h.assertTrue(contact[0] && moved>=8 && firing.size()>=6,"rush "+contact[0]+" moved "+moved+" fired "+firing.size());
            System.out.println("RUSH displaced="+moved+" fired="+firing.size()+" dagger="+contact[0]);
            v.discard();team.forEach(Entity::discard);
        });
    }

    @GameTest(template="field",batch="p5Kit")
    public static void boneArmor(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var soldier=(Ivory)PIKET.get().create(l);
        soldier.getRandom().setSeed(43125);
        for(int corps:new int[]{8,12,14}){
            int issued=0;
            for(int k=0;k<2000;k++){
                Kit.issue(soldier,corps,1);
                for(var part:BoneGear.ARMOR){
                    var slot=part.get().getEquipmentSlot();
                    if(soldier.getItemBySlot(slot).is(part.get()))issued++;
                    soldier.setItemSlot(slot,ItemStack.EMPTY);
                }
            }
            h.assertTrue(Math.abs(issued-(corps==8?400:800))<100,"issued "+issued);
            System.out.println("ARMOR company="+corps+" count="+issued+"/2000");
        }
        for(int n=0;n<40;n++){
            var unit=(Ivory)KNIGHT.get().create(l);
            unit.getRandom().setSeed(111+n);
            unit.moveTo(Vec3.atBottomCenterOf(c));
            unit.getPersistentData().putBoolean(Waves.MARK,true);
            unit.getPersistentData().putInt("santalera:issued_main",1);
            l.addFreshEntity(unit);unit.hurt(unit.damageSources().genericKill(),500);
            for(var piece:BoneGear.ARMOR)
                h.assertTrue(unit.getItemBySlot(piece.get().getEquipmentSlot()).is(piece.get()),"bare death "+piece);
            unit.discard();
        }
        int armor=0,swords=0;
        for(var entity:l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(c).inflate(3))){
            var item=entity.getItem();
            if(!item.isDamageableItem())continue;
            int loss=item.getDamageValue(),max=item.getMaxDamage();
            h.assertTrue(loss*5>=2*max && loss*5<=3*max,"durability "+loss);
            if(item.is(BoneGear.SWORD.get()))swords++;
            if(item.getItem() instanceof ArmorItem)armor++;
            entity.discard();
        }
        h.assertTrue(armor>0 && swords>0 && armor<100 && swords<40,"armor "+armor+" swords "+swords);
        System.out.println("LOOT 40 knights armor="+armor+" swords="+swords);h.succeed();
    }

    @GameTest(template="field",batch="p6Sweep",timeoutTicks=65)
    public static void sweep(GameTestHelper h){
        // Keep this arc isolated from stray shots and surviving units in nearby test arenas.
        var l=h.getLevel();var c=ground(h).above(101);
        for(int x=-5;x<=5;x++)for(int z=-6;z<=6;z++)
            l.setBlockAndUpdate(c.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var k=(Ivory)KNIGHT.get().create(l);k.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(k);
        var ally=(Ivory)PIKET.get().create(l);ally.setNoAi(true);
        ally.moveTo(Vec3.atBottomCenterOf(c.offset(1,0,1)));l.addFreshEntity(ally);
        var main=target(h,c.offset(0,0,2));var flank=target(h,c.offset(-2,0,2));var rear=target(h,c.offset(0,0,-3));
        k.setTarget(main);
        h.succeedWhen(()->{
            h.assertTrue(main.getHealth()==988 && flank.getHealth()==988 && rear.getHealth()==1000 &&
                ally.getHealth()==ally.getMaxHealth(),"sweep "+main.getHealth()+" "+flank.getHealth()+" "+rear.getHealth()+" "+ally.getHealth());
            System.out.println("SWEEP front=12 side=12 rear=0 ally=0");
            for(var m:List.of(k,ally,main,flank,rear))m.discard();
        });
    }
    @GameTest(template="field",batch="p6Shields",timeoutTicks=140)
    public static void shieldWindow(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        for(int i=0;i<4;i++){
            var m=(i%2==0?GUARD.get():HEAVY.get()).create(l);m.setNoAi(true);
            m.moveTo(Vec3.atBottomCenterOf(c.offset(3*i-4,0,0)));m.setYRot(0);m.yBodyRot=m.yHeadRot=0;
            m.finalizeSpawn(l,l.getCurrentDifficultyAt(m.blockPosition()),MobSpawnType.SPAWN_EGG,null);
            h.assertTrue(l.addFreshEntity(m),"spawn "+m);float hp=m.getHealth();
            boolean head=i>=2;
            java.util.function.DoubleConsumer shoot=y->{
                var arrow=new Arrow(l,m.getX(),m.getY()+y,m.getZ()+3,new ItemStack(Items.ARROW),null);
                arrow.setDeltaMovement(0,0,-3);l.addFreshEntity(arrow);
            };
            shoot.accept(head?1.74:1.07);
            h.runAfterDelay(5,()->{
                h.assertTrue(head?m.shieldReady() && m.getHealth()<hp:!m.shieldReady() && m.getHealth()==hp,"first shot "+m+" "+m.getHealth());
                if(!head)shoot.accept(1.07);
            });
            h.runAfterDelay(98,()->h.assertTrue(m.getHealth()<hp && head==m.shieldReady(),"exposed "+m));
            h.runAfterDelay(106,()->{
                h.assertTrue(m.shieldReady(),"recovery");
                System.out.println("SHIELD "+m.getType()+" head="+head+" hp="+m.getHealth()+" ready="+m.shieldReady());
                m.discard();
            });
        }
        h.runAfterDelay(110,h::succeed);
    }

    @GameTest(template="field",batch="p6Essence")
    public static void essence(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        for(var type:HOST){
            for(int k=0;k<60;k++){
                var m=(Ivory)type.get().create(l);
                m.moveTo(Vec3.atBottomCenterOf(c));m.getRandom().setSeed(k*9931L+1049);
                if(k%2==0)m.getPersistentData().putBoolean(Waves.MARK,true);
                l.addFreshEntity(m);m.hurt(m.damageSources().genericKill(),500);m.discard();
            }
            int count=0;
            for(var e:l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(c).inflate(3))){
                if(e.getItem().is(BoneGear.ESSENCE.get()))count+=e.getItem().getCount();
                e.discard();
            }
            System.out.println("ESSENCE "+type.get()+" "+count+"/60");
            h.assertTrue(count>=14 && count<=46,"essence "+type.get()+" "+count);
        }
        h.succeed();
    }

    @GameTest(template="field",batch="p6Rush",timeoutTicks=85)
    public static void rushWeapon(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var far=target(h,c.offset(0,0,30));
        var gun=(Ivory)MUSKET.get().create(l);var bow=(Ivory)LONGBOWMAN.get().create(l);
        gun.moveTo(Vec3.atBottomCenterOf(c));bow.moveTo(Vec3.atBottomCenterOf(c.offset(7,0,0)));
        for(var m:List.of(gun,bow)){l.addFreshEntity(m);m.setTarget(far);}
        var a=target(h,c.offset(0,0,12));var b=target(h,c.offset(7,0,12));
        h.runAfterDelay(12,()->{
            h.assertTrue(gun.action()==Soldier.Action.PRIME && bow.action()==Soldier.Action.VOLLEY,"aiming");
            a.moveTo(gun.position().add(0,0,3.09));b.moveTo(bow.position().add(0,0,3.09));
            a.setDeltaMovement(0,0,-.24);b.setDeltaMovement(0,0,-.24);
        });
        h.succeedWhen(()->{
            h.assertTrue(a.getHealth()==995 && b.getHealth()==997 && far.getHealth()==1000,
                "swap targets "+a.getHealth()+" "+b.getHealth());
            System.out.println("RUSH switched from distant target to two closing enemies");
            for(var m:List.of(gun,bow,far,a,b))m.discard();
        });
    }

    @GameTest(template="field",batch="folioItems")
    public static void catalog(GameTestHelper h){
        var expected=new HashSet<Item>();
        for(var item:ITEMS.getEntries())expected.add(item.get());
        expected.removeAll(List.of(MOTION.get(),HATE.get(),CALL.get()));
        expected.removeIf(item->item instanceof net.minecraft.world.item.SpawnEggItem);
        for(var block:Ashlar.ALL)expected.remove(block.get());
        var ledger=new Ledger();
        UUID reader=UUID.randomUUID(),other=UUID.randomUUID();
        ledger.bookmark(reader,"001",true);
        int[] counts=new int[3];
        for(var entry:ItemIndex.PAGES.values()){
            h.assertTrue(expected.remove(entry.item()),"duplicate entry "+entry.path());
            counts[entry.section()-4]++;
            if(entry.section()==ItemIndex.GEAR)
                h.assertTrue(entry.stack().getMaxDamage()>=1200,"gear durability "+entry.path());
            ledger.bookmark(reader,entry.bookmark(),true);
        }
        h.assertTrue(expected.isEmpty() && Arrays.equals(counts,new int[]{18,6,15}),"unlisted "+expected);
        ledger.bookmark(reader,"item.unknown",true);
        var loaded=new Ledger(ledger.save(new net.minecraft.nbt.CompoundTag(),h.getLevel().registryAccess()));
        for(var entry:ItemIndex.PAGES.values()){
            String key="star"+entry.bookmark();
            h.assertTrue(loaded.profile(reader).getBoolean(key) && !loaded.profile(other).getBoolean(key),"personal "+key);
            loaded.bookmark(reader,entry.bookmark(),false);
        }
        h.assertTrue(loaded.profile(reader).getAllKeys().equals(Set.of("star001")) && loaded.pages(reader)==0,"combat record changed");
        System.out.println("CATALOG coverage="+Arrays.toString(counts)+" bookmark round trip OK");
        h.succeed();
    }

    // Fixed range: each rank fires five real rounds at the same stationary, adult-sized target.
    @GameTest(template="field",batch="gunGrouping",timeoutTicks=1700)
    public static void grouping(GameTestHelper h){
        var l=h.getLevel();var origin=ground(h);
        int[] ranges={6,10,14,18,22,28,36,44};
        int[] hits=new int[ranges.length],waves=new int[ranges.length];
        int[] current={0};
        var dummy=new net.minecraft.world.entity.npc.Villager(EntityType.VILLAGER,l){
            @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource src,float damage){
                if(src.getDirectEntity() instanceof BoneShot){hits[current[0]]++;return true;}
                return false;
            }
        };
        dummy.setNoAi(true);dummy.moveTo(Vec3.atBottomCenterOf(origin.offset(0,0,6)));l.addFreshEntity(dummy);
        var line=new ArrayList<Ivory>();
        for(int i=-2;i<=2;i++){
            var gun=(Ivory)MUSKET.get().create(l);
            gun.moveTo(Vec3.atBottomCenterOf(origin).add(1.8*i,0,0));gun.setNoAi(true);
            Formation.join(gun,gun.getUUID(),new Formation.Slot(MUSKET,1.8f*i,6.6f),0,12);
            gun.finishRise();gun.getRandom().setSeed(628103+i);l.addFreshEntity(gun);line.add(gun);
        }
        for(int i=0;i<ranges.length;i++){
            int idx=i;
            for(int k=0;k<30;k++){
                int tick=4+i*185+k*5;
                h.runAfterDelay(tick,()->{
                    current[0]=idx;
                    dummy.moveTo(Vec3.atBottomCenterOf(origin.offset(0,0,ranges[idx])));
                    for(var gun:line){
                        var path=Volley.solve(gun,Volley.observe(gun,dummy).point(),false);
                        h.assertTrue(path!=null && Volley.launch(gun,path),"shot failed");waves[idx]++;
                    }
                });
            }
            h.runAfterDelay(177+i*185,()->{
                System.out.println("GROUPING range="+ranges[idx]+" rounds="+waves[idx]+" hits="+hits[idx]);
                h.assertTrue(waves[idx]==150,"incomplete volley");
                if(idx+1==ranges.length){
                    line.forEach(Entity::discard);dummy.discard();
                    h.assertTrue(hits[0]>hits[7],"no distance effect");h.succeed();
                }
            });
        }
    }

    @GameTest(template="field",batch="v9Patrol")
    public static void patrolDrops(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        for(int v:new int[]{1,11,14}){
            boolean bone=v>7;
            h.assertTrue(Patrol.spawn(l,c,bone,v),"patrol spawn "+v);
            var box=new AABB(c).inflate(10);
            var team=l.getEntitiesOfClass(Soldier.class,box,m->m.getPersistentData().hasUUID(Patrol.PACK));
            h.assertTrue(team.size()==(bone?5:6) && team.stream().noneMatch(Formation::member),"not a regular company");
            var captain=team.stream().filter(m->m.standard()==v).findFirst().orElseThrow();
            captain.hurt(captain.damageSources().genericKill(),999);
            var drops=l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box);
            h.assertTrue(drops.stream().filter(d->ItemStack.isSameItemSameComponents(d.getItem(),Patrol.bottle(bone,v))).count()==1
                && drops.stream().noneMatch(d->FLAGS.stream().anyMatch(item->d.getItem().is(item.get()))),"patrol loot "+v);
            drops.forEach(Entity::discard);team.forEach(Entity::discard);
        }
        var random=net.minecraft.util.RandomSource.create(9031);
        int[] ranks=new int[3];var seen=new HashSet<Integer>();
        for(int i=0;i<100000;i++){int code=Waves.roll(random);seen.add(code);ranks[Patrol.rank(code)-1]++;}
        System.out.println("WAVES grades="+Arrays.toString(ranks));
        h.assertTrue(seen.size()==14 && Math.abs(ranks[1]-30000)<700 && Math.abs(ranks[2]-5000)<400,"probabilities");
        h.succeed();
    }
    @GameTest(template="field",batch="v9Enchant")
    public static void enchantments(GameTestHelper h){
        var table=h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        int count=0;
        var vanilla=List.of(Items.IRON_SWORD,Items.IRON_AXE,Items.IRON_SWORD,Items.IRON_SWORD,Items.IRON_SWORD,
            Items.CROSSBOW,Items.BOW,Items.CROSSBOW,Items.SHIELD,Items.SHIELD,Items.IRON_HELMET,Items.IRON_CHESTPLATE,Items.IRON_LEGGINGS,Items.IRON_BOOTS);
        for(int i=0;i<18;i++){
            var custom=ItemIndex.PAGES.get(101+i).stack();
            var ref=vanilla.get(i>=14?i-4:i).getDefaultInstance();
            for(var e:table.holders().toList()){
                boolean gun=e.is(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING) || e.is(net.minecraft.world.item.enchantment.Enchantments.MENDING);
                h.assertTrue(custom.supportsEnchantment(e)==(i==7?gun:ref.supportsEnchantment(e))
                    && custom.isPrimaryItemFor(e)==(i==7?gun:ref.isPrimaryItemFor(e)),"enchant mismatch "+custom+" "+e.key().location());
                count++;
            }
        }
        System.out.println("ENCHANT matches="+count);
        h.succeed();
    }
    @GameTest(template="field",batch="v9Dismount",timeoutTicks=100)
    public static void dismounted(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var riders=new ArrayList<Soldier>();
        for(int i=0;i<3;i++){
            var at=c.offset(5*i-5,0,1);
            var mount=(i==0?BRUTE:STEED).get().create(l);
            var rider=(i==0?HEAVY:i==1?KNIGHT:LONGBOWMAN).get().create(l);
            rider.getPersistentData().putBoolean(Waves.MARK,true);
            for(var m:List.of(mount,rider)){m.moveTo(Vec3.atBottomCenterOf(at));l.addFreshEntity(m);m.finishRise();}
            h.assertTrue(rider.startRiding(mount,true),"ride");mount.positionRider(rider);
            rider.act(i==1?Soldier.Action.CHOP:Soldier.Action.DRAW);
            mount.hurt(mount.damageSources().genericKill(),999);
            h.assertTrue(!rider.isPassenger() && rider.stunnedFor()==60 && rider.action()==Soldier.Action.IDLE,"stagger "+i+" "+rider.action());
            riders.add(rider);
        }
        h.runAfterDelay(56,()->h.assertTrue(riders.stream().allMatch(s->s.stunned() && s.onGround() && s.action()==Soldier.Action.IDLE),"landing"));
        h.runAfterDelay(62,()->{
            h.assertTrue(riders.stream().noneMatch(Soldier::stunned),"permanent stun");
            riders.forEach(Entity::discard);h.succeed();
        });
    }
    @GameTest(template="field",batch="v9Hill",timeoutTicks=200)
    public static void ridge(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        for(int z=5;z<25;z++)for(int x=-10;x<=10;x++)l.setBlockAndUpdate(c.offset(x,0,z),Blocks.STONE.defaultBlockState());
        var at=c.offset(0,0,3);
        l.setBlockAndUpdate(at.above(3),Blocks.OAK_LOG.defaultBlockState());
        h.assertTrue(Waves.plan(l,c,0,true,14)!=null,"hill plan");
        var knight=(Ivory)KNIGHT.get().create(l);var horse=(Ivory)STEED.get().create(l);
        var infantry=PIKET.get().create(l);var husk=HUSK.get().create(l);
        var all=List.of(knight,horse,infantry,husk);
        var foe=target(h,c.offset(0,1,17));
        for(var m:all){
            m.moveTo(Vec3.atBottomCenterOf(c.offset(m==infantry?-4:m==husk?4:0,0,0)));
            l.addFreshEntity(m);m.finishRise();m.setTarget(foe);
        }
        knight.startRiding(horse,true);
        var crossed=new HashSet<Soldier>();
        h.succeedWhen(()->{
            if(horse.tickCount%20==0)System.out.println("RIDGE "+horse.tickCount+" "+horse.action()+" "+horse.position()+" "+knight.getTarget()+" "+knight.hasLineOfSight(foe)+" "+horse.horizontalCollision);
            for(var m:all)if(m.getZ()>c.getZ()+6 && m.getY()>=c.getY()+.9)crossed.add(m);
            h.assertTrue(crossed.size()==4,"ridge "+crossed.size()+" "+horse.position()+" "+infantry.position()+" "+husk.position());
            all.forEach(Entity::discard);foe.discard();
        });
    }
    @GameTest(template="field",batch="v9Flag",timeoutTicks=160)
    public static void dispersedArcher(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var bow=(Ivory)LONGBOWMAN.get().create(l);var enemy=HUSK.get().create(l);
        bow.moveTo(Vec3.atBottomCenterOf(c));enemy.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,9)));
        enemy.setNoAi(true);
        for(var m:List.of(bow,enemy)){
            int v=m==bow?11:1;
            Formation.join(m,m.getUUID(),Formation.layout(v).getFirst(),0,v);
            l.addFreshEntity(m);m.finishRise();
        }
        Orders.duel(bow,enemy);
        Formation.abandon(bow);
        h.succeedWhen(()->{
            h.assertTrue(!Formation.member(bow) && enemy.getHealth()<enemy.getMaxHealth(),"disarmed "+bow.getTarget()+" "+bow.action());
            bow.discard();enemy.discard();
        });
    }

    @GameTest(template="field",batch="v9Bottle",timeoutTicks=660)
    public static void drink(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockServerPlayerInLevel();
        p.moveTo(Vec3.atBottomCenterOf(c));
        var drink=Patrol.bottle(true,12);
        drink.finishUsingItem(l,p);
        var effect=p.getEffect(Patrol.IVORY);
        h.assertTrue(effect!=null && effect.getDuration()==600 && effect.getAmplifier()==1,"call effect");
        var area=new AABB(c).inflate(100);
        // GameTest's embedded connection never drives the normal network player tick.
        for(int i=1;i<=600;i++){
            int step=i;
            h.runAfterDelay(step,()->{if(effect.getDuration()>600-step)p.doTick();});
        }
        h.runAfterDelay(580,()->h.assertTrue(l.getEntitiesOfClass(Ivory.class,area,m->m.company()==12).isEmpty(),"early muster"));
        h.runAfterDelay(605,()->{
            var group=l.getEntitiesOfClass(Ivory.class,area,m->m.company()==12);
            System.out.println("BOTTLE ranks="+group.size()+" duration="+effect.getDuration());
            l.getServer().getPlayerList().remove(p);
            h.assertTrue(group.size()==21 && effect.getDuration()==0,"bottle summon "+group.size());
            group.forEach(Entity::discard);h.succeed();
        });
    }
    @GameTest(template="field",batch="v9Heavy",timeoutTicks=1480)
    public static void fifteen(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var unit=HEAVY.get().spawn(l,new ItemStack(HEAVY_EGG.get()),null,c,MobSpawnType.SPAWN_EGG,false,false);
        var foe=target(h,c.offset(0,0,14));unit.setTarget(foe);
        var times=new HashSet<Integer>();
        h.succeedWhen(()->{
            if(unit.action()==Soldier.Action.LOAD)times.add(unit.loadTicks());
            h.assertTrue(unit.getPersistentData().getInt(Soldier.FIRED)==15 && times.size()>1 &&
                unit.getMainHandItem().is(SABER.get()) && unit.distanceTo(foe)<5,"heavy "+unit.getPersistentData().getInt(Soldier.FIRED)+" "+unit.action()+" "+times);
            System.out.println("QUIVER 15 -> melee, load="+times);
            unit.discard();foe.discard();
        });
    }

    @GameTest(template="field",batch="v9Counter",timeoutTicks=290)
    public static void screenDefense(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var chief=(Ivory)KNIGHT.get().create(l);
        var mount=(Ivory)STEED.get().create(l);
        var gun=(Ivory)MUSKET.get().create(l);
        var units=List.of(chief,mount,gun);
        for(int i=0;i<units.size();i++){
            var unit=units.get(i);
            Formation.join(unit,chief.getUUID(),Formation.layout(12).get(i),0,12);
            unit.moveTo(Vec3.atBottomCenterOf(i==2?c.offset(3,0,4):c));l.addFreshEntity(unit);unit.finishRise();
        }
        gun.setNoAi(true);
        chief.startRiding(mount,true);
        var intruder=target(h,c.offset(0,0,5));var far=target(h,c.offset(0,0,22));
        chief.setTarget(far);
        boolean[] first={false};
        h.succeedWhen(()->{
            if(!first[0] && intruder.getHealth()<=988){
                first[0]=true;gun.hurt(gun.damageSources().genericKill(),1000);
                intruder.discard();chief.setTarget(far);
            }
            h.assertTrue(first[0] && far.getHealth()<=988,"commander "+first[0]+" "+chief.getTarget()+" "+mount.action()+" "+far.getHealth());
            System.out.println("SCREEN guard slash and last survivor slash "+far.getHealth());
            units.forEach(Entity::discard);far.discard();
        });
    }
    @GameTest(template="field",batch="v9Advance",timeoutTicks=310)
    public static void advanceFire(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var gun=(Ivory)MUSKET.get().create(l);gun.moveTo(Vec3.atBottomCenterOf(c));
        l.addFreshEntity(gun);var foe=target(h,c.offset(0,0,39));
        gun.setTarget(foe);
        h.succeedWhen(()->{
            var fired=l.getEntitiesOfClass(BoneShot.class,gun.getBoundingBox().inflate(10),b->b.getOwner()==gun);
            h.assertTrue(!fired.isEmpty(),"no volley at "+gun.distanceTo(foe));
            float d=gun.distanceTo(foe);
            System.out.println("ADVANCE initial=39 first shot="+d);
            if(d>18.1 || d<9)throw new IllegalStateException("range "+d);
            fired.forEach(Entity::discard);gun.discard();foe.discard();
        });
    }

    @GameTest(template="field",batch="v10Flag",timeoutTicks=160)
    public static void oneRunner(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);var group=new ArrayList<Soldier>();
        for(int i=0;i<4;i++){
            var m=(i==0?HEAVY:i==1?GUARD:i==2?PIKET:LONGBOWMAN).get().create(l);
            group.add(m);m.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,i==0?0:6+3*i)));
            l.addFreshEntity(m);Formation.join(m,group.getFirst().getUUID(),Formation.layout(14).getFirst(),0,14);
            m.finishRise();
        }
        group.getFirst().hurt(group.getFirst().damageSources().genericKill(),999);
        h.runAfterDelay(5,()->{
            var runners=group.stream().filter(Soldier::isAlive).filter(Formation::searching).toList();
            h.assertTrue(runners.size()==1 && runners.getFirst()==group.get(1),"first assignment "+runners);
            var r=runners.getFirst();r.hurt(r.damageSources().genericKill(),999);
        });
        h.runAfterDelay(10,()->{
            var runners=group.stream().filter(Soldier::isAlive).filter(Formation::searching).toList();
            h.assertTrue(runners.size()==1 && runners.getFirst()==group.get(2),"replacement "+runners);
        });
        h.succeedWhen(()->{
            h.assertTrue(group.get(2).standard()==14 && Formation.lead(group.get(3))==group.get(2),"replacement failed to return");
            System.out.println("V10 FLAG single runner killed, replacement inherited");
            group.forEach(Entity::discard);
        });
    }
    @GameTest(template="field",batch="v10Pursue",timeoutTicks=244)
    public static void pursuit(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,38)));
        h.assertTrue(Waves.deploy(l,c,p,true,13)==18,"wedge");
        var team=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11),m->m.company()==13);
        var v=target(h,c.offset(0,0,29));var w=target(h,c.offset(5,0,29));
        var riders=team.stream().filter(Ivory::knight).toList();
        for(var m:team){m.finishRise();if(m.bow())m.setNoAi(true);}
        var starts=new HashMap<Ivory,Integer>();var targets=new HashSet<LivingEntity>();
        int[] hits={0};double[] error={0};
        h.succeedWhen(()->{
            int age=riders.getFirst().tickCount;
            if(age<100)for(var foe:List.of(v,w))foe.setPos(foe.position().add(0,0,.135));
            for(var rider:riders){
                var horse=(Ivory)rider.getVehicle();
                error[0]=Math.max(error[0],Math.abs(net.minecraft.util.Mth.wrapDegrees(horse.yBodyRot-rider.yBodyRot)));
                if(horse.action()==Soldier.Action.CHARGE){
                    starts.putIfAbsent(rider,age);targets.add(rider.getTarget());
                }
                if(rider.slicing())hits[0]++;
            }
            h.assertTrue(starts.size()>=3 && Collections.max(starts.values())-Collections.min(starts.values())>=20 &&
                targets.size()>=2 && hits[0]>0 && v.getHealth()+w.getHealth()<2000 && error[0]<.1,
                "pursuit "+starts.values()+" targets="+targets.size()+" swing="+hits[0]+" yaw="+error[0]+" hp="+v.getHealth()+"/"+w.getHealth());
            System.out.println("V10 PURSUIT firstCharge="+starts.values()+" targets="+targets.size()+" yaw="+error[0]+" hp="+v.getHealth()+"/"+w.getHealth());
            team.forEach(Entity::discard);v.discard();w.discard();
        });
    }
    @GameTest(template="field",batch="v10Wing",timeoutTicks=260)
    public static void flankGuard(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.CREATIVE);p.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,37)));
        h.assertTrue(Waves.deploy(l,c,p,true,12)==21,"wings");
        var all=l.getEntitiesOfClass(Ivory.class,new AABB(c).inflate(11),m->m.company()==12);
        var wings=all.stream().filter(m->m.knight() && !m.commander()).toList();
        h.assertTrue(wings.size()==2 && wings.stream().allMatch(Entity::isPassenger),"two riders");
        for(var m:all){m.finishRise();if(m.gun())m.setNoAi(true);}
        var foe=target(h,c.offset(0,0,36));
        var far=new HashSet<Ivory>();int[] recalled={-1};
        h.succeedWhen(()->{
            int tick=wings.getFirst().tickCount;
            if(recalled[0]<0){
                for(var rider:wings)if(rider.getZ()>c.getZ()+19)far.add(rider);
                if(far.size()==2){foe.setPos(Vec3.atBottomCenterOf(c.offset(0,0,18)));recalled[0]=tick;}
            }
            h.assertTrue(recalled[0]>0 && tick-recalled[0]>12 && wings.stream().allMatch(m->m.getZ()<c.getZ()+10),
                "wings "+far.size()+" recall="+recalled[0]+" z="+wings.stream().map(m->m.getZ()-c.getZ()).toList());
            System.out.println("V10 WINGS both deployed; recall="+recalled[0]+" home="+tick);
            all.forEach(Entity::discard);foe.discard();
        });
    }

    @GameTest(template="field",batch="v10March",timeoutTicks=174)
    public static void keepStep(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var captain=(Ivory)KNIGHT.get().create(l);var soldier=(Ivory)PIKET.get().create(l);
        Formation.join(captain,captain.getUUID(),Formation.layout(8).getFirst(),0,8);
        Formation.join(soldier,captain.getUUID(),new Formation.Slot(PIKET,2,0),0,8);
        for(var m:List.of(captain,soldier)){
            m.moveTo(Vec3.atBottomCenterOf(m==captain?c:c.offset(-2,0,0)));
            m.finishRise();l.addFreshEntity(m);
        }
        captain.patrolUntil=200;
        h.runAfterDelay(6,()->{
            captain.getPersistentData().putFloat("Heading",0);captain.marching=false;
            captain.patrolUntil=220;
            h.assertTrue(captain.getNavigation().moveTo(c.getX()+.5,c.getY(),c.getZ()+32.5,.73),"march route");
        });
        int[] steps={0,0};double[] z={soldier.getZ(),captain.getZ()};
        h.succeedWhen(()->{
            if(captain.getZ()-z[1]>.035 && captain.tickCount>12){
                steps[0]++;
                if(soldier.getZ()-z[0]<.025)steps[1]++;
            }
            z[0]=soldier.getZ();z[1]=captain.getZ();
            h.assertTrue(steps[0]>=100 && steps[1]<6 && Math.abs(z[0]-z[1])<2,
                "march ticks="+Arrays.toString(steps)+" gap="+(z[1]-z[0]));
            System.out.println("V10 MARCH moving="+steps[0]+" pauses="+steps[1]+" gap="+(z[1]-z[0]));
            captain.discard();soldier.discard();
        });
    }

    @GameTest(template="field",batch="v11Watch")
    public static void observerRange(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var player=h.makeMockServerPlayerInLevel();
        var regular=PIKET.get().create(l);var loose=PIKET.get().create(l);
        try{
            player.moveTo(Vec3.atBottomCenterOf(c.offset(190,0,0)));
            Formation.join(regular,regular.getUUID(),new Formation.Slot(PIKET,0,0),0,8);
            for(var m:List.of(regular,loose)){
                m.moveTo(Vec3.atBottomCenterOf(c));m.finishRise();l.addFreshEntity(m);m.checkDespawn();
            }
            h.assertTrue(regular.isAlive() && !loose.isAlive(),"190 blocks: company vs lone "+regular.isAlive()+" "+loose.isAlive());
            h.assertTrue(!regular.removeWhenFarAway(384*384) && regular.removeWhenFarAway(385*385),"company radius");
            h.assertTrue(regular.shouldRenderAtSqrDistance(190*190),"client cull");
            Formation.abandon(regular);regular.checkDespawn();
            h.assertTrue(!regular.isAlive(),"disbanded remained protected");
            System.out.println("V11 DESPAWN 190 company=alive lone=removed disband=removed 384=protected 385=normal");
        }finally{
            regular.discard();loose.discard();l.getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    @GameTest(template="field",batch="v11Table")
    public static void naturalWeights(GameTestHelper h){
        var l=h.getLevel();
        var pool=l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
            .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap();
        int[] weights={16,10,6,4,1};
        for(int i=0;i<5;i++){
            var type=HOST.get(i).get();
            var options=pool.stream().filter(m->m.type==type).toList();
            h.assertTrue(options.size()==1 && options.getFirst().getWeight().asInt()==weights[i]
                && options.getFirst().maxCount==(i==0?2:1),"natural spawn "+type+" "+options);
        }
        System.out.println("V11 PLAINS actual monster table "+pool.stream().filter(m->HOST.stream().anyMatch(t->t.get()==m.type)).toList());
        h.succeed();
    }

    @GameTest(template="field",batch="v11Sun",timeoutTicks=150)
    public static void patrolHelms(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        l.setDayTime(6000);l.updateSkyBrightness();l.setWeatherParameters(1000,0,false,false);
        h.assertTrue(Patrol.spawn(l,c,false,1) && Patrol.spawn(l,c.offset(0,0,16),true,11),"daylight patrols");
        var troops=l.getEntitiesOfClass(Soldier.class,new AABB(c).inflate(24),Patrol::shaded);
        h.assertTrue(troops.size()==11 && troops.stream().allMatch(s->Patrol.issued(s.getItemBySlot(EquipmentSlot.HEAD))
            && !s.inCompany() && s.removeWhenFarAway(190*190)),"both captains and nine soldiers "+troops.size());
        var giant=BRUTE.get().create(l);var control=PIKET.get().create(l);
        giant.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,28)));control.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,32)));
        l.addFreshEntity(giant);l.addFreshEntity(control);
        h.runAfterDelay(85,()->{
            h.assertTrue(control.isOnFire() || !control.isAlive(),"uncovered control");
            h.assertTrue(!giant.isOnFire() && giant.getHealth()==giant.getMaxHealth() && troops.stream().allMatch(s->s.isAlive()
                && !s.isOnFire() && s.getItemBySlot(EquipmentSlot.HEAD).getDamageValue()==0),"patrol or brute burned");
            System.out.println("V11 SUN both patrols 11/11 protected, brute safe, bare control burned");
            troops.forEach(Entity::discard);giant.discard();control.discard();
            l.setDayTime(17600);l.updateSkyBrightness();h.succeed();
        });
    }

    @GameTest(template="field",batch="v11Dagger",timeoutTicks=125)
    public static void spentRider(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var rider=(Ivory)LONGBOWMAN.get().create(l);var horse=(Ivory)STEED.get().create(l);
        for(var m:List.of(horse,rider)){m.moveTo(Vec3.atBottomCenterOf(c));l.addFreshEntity(m);}
        h.assertTrue(rider.startRiding(horse,true),"riding");
        rider.getPersistentData().putInt(Ivory.SPENT,20);
        var foe=target(h,c.offset(8,0,6));rider.setTarget(foe);
        int[] sync={0,-1};
        h.succeedWhen(()->{
            if(sync[1]!=rider.tickCount && rider.tickCount>5 && rider.getMainHandItem().is(BoneGear.DAGGER.get()) && rider.isPassenger()
                && Math.abs(rider.yBodyRot-horse.yBodyRot)<.1 && Math.abs(rider.yHeadRot-horse.yBodyRot)<.1)sync[0]++;
            sync[1]=rider.tickCount;
            h.assertTrue(rider.tickCount>=35 && sync[0]>=rider.tickCount-7,"mounted dagger "+sync[0]+"/"+rider.tickCount+" at "+horse.position());
            System.out.println("V11 DAGGER synchronized ticks="+sync[0]);
            rider.discard();horse.discard();foe.discard();
        });
    }

    @GameTest(template="field",batch="v11Pit",timeoutTicks=390)
    public static void pitMarch(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        for(int x=-6;x<=-2;x++)for(int z=5;z<=10;z++)l.setBlockAndUpdate(c.offset(x,-1,z),Blocks.AIR.defaultBlockState());
        var lead=(Ivory)KNIGHT.get().create(l);var flank=(Ivory)LONGBOWMAN.get().create(l);
        Formation.join(lead,lead.getUUID(),Formation.layout(8).getFirst(),0,8);
        Formation.join(flank,lead.getUUID(),new Formation.Slot(LONGBOWMAN,4,0),0,8);
        for(var m:List.of(lead,flank)){
            m.moveTo(Vec3.atBottomCenterOf(m==lead?c:c.offset(-4,0,0)));m.finishRise();l.addFreshEntity(m);
        }
        h.runAfterDelay(5,()->{
            lead.marching=false;lead.getPersistentData().putFloat("Heading",0);lead.patrolUntil=440;
            h.assertTrue(lead.getNavigation().moveTo(c.getX()+.5,c.getY(),c.getZ()+30.5,.73),"pit route");
        });
        double[] min={c.getY()},veer={0};
        h.succeedWhen(()->{
            min[0]=Math.min(min[0],flank.getY());
            veer[0]=Math.max(veer[0],Math.abs(flank.getX()-c.getX()+3.5));
            h.assertTrue(min[0]>=c.getY()-.5 && flank.getZ()>c.getZ()+17 && veer[0]>2.5 && Math.abs(flank.getX()-c.getX()+3.5)<1 && Math.abs(flank.getZ()-lead.getZ())<2,"flank "+flank.position()+" leader "+lead.position()+" min "+min[0]+" veer "+veer[0]);
            System.out.println("V11 PIT detour="+veer[0]+" drop="+(c.getY()-min[0])+" advance="+(flank.getZ()-c.getZ()));
            lead.discard();flank.discard();
        });
    }

    @GameTest(template="field",batch="v11Lanes",timeoutTicks=150)
    public static void parallelFire(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var captain=KNIGHT.get().create(l);
        captain.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,-3)));
        Formation.join(captain,captain.getUUID(),Formation.layout(8).getFirst(),0,8);
        captain.finishRise();captain.setNoAi(true);l.addFreshEntity(captain);
        var v=target(h,c.offset(0,0,45));
        var guns=new ArrayList<Soldier>();
        for(int i=-2;i<=2;i++){
            var gun=MUSKET.get().create(l);
            gun.moveTo(Vec3.atBottomCenterOf(c.offset(i*2,0,0)));
            Formation.join(gun,captain.getUUID(),new Formation.Slot(MUSKET,-2*i,0),0,8);
            gun.finishRise();l.addFreshEntity(gun);gun.setTarget(v);guns.add(gun);
        }
        double[] minGap={2};
        h.succeedWhen(()->{
            for(int i=1;i<5;i++)minGap[0]=Math.min(minGap[0],guns.get(i).getX()-guns.get(i-1).getX());
            double advance=guns.stream().mapToDouble(Entity::getZ).min().orElseThrow()-c.getZ();
            h.assertTrue(minGap[0]>1 && advance>15,"advance="+advance+" lane gap="+minGap[0]);
            System.out.println("V11 LANES five gunners min gap="+minGap[0]+" advance="+advance);
            guns.forEach(Entity::discard);captain.discard();v.discard();
        });
    }

    // Raised test platform. There is no walkable way around its outer edge.
    private static BlockPos battlefield(GameTestHelper h,int shape){
        var l=h.getLevel();var c=ground(h).offset(160,10+shape*9,0);
        var area=new net.minecraft.world.level.ChunkPos(c);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=2;dz++)l.setChunkForced(area.x+dx,area.z+dz,true);
        shape=shape%4;
        for(int x=-10;x<=10;x++)for(int z=-6;z<=24;z++){
            if(shape==2 && z>=5 && z<=10 && x!=-5)continue;
            int high=z>=12?(shape==2?0:shape==1?5:4):0;
            if(shape==1 && z>=9 && z<12 && x>=4 && x<=8)high=9-x;
            if(shape==0 && x>=6 && x<=9 && z>=9 && z<12)high=z-8;
            if(shape==3 && x>=-9 && x<=-6 && z>=9 && z<12)high=z-8;
            for(int y=-1;y<high;y++)l.setBlock(c.offset(x,y,z),Blocks.STONE.defaultBlockState(),2);
        }
        return c;
    }
    static void climb(GameTestHelper h,int shape,java.util.function.Supplier<EntityType<Soldier>> type){
        var l=h.getLevel();var c=battlefield(h,shape);
        var m=type.get().create(l);
        m.moveTo(Vec3.atBottomCenterOf(c));
        var chief=HEAVY.get().create(l);chief.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,-2)));
        Formation.join(chief,chief.getUUID(),new Formation.Slot(HEAVY,0,0),0,14);
        chief.finishRise();l.addFreshEntity(chief);chief.setNoAi(true);
        Formation.join(m,chief.getUUID(),new Formation.Slot(type,0,2),0,14);
        m.finishRise();l.addFreshEntity(m);
        var foe=target(h,c.offset(0,shape==1?5:shape==2?0:4,14));
        m.setTarget(foe);
        h.assertTrue(m.getTarget()==foe,"no initial sight "+shape);
        int[] hidden={0};double[] min={0},side={0};
        h.succeedWhen(()->{
            if(!m.hasLineOfSight(foe))hidden[0]++;
            min[0]=Math.min(min[0],m.getY()-c.getY());
            side[0]=Math.max(side[0],Math.abs(m.getX()-c.getX()-.5));
            if(m.tickCount>=(shape==2?435:535)){chief.discard();m.discard();foe.discard();}
            h.assertTrue(foe.getHealth()<1000 && min[0]>-.1 && m.getY()>=foe.getY()-.1 && side[0]>4,
                "shape="+shape+" pos="+m.position()+" side="+side[0]+" min="+min[0]+" hp="+foe.getHealth());
            System.out.println("V12 CLIMB shape="+shape+" ticks="+m.tickCount+" detour="+side[0]+" occluded="+hidden[0]+" hp="+foe.getHealth());
            m.discard();chief.discard();foe.discard();
        });
    }
    @GameTest(template="field",batch="v12Step",timeoutTicks=540)
    public static void sideRamp(GameTestHelper h){climb(h,0,GUARD);}
    @GameTest(template="field",batch="v12Switch",timeoutTicks=540)
    public static void switchback(GameTestHelper h){climb(h,1,KNIGHT);}
    @GameTest(template="field",batch="v12Bridge",timeoutTicks=440)
    public static void narrowBridge(GameTestHelper h){climb(h,2,PIKET);}

    @GameTest(template="field",batch="v12Clash",timeoutTicks=620)
    public static void uphillDuel(GameTestHelper h){
        var l=h.getLevel();var c=battlefield(h,3);
        var all=new ArrayList<Soldier>();
        var chief=HEAVY.get().create(l);
        chief.moveTo(Vec3.atBottomCenterOf(c.offset(0,0,-2)));
        Formation.join(chief,chief.getUUID(),new Formation.Slot(HEAVY,0,0),0,1);
        chief.finishRise();l.addFreshEntity(chief);all.add(chief);
        Orders.apply(chief,false,Orders.ACT,Orders.STILL,false);
        var defenders=new ArrayList<Soldier>();
        for(int i=0;i<3;i++){
            var m=PIKET.get().create(l);
            m.moveTo(Vec3.atBottomCenterOf(c.offset(-2+2*i,4,14)));
            defenders.add(m);
            Formation.join(m,defenders.getFirst().getUUID(),new Formation.Slot(PIKET,2*i,0),180,8);
            m.finishRise();l.addFreshEntity(m);all.add(m);
        }
        Orders.apply(defenders.getFirst(),true,Orders.ACT,Orders.DEFEND,true);
        var attackers=new ArrayList<Soldier>();
        for(var type:List.of(GUARD,AXEMAN,HUSK,AXEMAN)){
            var m=type.get().create(l);int side=3-attackers.size()*2;
            m.moveTo(Vec3.atBottomCenterOf(c.offset(-side,0,0)));
            Formation.join(m,chief.getUUID(),new Formation.Slot(type,side,2),0,1);
            m.finishRise();l.addFreshEntity(m);attackers.add(m);all.add(m);
        }
        h.assertTrue(Orders.duel(chief,defenders.getFirst()),"duel");
        var top=new HashSet<Soldier>();
        h.succeedWhen(()->{
            for(var m:attackers)if(m.getY()>=c.getY()+3.9)top.add(m);
            boolean dealt=defenders.stream().anyMatch(m->m.getHealth()<m.getMaxHealth());
            boolean took=attackers.stream().anyMatch(m->m.getHealth()<m.getMaxHealth());
            int age=chief.tickCount;
            boolean ok=top.size()>=3 && dealt && took;
            if(ok || age>600)all.forEach(Entity::discard);
            h.assertTrue(ok,"contact "+top.size()+" dealt="+dealt+" took="+took);
            System.out.println("V12 DUEL ticks="+age+" climbed="+top.size()+" damage both sides");
        });
    }

    @GameTest(template="field",batch="v12Mounted",timeoutTicks=490)
    public static void mountedAscent(GameTestHelper h){
        var l=h.getLevel();var c=battlefield(h,4);
        var king=(Ivory)KNIGHT.get().create(l);var horse=(Ivory)STEED.get().create(l);
        var slots=Formation.layout(13);
        var foe=target(h,c.offset(0,4,17));
        for(var m:List.of(king,horse)){
            m.moveTo(Vec3.atBottomCenterOf(c));
            Formation.join(m,king.getUUID(),slots.get(m==king?0:1),0,13);
            m.finishRise();l.addFreshEntity(m);
        }
        king.startRiding(horse,true);horse.positionRider(king);king.setTarget(foe);
        double[] peak={0};
        h.succeedWhen(()->{
            peak[0]=Math.max(peak[0],horse.getY()-c.getY());
            boolean hit=foe.getHealth()<998 && peak[0]>=4 && king.getVehicle()==horse;
            if(hit || horse.tickCount>=475){king.discard();horse.discard();foe.discard();}
            h.assertTrue(hit,"ride "+peak[0]+" "+foe.getHealth());
            System.out.println("V12 MOUNT ticks="+horse.tickCount+" ascent="+peak[0]+" hp="+foe.getHealth());
        });
    }
    @GameTest(template="field",batch="v12Fog",timeoutTicks=480)
    public static void lostContact(GameTestHelper h){
        var l=h.getLevel();var c=battlefield(h,6);
        var chief=HEAVY.get().create(l);chief.setNoAi(true);
        var guard=GUARD.get().create(l);var foe=target(h,c.offset(0,0,14));
        for(var m:List.of(chief,guard)){
            m.moveTo(Vec3.atBottomCenterOf(m==chief?c.offset(0,0,-1):c));
            Formation.join(m,chief.getUUID(),new Formation.Slot(m==chief?HEAVY:GUARD,0,m==chief?0:1),0,1);
            m.finishRise();l.addFreshEntity(m);
        }
        guard.setTarget(foe);
        // GameTest's batch clock can run while the arena is still loading.
        // Change the terrain only after the actual soldier has started walking.
        boolean[] checked={false,false,false};
        h.succeedWhen(()->{
            if(!checked[0] && guard.tickCount>=20){
                h.assertTrue(guard.getTarget()==foe && !guard.getNavigation().isDone(),"initial visible pursuit");
                for(int x=-10;x<=10;x++)for(int y=0;y<=5;y++)l.setBlock(c.offset(x,y,12),Blocks.STONE.defaultBlockState(),2);
                foe.moveTo(Vec3.atBottomCenterOf(c.offset(9,0,21)));
                checked[0]=true;
            }
            if(guard.tickCount>=35 && guard.tickCount<=150){
                var path=guard.getNavigation().getPath();
                var pos=path==null?null:path.getTarget();
                if(guard.getTarget()!=null || guard.hasLineOfSight(foe) || pos!=null && !pos.closerThan(c.offset(0,0,14),1.5))
                {
                    if(!checked[2])System.out.println("FOG DIAG age="+guard.tickCount+" expected="+c.offset(0,0,14)+" path="+pos+" sight="+guard.hasLineOfSight(foe)+" target="+guard.getTarget()+" pos="+guard.position());
                    checked[2]=true;
                }
                if(pos!=null)checked[1]=true;
            }
            var dest=guard.getNavigation().getTargetPos();
            h.assertTrue(checked[1] && !checked[2] && guard.tickCount>=214 && guard.getTarget()==null && foe.getHealth()==1000
                && (dest==null || dest.getZ()<c.getZ()+3),"memory expiry "+dest+" inspected="+checked[1]+" bad="+checked[2]+" health="+foe.getHealth()+" target="+guard.getTarget()+" home="+c+" age="+guard.tickCount);
            System.out.println("V12 FOG no blind lock, no damage, returning to "+dest);
            foe.discard();guard.discard();chief.discard();
        });
    }

    @GameTest(template="field",batch="v12Forest",timeoutTicks=490)
    public static void woodedSteps(GameTestHelper h){
        var l=h.getLevel();var c=battlefield(h,8);
        // Logs across the short line to the stairs. One passable bend near the eastern edge.
        for(int z:new int[]{4,7})for(int x=1;x<=(z==4?3:6);x++)for(int y=0;y<4;y++)
            l.setBlock(c.offset(x,y,z),Blocks.OAK_LOG.defaultBlockState(),2);
        var m=AXEMAN.get().create(l);var foe=target(h,c.offset(0,4,14));
        m.moveTo(Vec3.atBottomCenterOf(c));Formation.join(m,m.getUUID(),new Formation.Slot(AXEMAN,0,0),0,1);
        m.finishRise();l.addFreshEntity(m);m.setTarget(foe);
        int[] occluded={0};
        h.succeedWhen(()->{
            if(!m.hasLineOfSight(foe))occluded[0]++;
            boolean hit=occluded[0]>0 && foe.getHealth()<1000 && m.getY()>=c.getY()+4;
            if(hit || m.tickCount>=475){m.discard();foe.discard();}
            h.assertTrue(hit,"trees "+m.position()+" hp="+foe.getHealth()+" hidden="+occluded[0]);
            System.out.println("V12 FOREST ticks="+m.tickCount+" occluded="+occluded[0]+" hp="+foe.getHealth());
        });
    }

    @GameTest(template="field",batch="v13Cliff",timeoutTicks=440)
    public static void incomingHigh(GameTestHelper h){
        var l=h.getLevel();var c=ground(h).above(15);
        for(int x=-7;x<=7;x++)for(int z=-4;z<=28;z++){
            int high=z>=18?12:x>=3 && x<=6?Math.max(0,z-6):0;
            for(int y=-1;y<high;y++)l.setBlock(c.offset(x,y,z),Blocks.STONE.defaultBlockState(),2);
        }
        var s=KNIGHT.get().create(l);s.moveTo(Vec3.atBottomCenterOf(c));
        Formation.join(s,s.getUUID(),Formation.layout(8).getFirst(),0,8);
        s.finishRise();l.addFreshEntity(s);
        var v=target(h,c.offset(0,12,23));
        h.assertTrue(!s.hasLineOfSight(v),"crest does not obstruct");
        var arrow=new Arrow(l,v,new ItemStack(Items.ARROW),null);
        arrow.setPos(s.getX(),s.getY()+2,s.getZ()+1.6);
        arrow.setDeltaMovement(0,-.74,-1.48);l.addFreshEntity(arrow);
        int[] search={0};
        h.succeedWhen(()->{
            if(s.pursuit.investigating() && s.getTarget()==null)search[0]++;
            h.assertTrue(search[0]>5 && s.getY()>=c.getY()+11.9 && v.getHealth()<1000,
                "hill "+s.position()+" seek="+search[0]+" target="+s.getTarget()+" hp="+v.getHealth());
            System.out.println("V13 HILL ticks="+s.tickCount+" search="+search[0]+" gain="+(s.getY()-c.getY())+" hp="+v.getHealth());
            s.discard();v.discard();
        });
    }

    @GameTest(template="field",batch="v13Aim",timeoutTicks=165)
    public static void splitFire(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var team=new ArrayList<Soldier>();var victims=new ArrayList<LivingEntity>();
        for(int n=0;n<10;n++){
            var m=LONGBOWMAN.get().create(l);
            Formation.join(m,n==0?m.getUUID():team.getFirst().getUUID(),new Formation.Slot(LONGBOWMAN,n*1.4f,0),0,8);
            m.moveTo(Vec3.atBottomCenterOf(c.offset(-5+n,0,0)));m.finishRise();l.addFreshEntity(m);team.add(m);
        }
        for(int x=-4;x<=4;x+=4)victims.add(target(h,c.offset(x,0,20)));
        Orders.apply(team.getFirst(),true,Orders.HATE,Orders.ALL,true);
        Orders.apply(team.getFirst(),true,Orders.ACT,Orders.SHOOT,true);
        int[] peak={0};var times=new TreeSet<Integer>();
        h.succeedWhen(()->{
            for(var s:team)if(s.action()==Soldier.Action.VOLLEY)times.add(s.loadTicks());
            peak[0]=Math.max(peak[0],(int)team.stream().map(Mob::getTarget).filter(victims::contains).distinct().count());
            long hits=victims.stream().filter(v->v.getHealth()<1000).count();
            h.assertTrue(hits>=2 && peak[0]>=3 && times.size()>1 && team.stream().allMatch(s->s.getHealth()==15 && !team.contains(s.getTarget())),
                "split targets="+peak[0]+" hit="+hits+" times="+times);
            System.out.println("V13 SPLIT active="+peak[0]+" hit="+hits+" draws="+times+" friendly injuries=0");
            team.forEach(Entity::discard);victims.forEach(Entity::discard);
        });
    }
    @GameTest(template="field",batch="v13Essence")
    public static void crossbowBonus(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        for(int n=0;n<3;n++){
            var v=target(h,c.offset(0,0,n*3));v.setHealth(1);
            var bow=new ItemStack(n==2?Items.CROSSBOW:BOW.get());
            var a=n==1?ARROW.get().createArrow(l,new ItemStack(ARROW.get()),p,bow):new Arrow(l,p,new ItemStack(Items.ARROW),bow);
            var drops=new ArrayList<net.minecraft.world.entity.item.ItemEntity>();v.captureDrops(drops);
            v.hurt(l.damageSources().arrow(a,p),20);
            h.assertTrue(v.isDeadOrDying() && drops.stream().filter(d->d.getItem().is(ESSENCE.get())).mapToInt(d->d.getItem().getCount()).sum()==(n==2?0:1),"fatal bolt "+n);
            v.discard();
        }
        System.out.println("V13 BONUS ordinary/rot/vanilla = 1/1/0");h.succeed();
    }

    @GameTest(template="field",batch="v13Wild")
    public static void wildRolls(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        for(var type:List.of(EntityType.ZOMBIE,EntityType.SKELETON)){
            var original=type.create(l);
            int changed=0,bearers=0;
            for(int n=0;n<5200;n++){
                var mob=Wild.substitute(original,c);
                if(mob==original)continue;
                changed++;
                var s=(Soldier)mob;
                s.moveTo(Vec3.atBottomCenterOf(c));
                s.finalizeSpawn(l,l.getCurrentDifficultyAt(c),MobSpawnType.NATURAL,null);
                h.assertTrue((s instanceof Ivory)==(type==EntityType.SKELETON) && !s.inCompany(),"wrong faction");
                if(s.standard()>0){
                    bearers++;
                    h.assertTrue(Patrol.valid(s.standard(),s instanceof Ivory) && s.getPersistentData().getInt(Patrol.CODE)==s.standard()
                        && !s.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),"wild standard");
                }
            }
            System.out.println("V13 NATURAL "+type+" rolls=5200 replaced="+changed+" captains="+bearers);
            h.assertTrue(changed>1100 && changed<1500 && bearers>12 && bearers<80,"distribution");
        }
        h.succeed();
    }
    @GameTest(template="field",batch="v13Loot")
    public static void boneGearRates(GameTestHelper h){
        var l=h.getLevel();
        for(boolean army:new boolean[]{false,true})for(var type:HOST){
            var m=(Ivory)type.get().create(l);
            if(m.horse())continue;
            m.getPersistentData().putBoolean(Waves.MARK,army);
            m.getRandom().setSeed(332);
            var captured=new ArrayList<net.minecraft.world.entity.item.ItemEntity>();m.captureDrops(captured);
            int weapons=0,plates=0,rounds=0;
            for(int k=0;k<1600;k++){
                Salvage.bone(m,l,m.damageSources().generic());
                for(var d:captured){
                    var it=d.getItem();
                    if(it.is(Salvage.arm(m)))weapons++;
                    if(it.getItem() instanceof ArmorItem)plates++;
                    if(it.is(BoneGear.ROUND.get()))rounds++;
                }
                captured.clear();
            }
            System.out.println("V13 LOOT "+type.get()+" army="+army+" samples=1600 main="+weapons+" plates="+plates+" ammo="+rounds);
            h.assertTrue(weapons>=(army?6:48) && weapons<=(army?42:114) &&
                (!m.knight() || Math.abs(plates-(army?800:3200))<220) && (!m.gun() || rounds==1600),"rate");
        }
        h.succeed();
    }

    @GameTest(template="field",batch="v13Pace",timeoutTicks=195)
    public static void steadyCavalry(GameTestHelper h){
        var l=h.getLevel();var c=ground(h);
        var lead=(Ivory)KNIGHT.get().create(l);
        Formation.join(lead,lead.getUUID(),new Formation.Slot(KNIGHT,0,0),0,13);
        lead.moveTo(Vec3.atBottomCenterOf(c));lead.finishRise();l.addFreshEntity(lead);
        var mounts=new ArrayList<Ivory>();
        for(int x:new int[]{-4,4}){
            var rider=(Ivory)KNIGHT.get().create(l);var horse=(Ivory)STEED.get().create(l);
            for(var m:List.of(rider,horse)){
                m.moveTo(Vec3.atBottomCenterOf(c.offset(x,0,0)));
                Formation.join(m,lead.getUUID(),new Formation.Slot(m==rider?KNIGHT:STEED,-x,0),0,13);
                m.finishRise();l.addFreshEntity(m);
            }
            rider.startRiding(horse,true);horse.positionRider(rider);mounts.add(horse);
        }
        h.runAfterDelay(4,()->{
            lead.patrolUntil=230;lead.marching=false;lead.getPersistentData().putFloat("Heading",0);
            lead.getNavigation().moveTo(c.getX()+.5,c.getY(),c.getZ()+36.5,.73);
        });
        int[] moving={0},stops={0,0};
        h.succeedWhen(()->{
            if(lead.tickCount>15 && lead.getZ()-lead.zo>.035){
                moving[0]++;
                for(int k=0;k<2;k++){
                    var horse=mounts.get(k);
                    if(Math.hypot(horse.getX()-horse.xo,horse.getZ()-horse.zo)<.025)stops[k]++;
                }
            }
            if(moving[0]==100)System.out.println("V13 PACE over 100 walking ticks, pauses="+Arrays.toString(stops)+" separation="+mounts.get(0).distanceTo(mounts.get(1)));
            h.assertTrue(moving[0]>=100 && stops[0]<9 && stops[1]<9 && mounts.stream().allMatch(m->m.isVehicle() && Math.abs(m.getZ()-lead.getZ())<3),"stops="+Arrays.toString(stops));
            for(var horse:mounts){horse.getFirstPassenger().discard();horse.discard();}lead.discard();
        });
    }
}
