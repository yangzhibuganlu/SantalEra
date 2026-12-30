package dev.santalera;

import java.util.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import static dev.santalera.SantalEra.*;

/** Each file keeps its offset in a rotating coordinate system shared by the whole squad. */
final class Formation {
    record Slot(Supplier<EntityType<Soldier>> type,float side,float forward) {}
    private static void row(List<Slot> slots,Supplier<EntityType<Soldier>> type,int width,float depth) {
        for (int i=0;i<width;i++) slots.add(new Slot(type,(i-(width-1)/2F)*1.8F,depth));
    }
    // Complete the roster once, before identity, equipment and loot are assigned.
    // An existing gunner at a mount's station already occupies that seat.
    private static void fillSeats(List<Slot> slots) {
        for(int i=0;i<slots.size();i++) {
            var seat=slots.get(i);
            if(seat.type()!=BRUTE)continue;
            if(i>0 && isRider(slots,i-1))continue;
            slots.add(i++,new Slot(SHOOTER,seat.side(),seat.forward()));
        }
    }
    static boolean isRider(List<Slot> slots,int i) {
        if(i+1>=slots.size())return false;
        var rider=slots.get(i);
        var mount=slots.get(i+1);
        return (mount.type()==BRUTE && rider.type()!=BRUTE || mount.type()==STEED && (rider.type()==LONGBOWMAN || rider.type()==KNIGHT))
            && rider.side()==mount.side() && rider.forward()==mount.forward();
    }
    static boolean mountAll(List<Slot> slots,List<Soldier> units) {
        for(int i=0;i+1<units.size();i++) {
            if(!isRider(slots,i))continue;
            var rider=units.get(i);
            var mount=units.get(i+1);
            if(rider.getVehicle()==mount)continue;
            if(mount.isVehicle() || rider.isPassenger() || !rider.startRiding(mount,true))return false;
            mount.positionRider(rider);
        }
        return true;
    }
    static List<Slot> layout(int variant) {
        if(variant>=8)return IvoryRanks.layout(variant);
        var slots=new ArrayList<Slot>();
        slots.add(new Slot(HEAVY,0,0));
        if (variant==1) {
            row(slots,GUARD,3,3.6F);
            row(slots,SHOOTER,3,1.8F);
            for(int sign:new int[]{-1,1}) {
                slots.add(new Slot(HUSK,3.6F*sign,3.6F));
                slots.add(new Slot(HUSK,3.6F*sign,1.8F));
            }
            slots.add(new Slot(HUSK,0,-1.8F));
        } else if (variant==2) {
            row(slots,GUARD,5,5.4F);
            row(slots,HUSK,5,3.6F);
            row(slots,HUSK,5,1.8F);
        } else if (variant==3) {
            row(slots,SHOOTER,5,1.8F);
            row(slots,HUSK,5,5.4F);
            row(slots,HUSK,5,3.6F);
        } else {
            // A mounted pair has two slots and two UUIDs. Riders precede their mount.
            slots.add(new Slot(BRUTE,0,0));
            if(variant==4){
                row(slots,SHOOTER,3,2);
                row(slots,AXEMAN,4,3.8F);
                row(slots,AXEMAN,4,5.6F);
                row(slots,HUSK,5,7.4F);
                for(float x:new float[]{-5,5})for(float z:new float[]{2,4})slots.add(new Slot(HUSK,x,z));
                slots.add(new Slot(HUSK,0,-2));
            }else if(variant==5){
                for(float x:new float[]{-3,3}){
                    slots.add(new Slot(SHOOTER,x,0));
                    slots.add(new Slot(BRUTE,x,0));
                }
                row(slots,GUARD,4,2.4F);
                row(slots,GUARD,4,4.2F);
            }else{
                if(variant==7){
                    row(slots,HEAVY,4,2.3F);
                    row(slots,HEAVY,4,4.6F);
                }else{
                    for(int i=-2;i<=2;i++)slots.add(new Slot(BRUTE,i*2.6F,6));
                    row(slots,SHOOTER,4,2);
                    row(slots,SHOOTER,4,3.8F);
                }
            }
        }
        fillSeats(slots);
        return slots;
    }
    static final String UNIT="santalera:squad", LEAD="santalera:leader";
    static void join(Soldier mob, UUID id,Slot slot,float angle,int variant) {
        var tag=mob.getPersistentData();
        tag.putBoolean(Waves.MARK,true);
        tag.remove("santalera:disbanded");tag.putUUID(UNIT,id);
        mob.refreshRange();
        tag.putInt("Company",variant);
        Ledger.reinforce(mob,id);
        if(mob.getUUID().equals(id)) mob.standard(variant);
        mob.emerge();
        tag.putUUID(LEAD,id);
        tag.putFloat("Side",slot.side());
        tag.putFloat("Forward",slot.forward());
        tag.putFloat("Heading",angle);
    }
    static Vec3 offset(float angle,float side,float forward) {
        var dir=Vec3.directionFromRotation(0,angle);
        return new Vec3(dir.x*forward-dir.z*side,0,dir.z*forward+dir.x*side);
    }
    static boolean member(Soldier s) { return s.getPersistentData().hasUUID(UNIT); }
    static boolean same(Soldier a,Soldier b) {
        return member(a) && member(b) && a.getPersistentData().getUUID(UNIT).equals(b.getPersistentData().getUUID(UNIT));
    }
    static Soldier lead(Soldier s) {
        var tag=s.getPersistentData();
        if (tag.hasUUID(LEAD) && ((ServerLevel)s.level()).getEntity(tag.getUUID(LEAD)) instanceof Soldier l
            && l.isAlive() && same(s,l) && l.standard()>0) return l;
        return null;
    }
    private static List<Soldier> nearby(Soldier s) {
        return s.level().getEntitiesOfClass(Soldier.class,s.getBoundingBox().inflate(112),
            m->m.isAlive() && same(s,m));
    }
    static void fallen(Soldier s) {
        int flag=s.standard();
        if(flag==0 || !member(s))return;
        s.standard(0);
        ItemEntity drop=new ItemEntity(s.level(),s.getX(),s.getY()+.4,s.getZ(),new ItemStack(FLAGS.get(flag-1).get()));
        drop.getPersistentData().putUUID(UNIT,s.getPersistentData().getUUID(UNIT));
        drop.setDefaultPickUpDelay();
        drop.setDeltaMovement(0,.12,0);
        s.level().addFreshEntity(drop);
        for(var ally:nearby(s)) {
            var tag=ally.getPersistentData();
            tag.remove(LEAD);
            tag.putUUID("FallenFlag",drop.getUUID());
            tag.putLong("LostAt",s.level().getGameTime());
        }
    }
    static void abandon(Soldier s){
        var tag=s.getPersistentData();
        if(member(s))tag.putUUID("santalera:disbanded",Orders.squad(s));
        if(s instanceof Ivory i)i.resetFormation();
        tag.remove(UNIT); tag.remove(LEAD); tag.remove("FallenFlag"); tag.remove("LostAt");
        s.pursuit.clear();s.standard(0);s.refreshRange();
    }
    static void picked(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post e){
        var item=e.getItemEntity();
        if(!(item.level() instanceof ServerLevel l) || !item.getPersistentData().hasUUID(UNIT))return;
        for(var s:l.getEntitiesOfClass(Soldier.class,item.getBoundingBox().inflate(112),
                m->m.getPersistentData().hasUUID("FallenFlag") && m.getPersistentData().getUUID("FallenFlag").equals(item.getUUID())))
            abandon(s);
    }
    // Re-evaluate the escort as members fall or actually come under attack.
    private static void escorts(Soldier officer){
        var line=nearby(officer);
        line.removeIf(m->m.gunner() || m instanceof Ivory && m.isVehicle() || m==officer || m==officer.getRootVehicle() || m.isPassenger());
        int quota=line.size()<6?0:Math.min(4,line.size()/4);
        line.sort(Comparator.comparingDouble((Soldier m)->m.distanceToSqr(officer.getRootVehicle())
            +(m.guard() && m.hasShield()?0:8)+(m.escort?0:5)).thenComparing(Entity::getUUID));
        int chosen=0;
        for(var m:line){
            m.escort=chosen<quota && !pressed(m) && m.distanceToSqr(officer.getRootVehicle())<144;
            if(m.escort)m.escortSide=(chosen%2==0?1:-1)*(1.6F+1.6F*(chosen++/2));
        }
    }
    static boolean pressed(Soldier s){
        var attacker=s.getLastHurtByMob();
        return (s.getTarget()!=null && s.distanceToSqr(s.getTarget())<=25)
            || (attacker!=null && attacker.isAlive() && s.tickCount-s.getLastHurtByMobTimestamp()<80);
    }
    static Vec3 meleePost(Soldier s, LivingEntity foe, Vec3 slot){
        var chief=lead(s);
        if(chief==null || chief==s || chief.getRootVehicle()==s)return foe.position();
        var origin=chief.getRootVehicle().position();
        double d=foe.position().subtract(origin).horizontalDistanceSqr();
        if(s.escort && !pressed(s) && d>49)
            return origin.add(offset(chief.getPersistentData().getFloat("Heading"),s.escortSide,1.65F));
        // Respond to nearby attacks beyond the normal advance line, then fall back.
        double range=pressed(s)?25:s.guard()?16:19;
        if(s instanceof Ivory){
            range=pressed(s)?34:28;
            // Keep a moving screen in front of a mounted officer, even outside melee pursuit range.
            if(d>range*range && chief.isPassenger()){
                var advance=foe.position().subtract(origin).multiply(1,0,1).normalize();
                double side=s.getPersistentData().getFloat("Side");
                return origin.add(advance.scale(10)).add(-advance.z*side,0,advance.x*side);
            }
        }
        if(d<=range*range && s.position().subtract(origin).horizontalDistanceSqr()<(s instanceof Ivory?36*36:28*28))return foe.position();
        return slot;
    }
    // The reservation lives on the actual dropped standard. No per-tick race between soldiers.
    private static final String RUNNER="santalera:standard_runner";
    private static boolean available(Soldier s,ItemEntity flag){
        var t=s.getPersistentData();
        return s.isAlive() && !s.isNoAi() && !s.rising() && !s.stunned() && member(s)
            && t.hasUUID("FallenFlag") && t.getUUID("FallenFlag").equals(flag.getUUID())
            && !Orders.fixed(s) && !Orders.plan(s).quiet() && !(Orders.free(s) && s.getTarget()!=null)
            && !(s.getFirstPassenger() instanceof Soldier r && same(s,r))
            && (!(s.getVehicle() instanceof Soldier v) || !Orders.fixed(v) && !Orders.plan(v).quiet());
    }
    private static boolean assigned(Soldier self,ItemEntity flag){
        var data=flag.getPersistentData();
        var world=(ServerLevel)self.level();
        if(data.hasUUID(RUNNER) && world.getEntity(data.getUUID(RUNNER)) instanceof Soldier current
            && same(self,current) && available(current,flag))return current==self;
        if(data.getLong("santalera:next_pick")>world.getGameTime())return false;
        var next=world.getEntitiesOfClass(Soldier.class,flag.getBoundingBox().inflate(112),
            m->same(self,m) && available(m,flag)).stream().min(Comparator
            .comparingDouble((Soldier m)->m.getRootVehicle().distanceToSqr(flag)+(m.isPassenger()?9:0))
            .thenComparing(Entity::getUUID)).orElse(null);
        if(next==null){
            data.remove(RUNNER);data.putLong("santalera:next_pick",world.getGameTime()+5);return false;
        }
        data.putUUID(RUNNER,next.getUUID());
        if(next instanceof Ivory i)i.cancelOrder();
        if(next.getRootVehicle() instanceof Ivory h && h.horse())h.resetRun();
        return next==self;
    }
    static void orders(Soldier s){
        if(!member(s) || !s.isAlive())return;
        var tag=s.getPersistentData();
        Soldier officer=lead(s);
        if(officer!=null) {
            tag.remove("LostAt");
            if(s==officer && (s.tickCount%20==1 || s.tickCount==2))escorts(s);
            if(officer!=s && !Orders.fighting(s) && !Orders.plan(s).quiet() && s.tickCount%5==0 && !pressed(s) && (s.escort || s.getTarget()==null)) {
                var threat=officer.getLastHurtByMob();
                if(threat!=null && threat.isAlive() && !(threat instanceof Soldier)
                    && officer.tickCount-officer.getLastHurtByMobTimestamp()<100 && s.canAttack(threat)) {
                    s.setTarget(threat);
                    officer.setTarget(threat);
                }
            }
            return;
        }
        var world=(ServerLevel)s.level();
        long now=world.getGameTime();
        if(!tag.contains("LostAt"))tag.putLong("LostAt",now);
        if(now-tag.getLong("LostAt")>=400){
            abandon(s);
            return;
        }
        if(s.tickCount%10==0){
            for(var ally:nearby(s))if(ally.standard()>0){
                tag.putUUID(LEAD,ally.getUUID());return;
            }
        }
        if(!tag.hasUUID("FallenFlag") || !(world.getEntity(tag.getUUID("FallenFlag")) instanceof ItemEntity flag)
            || !flag.isAlive() || !flag.getPersistentData().hasUUID(UNIT)
            || !flag.getPersistentData().getUUID(UNIT).equals(tag.getUUID(UNIT))){
            // Keep fighting if the flag is gone. A temporarily unloaded item can return during the grace period.
            return;
        }
        if(!assigned(s,flag))return;
        Entity collector=s.getRootVehicle();
        if(s.isPassenger() && collector instanceof Ivory mount)mount.pursueFlag(flag);
        else if(s.isPassenger() && collector instanceof Soldier brute && s.tickCount%4==0)
            brute.getNavigation().moveTo(flag,1.18);
        if(!flag.hasPickUpDelay() && collector.getBoundingBox().inflate(.95,.7,.95).intersects(flag.getBoundingBox())){
            flag.discard();
            s.standard(tag.getInt("Company"));
            if(collector instanceof Soldier feet)feet.getNavigation().stop();
            for(var ally:nearby(s)){
                var t=ally.getPersistentData();
                t.putUUID(LEAD,s.getUUID()); t.remove("FallenFlag"); t.remove("LostAt");
            }
        }else if(!s.isPassenger() && s.tickCount%4==0){
            if(s.distanceToSqr(flag)<5 && s.hasLineOfSight(flag))
                s.getMoveControl().setWantedPosition(flag.getX(),flag.getY(),flag.getZ(),1.1);
            else s.getNavigation().moveTo(flag,1.25);
        }
    }
    static boolean searching(Soldier s){
        var tag=s.getPersistentData();
        if(!member(s) || !tag.hasUUID("FallenFlag") || !(s.level() instanceof ServerLevel l)
            || !(l.getEntity(tag.getUUID("FallenFlag")) instanceof ItemEntity flag) || !flag.isAlive())return false;
        var data=flag.getPersistentData();
        return data.hasUUID(RUNNER) && (s.getUUID().equals(data.getUUID(RUNNER)) ||
            s.getFirstPassenger() instanceof Soldier rider && rider.getUUID().equals(data.getUUID(RUNNER)));
    }
    // Only the flag bearer's feet (or its mount) choose a route.
    static void patrol(Soldier s,Vec3 slot){
        if(s.isPassenger() || !(s instanceof Ivory) && s.tickCount%6!=0)return;
        Soldier officer=lead(s);
        if(officer==null)return;
        if(officer.getRootVehicle()!=s){
            if(s instanceof Ivory i){
                var bearer=officer.getRootVehicle();
                var velocity=bearer.getDeltaMovement().multiply(1,0,1);
                boolean moving=officer.getTarget()==null && velocity.horizontalDistanceSqr()>.00012;
                if(i.horse()){
                    // Slow, bounded variation around the assigned lane. No per-tick randomness.
                    double phase=s.getUUID().hashCode()*.01+s.tickCount*.018;
                    float heading=officer.getPersistentData().getFloat("Heading");
                    slot=slot.add(offset(heading,(float)(.52*Math.sin(phase)),(float)(.84*Math.cos(phase*.71))));
                }
                if(moving)slot=slot.add(velocity.scale(i.horse()?10:14));
                slot=March.slot(s,March.spread(s,slot));
                double d=slot.distanceTo(s.position());
                if(moving && i.followStep(slot,velocity.horizontalDistance(),d))return;
                if(s.tickCount%4!=0)return;
                if(d>(i.horse()?2.12:1.45) || !s.getNavigation().isDone() && d>.85)
                    i.walkTo(slot,i.horse()?(d>6?1.1:.79):d>4?1.12:.84);
                else if(d<=.85)s.getNavigation().stop();
                return;
            }
            slot=March.slot(s,March.spread(s,slot));
            double d=slot.distanceToSqr(s.position());
            if(d>1)s.getNavigation().moveTo(slot.x,slot.y,slot.z,d>9?1.1:.72);
            else s.getNavigation().stop();
            return;
        }
        if(officer.getTarget()!=null)return;
        var tag=officer.getPersistentData();
        if(!s.getNavigation().isDone() && s.tickCount<s.patrolUntil)return;
        var point=net.minecraft.world.entity.ai.util.LandRandomPos.getPosTowards(s,12,3,
            s.position().add(offset(tag.getFloat("Heading"),0,12)));
        if(point==null)point=net.minecraft.world.entity.ai.util.LandRandomPos.getPos(s,12,3);
        if(tag.contains("santalera:site")){
            var home=Vec3.atBottomCenterOf(net.minecraft.core.BlockPos.of(tag.getLong("santalera:site")));
            if(point==null || home.distanceToSqr(point)>81)point=home.add(s.getRandom().nextInt(13)-6,0,s.getRandom().nextInt(13)-6);
        }
        if(point==null)return;
        if(s.getNavigation().moveTo(point.x,point.y,point.z,s instanceof Ivory i?(i.horse()?.49:.73):s.brute()?.6:.38)){
            s.patrolUntil=s.tickCount+180;
            float heading=(float)Math.toDegrees(Math.atan2(s.getX()-point.x,point.z-s.getZ()));
            officer.marchHeading=heading;officer.marching=true;
        }
    }
    static Vec3 station(Soldier s, LivingEntity foe) {
        var leader=lead(s);
        if(leader==null)return foe!=null && !s.gunner()?foe.position():s.position();
        CompoundTag origin=leader.getPersistentData(), self=s.getPersistentData();
        float angle=origin.getFloat("Heading");
        var target=leader.getTarget();
        if (target==null || !target.isAlive() || (target!=foe && !s.hasLineOfSight(target))) target=foe;
        if(s==leader && target==null && s.marching){
            angle=Mth.approachDegrees(angle,s.marchHeading,1.25f);
            origin.putFloat("Heading",angle);
        }
        if (s==leader && target!=null) {
            s.marching=false;
            angle=Mth.approachDegrees(angle,Soldier.yawTo(s,target),3);
            origin.putFloat("Heading",angle);
        }
        float side=self.getFloat("Side")-origin.getFloat("Side");
        float forward=self.getFloat("Forward")-origin.getFloat("Forward");
        boolean guard=leader instanceof Ivory i && i.company()==12 && i.knight();
        var slot=(guard?((Ivory)leader).guardPoint():leader.getRootVehicle().position()).add(offset(angle,side,forward));
        if (s!=leader) {
            self.putFloat("Heading",angle);
            if (!(s instanceof Ivory) && !Orders.fighting(s) && !Orders.plan(s).quiet() && target!=null && target!=foe && s.canAttack(target) && (foe==null || s.escort && !pressed(s))) s.setTarget(target);
        }
        if(s!=leader && target!=null && target.distanceToSqr(leader)<36 && !s.gunner()){
            // Break ranks to shield a pressured bearer, including a mounted one.
            var ahead=target.position().subtract(leader.position()).multiply(1,0,1).normalize();
            slot=leader.getRootVehicle().position().add(ahead.scale(1.65)).add(-ahead.z*side*.38,0,ahead.x*side*.38);
        }
        return slot;
    }
    static boolean leader(Soldier s) { return s.standard()>0; }
}
