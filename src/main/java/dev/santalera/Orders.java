package dev.santalera;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

public final class Orders {
    static final int AUTO=0, STILL=1, WALK=2, PATROL=3, DEFEND=4, ADVANCE=5, BLADE=6, SHOOT=7, COVER=8, ESCORT=9;
    static final int ALL=1, OTHER=2, DIRECT=3;
    static final String ACT="Action",HATE="Hate", PIN="Training",DUEL="Opponent", OWN="santalera:orders";
    record Plan(int action,int hate,UUID pin,Set<UUID> duel,boolean collective,int revision){
        boolean quiet(){return action==STILL || action==WALK || action==PATROL;}
        boolean active(){return action!=0 || hate!=0 || pin!=null || duel!=null;}
    }
    static final Plan NORMAL=new Plan(0,0,null,null,false,0);
    static UUID squad(Mob m){return m instanceof Soldier s && Formation.member(s)?s.getPersistentData().getUUID(Formation.UNIT):null;}
    // Losing a formation must not erase the opposing side in an ongoing staff battle.
    static UUID battleSide(Mob m){
        UUID id=squad(m);
        return id==null && m.getPersistentData().hasUUID("santalera:disbanded")?
            m.getPersistentData().getUUID("santalera:disbanded"):id;
    }
    static CompoundTag group(Mob m){
        UUID id=squad(m);
        return id!=null && m.level() instanceof ServerLevel l?Ledger.of(l).data.getCompound("Orders"+id):new CompoundTag();
    }
    static CompoundTag own(Mob m){return m.getPersistentData().getCompound(OWN);}
    static boolean override(CompoundTag t,CompoundTag g,String k){
        return t.contains(k) && (!g.contains(k+"Epoch") || t.getInt(k+"Epoch")==g.getInt(k+"Epoch"));
    }
    static Plan resolve(Mob m){
        if(!(m.level() instanceof ServerLevel level) || (battleSide(m)==null && !m.getPersistentData().contains(OWN)))return NORMAL;
        var g=group(m);var t=own(m);
        if(squad(m)==null && battleSide(m)!=null){
            var original=Ledger.of(level).data.getCompound("Orders"+battleSide(m));
            if(original.contains("Rivals"))g.put("Rivals",original.get("Rivals"));
        }
        boolean a=override(t,g,ACT),h=override(t,g,HATE);
        return new Plan((a?t:g).getInt(ACT),(h?t:g).getInt(HATE),
            a && t.hasUUID(PIN)?t.getUUID(PIN):null,h?(t.getInt(HATE)==DIRECT?opponents(t):null):opponents(g),!h && g.getInt(HATE)==ALL,
            31*t.getInt("Version")+g.getInt("Version"));
    }
    // A battle is a complete bipartite graph. Persist each roster independently so
    // unloaded companies need no entity lookup. Old saves contain one UUID.
    static Set<UUID> opponents(CompoundTag group){
        if(group.hasUUID(DUEL))return Set.of(group.getUUID(DUEL));
        if(!group.contains("Rivals"))return null;
        var result=new HashSet<UUID>();
        for(var entry:group.getList("Rivals",11))result.add(net.minecraft.nbt.NbtUtils.loadUUID(entry));
        return result.isEmpty()?null:result;
    }
    private static Set<UUID> rivals(Ledger ledger,UUID id){
        var existing=opponents(ledger.data.getCompound("Orders"+id));
        return existing==null?new HashSet<>():new HashSet<>(existing);
    }
    private static void writeTargets(CompoundTag g,Set<UUID> rivals){
        g.remove(DUEL);
        g.remove("Rivals");
        if(!rivals.isEmpty()){
            var list=new net.minecraft.nbt.ListTag();
            for(var enemy:rivals)list.add(net.minecraft.nbt.NbtUtils.createUUID(enemy));
            g.put("Rivals",list);
        }
    }
    private static void save(Ledger ledger,UUID id,Set<UUID> rivals){
        var g=ledger.data.getCompound("Orders"+id);
        writeTargets(g,rivals);
        ledger.data.put("Orders"+id,g);
        ledger.setDirty();
    }
    static void unpair(Ledger ledger,UUID id){
        var enemies=rivals(ledger,id);
        if(enemies.isEmpty())return;
        for(var enemy:enemies){
            var others=rivals(ledger,enemy);
            if(others.remove(id))save(ledger,enemy,others);
        }
        save(ledger,id,Set.of());
    }
    static boolean duel(Mob first,Mob second){
        var ledger=Ledger.of((ServerLevel)first.level());
        UUID a=squad(first),b=squad(second);
        if(a==null || b==null || a.equals(b))return false;
        return battle(ledger,Set.of(a),Set.of(b),false,false);
    }
    // Colour the full graph first. A contradictory assignment must not partially start a battle.
    static boolean battle(Ledger ledger,Set<UUID> a,Set<UUID> b,boolean clear,boolean start){
        if(a.isEmpty() || b.isEmpty() || !Collections.disjoint(a,b))return false;
        var left=new HashSet<>(a);var right=new HashSet<>(b);
        var queue=new ArrayDeque<>(a);queue.addAll(b);
        while(!queue.isEmpty()){
            var id=queue.removeFirst();
            boolean first=left.contains(id);
            for(var enemy:rivals(ledger,id)){
                if((first?left:right).contains(enemy))return false;
                if((first?right:left).add(enemy))queue.addLast(enemy);
            }
        }
        for(var id:left)save(ledger,id,right);
        for(var id:right)save(ledger,id,left);
        for(var side:List.of(a,b))for(var id:side){
            var g=ledger.data.getCompound("Orders"+id);
            if(start && g.getInt(ACT)>=STILL && g.getInt(ACT)<=PATROL)g.putInt(ACT,AUTO);
            if(clear)for(String k:List.of(ACT,HATE))g.putInt(k+"Epoch",g.getInt(k+"Epoch")+1);
        }
        return true;
    }
    static void individual(Mob m,int mode,Set<UUID> targets){
        var t=own(m);var g=group(m);
        t.remove(PIN);
        writeTargets(t,targets);
        if(mode==AUTO){
            t.remove(ACT);t.remove(HATE);
        }else{
            t.putInt(ACT,AUTO);t.putInt(HATE,mode);
            for(String key:List.of(ACT,HATE))t.putInt(key+"Epoch",g.getInt(key+"Epoch"));
        }
        t.putInt("Version",t.getInt("Version")+1);
        m.getPersistentData().put(OWN,t);
        update(m);
    }
    static void apply(Mob m,boolean team,String key,int mode,boolean clear){
        var g=group(m);
        var t=team?g:own(m);
        if(team && squad(m)==null)return;
        if(!team && key.equals(ACT))t.remove(PIN);
        if(mode<0)t.remove(key);else t.putInt(key,mode);
        if(!team || clear)t.putInt(key+"Epoch",g.getInt(key+"Epoch")+(team?1:0));
        t.putInt("Version",t.getInt("Version")+1);
        if(team){
            var ledger=Ledger.of((ServerLevel)m.level());
            if(key.equals(HATE))unpair(ledger,squad(m));
            ledger.data.put("Orders"+squad(m),g);ledger.setDirty();
        }else m.getPersistentData().put(OWN,t);
        update(m);
    }
    static void train(Mob m,LivingEntity v){
        var t=own(m);
        t.putInt(ACT,resolve(m).action);t.putInt(ACT+"Epoch",group(m).getInt(ACT+"Epoch"));
        t.putUUID(PIN,v.getUUID());m.getPersistentData().put(OWN,t);update(m);
    }
    static boolean canSelect(Mob m,int mode,boolean team){
        if(mode>=0 && mode<=2)return true;
        if(team)return mode>=3 && mode<=5;
        if(!(m instanceof Soldier s))return false;
        return switch(mode){
            case BLADE -> !s.isPassenger() && (!s.gunner() || s.heavy());
            case SHOOT -> s.gunner();
            case COVER -> !(s instanceof Ivory) && s.gunner() && !s.heavy() && !s.isPassenger();
            case ESCORT -> s.guard();
            default -> false;
        };
    }
    static boolean sameKind(Mob m,LivingEntity v){
        return m.getType()==v.getType() || m instanceof Soldier && v instanceof Soldier && (m instanceof Ivory)==(v instanceof Ivory) ||
            m instanceof Zombie && v instanceof Zombie && !(m instanceof Soldier) && !(v instanceof Soldier)
            || m.getTeam()!=null && m.getTeam().isAlliedTo(v.getTeam()) || m.isAlliedTo(v);
    }
    static boolean eligible(Mob m,LivingEntity v,Plan p){
        if(v==m || !v.isAlive() || v.level()!=m.level() || !v.isAttackable() || !v.canBeSeenAsEnemy() ||
            v.isInvulnerable() || m.isPassengerOfSameVehicle(v) || v instanceof Player pl && (pl.isSpectator() || pl.isCreative()))return false;
        if(p.hate==DIRECT)return p.duel!=null && p.duel.contains(v.getUUID());
        if(p.duel!=null)return v instanceof Mob b && battleSide(b)!=null && p.duel.contains(battleSide(b));
        if(p.hate==ALL)return !p.collective || !(m instanceof Soldier a && v instanceof Soldier b && Formation.same(a,b));
        if(p.hate==OTHER)return !sameKind(m,v);
        if(m instanceof Soldier)return (v instanceof Player || v instanceof AbstractVillager || v instanceof IronGolem || v==m.getLastHurtByMob() && !(v instanceof Soldier))
            && m.canAttack(v) && !m.isAlliedTo(v);
        return m.canAttack(v) && !m.isAlliedTo(v);
    }
    static boolean permittedHit(Mob m,LivingEntity v){
        var p=plan(m);
        if(p.quiet())return false;
        if(p.duel!=null || p.hate==ALL)return eligible(m,v,p);
        return !(v instanceof Soldier && m instanceof Soldier) || p.hate==OTHER && !sameKind(m,v);
    }
    static boolean free(Mob m){var p=plan(m);return p.hate==ALL && !p.collective && p.duel==null && !p.quiet();}
    static boolean fighting(Mob m){var p=plan(m);return p.duel!=null || p.hate!=0 || p.pin!=null;}
    static boolean fixed(Mob m){int a=plan(m).action;return a==STILL || a==DEFEND || a==SHOOT;}
    private static final class State {
        Plan plan=NORMAL;
        BlockPos origin;
        UUID selected;
        boolean installed;
    }
    private static final Map<Mob,State> states=new WeakHashMap<>();
    static Plan plan(Mob m){
        if(m.level().isClientSide())return NORMAL;
        var s=states.get(m);return s==null?NORMAL:s.plan;
    }
    private static void update(Mob m){
        Plan p=resolve(m);
        State state=states.get(m);
        if(state==null && !p.active())return;
        if(state==null){state=new State();states.put(m,state);}
        if(state.plan.equals(p))return;
        var previous=state.plan;
        state.plan=p;state.selected=null;
        if(previous.action!=p.action || state.origin==null){
            var t=m.getPersistentData();
            if(p.action==WALK && t.contains("santalera:walk"))state.origin=BlockPos.of(t.getLong("santalera:walk"));
            else state.origin=m.blockPosition();
            if(p.action==WALK)t.putLong("santalera:walk",state.origin.asLong());else t.remove("santalera:walk");
        }
        m.getNavigation().stop();m.setTarget(null);m.setLastHurtByMob(null);m.setAggressive(false);
        m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        m.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        if(m instanceof Soldier s){
            s.pursuit.clear();
            if(s.getVehicle() instanceof Ivory horse)horse.pursuit.clear();
            s.cancelOrder();
        }
        if(!state.installed){
            state.installed=true;
            m.goalSelector.addGoal(-20,new Drill(m,state));
        }
    }

    // Never set NoAI. A higher priority movement goal temporarily owns locomotion.
    static final class Drill extends Goal {
        final Mob m;final State state;
        private Vec3 previous;
        private int detour;
        Drill(Mob m,State state){this.m=m;this.state=state;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        public boolean requiresUpdateEveryTick(){return true;}
        public boolean canUse(){
            Plan p=state.plan;
            return p.quiet() || (!(m instanceof Soldier) && fighting(m) && m.getTarget()!=null &&
                !m.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) && !(m instanceof net.minecraft.world.entity.monster.RangedAttackMob));
        }
        @Override public void tick(){
            if(m.isPassenger())return;
            switch(state.plan.action){
                case STILL -> m.getNavigation().stop();
                case WALK -> {
                    if(m.tickCount%20!=0 || !m.getNavigation().isDone())return;
                    var o=state.origin;
                    for(int i=0;i<8;i++){
                        var to=o.offset(m.getRandom().nextInt(15)-7,0,m.getRandom().nextInt(15)-7);
                        if(!to.closerThan(o,8.01) || !m.level().hasChunkAt(to))continue;
                        if(m.getNavigation().moveTo(to.getX()+.5,to.getY(),to.getZ()+.5,1))break;
                    }
                }
                case PATROL -> {if(m instanceof Soldier s)Formation.patrol(s,Formation.station(s,null));}
                default -> {
                    var target=m.getTarget();
                    if(target==null || m.tickCount%8!=0)return;
                    var d=target.position().subtract(m.position()).multiply(1,0,1);
                    if(d.lengthSqr()<2.25){m.getNavigation().stop();return;}
                    if(detour>0 && !m.getNavigation().isDone()){detour--;return;}
                    // Vanilla terrain paths do not count a stationary crowd as an obstacle.
                    if(previous!=null && previous.distanceToSqr(m.position())<.15){
                        var side=d.normalize().yRot(m.getRandom().nextBoolean()?1.57F:-1.57F).scale(2);
                        m.getNavigation().moveTo(m.getX()+side.x,m.getY(),m.getZ()+side.z,1);
                        detour=2;
                    }else m.getNavigation().moveTo(target,1);
                    previous=m.position();
                }
            }
        }
        @Override public void stop(){m.getNavigation().stop();}
    }
    static boolean visible(Mob m,LivingEntity v,Plan p,double range){
        return v!=null && m.distanceToSqr(v)<=range*range && eligible(m,v,p) && m.hasLineOfSight(v);
    }
    static void before(EntityTickEvent.Pre e){
        if(e.getEntity() instanceof Mob m && m.level() instanceof ServerLevel l && m.isAlive()
                && (m instanceof Soldier || m.getPersistentData().contains(OWN)))tick(m,l);
    }
    static void tick(Mob m,ServerLevel l){
        update(m);
        var state=states.get(m);
        if(state==null || !state.plan.active() || m.isNoAi())return;
        Plan p=state.plan;
        if(p.quiet()){
            if(m.getTarget()!=null)m.setTarget(null);
            m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            m.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            return;
        }
        if(!fighting(m))return;
        double range=m instanceof Soldier s?s.searchRange():Math.min(64,Math.max(16,(m.getAttributes().hasAttribute(Attributes.FOLLOW_RANGE)?m.getAttributeValue(Attributes.FOLLOW_RANGE):16)));
        LivingEntity next=m.getTarget();
        boolean valid=visible(m,next,p,range);
        if(!valid || m.tickCount%10==0){
            if(!valid)next=null;
            if(p.pin!=null && l.getEntity(p.pin) instanceof LivingEntity v && visible(m,v,p,range))next=v;
            else if(m.tickCount%5==0 && (p.duel!=null || p.hate!=0)){
                if(m instanceof Ivory rider && rider.isPassenger()){
                    if(valid && (rider.slicing() || rider.getVehicle() instanceof Ivory horse && horse.action()!=Soldier.Action.IDLE))return;
                    rider.survey();
                }
                var choices=l.getEntitiesOfClass(LivingEntity.class,m.getBoundingBox().inflate(range),v->visible(m,v,p,range));
                if(m instanceof Soldier s && s.inCompany()){
                    if(valid && s.slicing())return;
                    next=Focus.choose(s,choices,next);
                }else next=choices.stream().min(Comparator.comparingDouble(v->m instanceof Ivory i?i.priority(v):m.distanceToSqr(v))).orElse(null);
            }
        }
        state.selected=next==null?null:next.getUUID();
        if(m.getTarget()!=next)m.setTarget(next);
        if(next!=null && !(m instanceof Soldier))m.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET,next);
    }
    static void after(EntityTickEvent.Post e){
        if(!(e.getEntity() instanceof Mob m) || m.level().isClientSide())return;
        if(fixed(m) && !m.isPassenger()){
            m.getNavigation().stop();m.setZza(0);m.setXxa(0);
        }
    }
    static void retarget(LivingChangeTargetEvent e){
        if(!(e.getEntity() instanceof Mob m) || m.level().isClientSide())return;
        var state=states.get(m);
        if(state==null || !state.plan.active())return;
        var v=e.getNewAboutToBeSetTarget();
        if(v==null)return;
        if(state.plan.quiet() || (fighting(m) && (!eligible(m,v,state.plan) ||
            state.selected!=null && !state.selected.equals(v.getUUID()))))e.setCanceled(true);
    }
    static void damage(LivingIncomingDamageEvent e){
        if(!(e.getSource().getEntity() instanceof Mob m) || m.level().isClientSide() || !m.isAlive())return;
        var p=plan(m);
        if(p.quiet() || (p.duel!=null || p.collective) && !eligible(m,e.getEntity(),p) ||
            p.hate==ALL && m.isPassengerOfSameVehicle(e.getEntity()))e.setCanceled(true);
    }
}
