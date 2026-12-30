package dev.santalera;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import static dev.santalera.SantalEra.*;

public class Soldier extends Zombie {
    public static final int WATCH_RANGE=384;
    private static final EntityDataAccessor<Boolean> COMPANY=SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.BOOLEAN);
    public boolean inCompany(){return entityData.get(COMPANY);}
    @Override public boolean removeWhenFarAway(double distanceSq){
        if(!super.removeWhenFarAway(distanceSq))return false;
        if(!inCompany())return true;
        // Vanilla ignores spectators when selecting the nearest player.
        if(distanceSq<=WATCH_RANGE*WATCH_RANGE)return false;
        for(var viewer:level().players())if(viewer.isSpectator() && distanceToSqr(viewer)<=WATCH_RANGE*WATCH_RANGE)return false;
        return true;
    }
    @Override public boolean shouldRenderAtSqrDistance(double distanceSq){
        return inCompany() && distanceSq<=WATCH_RANGE*WATCH_RANGE || super.shouldRenderAtSqrDistance(distanceSq);
    }
    @Override public int getMaxFallDistance(){return inCompany()?1:super.getMaxFallDistance();}
    int spaceCheck;
    Vec3 spacing=Vec3.ZERO;
    @Override protected Vec3 maybeBackOffFromEdge(Vec3 move,MoverType type){
        var step=super.maybeBackOffFromEdge(move,type);
        return type==MoverType.SELF && !level().isClientSide() && inCompany()?March.edge(this,step):step;
    }
    final Pursuit pursuit=new Pursuit();
    float marchHeading;
    boolean marching;
    boolean bashing;
    int patrolUntil, lostSight;
    private int modeUntil;
    private boolean melee,skirmishing;
    static final double EDGE=3.05;
    private int blocks, lastBlock, pressUntil, flankUntil;
    private java.util.UUID barrier;
    void deflected(LivingEntity defender){
        if(!gunner() || !isAlive() || Orders.fixed(this) || Orders.plan(this).quiet())return;
        var key=defender instanceof Soldier s && Formation.member(s)?Orders.squad(s):defender.getUUID();
        if(!key.equals(barrier)){blocks=0;pressUntil=0;}
        if(tickCount-lastBlock>220)blocks=0;
        barrier=key;lastBlock=tickCount;
        if(++blocks>=2){
            blocks=0;
            pressUntil=tickCount+300;flankUntil=0;
        }
    }
    void penetrated(){blocks=0;barrier=null;pressUntil=0;}
    boolean pressing(LivingEntity v){
        if(v==null || !v.isAlive() || tickCount>=pressUntil || Orders.fixed(this) || Orders.plan(this).quiet())return false;
        return java.util.Objects.equals(barrier,v instanceof Soldier s && Formation.member(s)?Orders.squad(s):v.getUUID());
    }
    // Circle a planted shield on foot. The ordinary block cone still applies at impact.
    private boolean circle(LivingEntity target){
        if(!(target instanceof Player p) || !(Arms.planted(p) || p.isBlocking()) || distanceToSqr(p)>16
                || !pressing(p) || !Arms.facing(p,position().subtract(p.position())))return false;
        if(flankUntil==0)flankUntil=tickCount+55;
        if(tickCount>=flankUntil)return false;
        var forward=Vec3.directionFromRotation(0,p.getYRot());
        double side=(getId()&1)==0?1:-1;
        // Ordinary moveTo accepts a point one block short and can stop against the
        // front of the shield. Aim beyond the shoulder with zero path tolerance.
        var waypoint=p.position().add(-forward.z*side*1.85,0,forward.x*side*1.85).subtract(forward.scale(1.8));
        var goal=net.minecraft.core.BlockPos.containing(waypoint);
        if(!level().hasChunkAt(goal))return false;
        var nav=getNavigation();
        if(nav.isDone() || tickCount%5==0 && !goal.equals(nav.getTargetPos())){
            var path=nav.createPath(goal,0);
            if(path==null || !nav.moveTo(path,1))return false;
        }
        return !nav.isDone();
    }
    private boolean useBlade(LivingEntity foe){
        if(isPassenger() || foe==null || !foe.isAlive()){melee=false;modeUntil=0;return false;}
        int requested=Orders.plan(this).action();
        if(requested==Orders.BLADE)return true;
        if(requested==Orders.SHOOT)return false;
        if(pressing(foe)){melee=true;modeUntil=tickCount+20;return true;}
        double d=distanceToSqr(foe);
        if(tickCount>=modeUntil && (melee?d>5*5:d<3.5*3.5)){
            melee=!melee;
            modeUntil=tickCount+60;
        }
        return melee;
    }
    @Override public boolean isWithinMeleeAttackRange(LivingEntity target){
        return knife()?distanceToSqr(target)<=6.25:brute()?distanceToSqr(target)<=3.25*3.25:super.isWithinMeleeAttackRange(target);
    }
    private void cleave(){
        var center=position();
        var front=Vec3.directionFromRotation(0,getYRot());
        for(var v:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(3.6,1,3.6))){
            if(v==this || !v.isAlive() || v.isPassengerOfSameVehicle(this) || !Orders.permittedHit(this,v)
                    || (!Orders.free(this) && isAlliedTo(v)) || !canAttack(v) || !hasLineOfSight(v))continue;
            var diff=v.position().subtract(center).multiply(1,0,1);
            if(diff.lengthSqr()>3.6*3.6 || (diff.lengthSqr()>1.4*1.4 && front.dot(diff.normalize())<.258819))continue;
            v.hurt(damageSources().mobAttack(this),10);
        }
        if(level() instanceof ServerLevel l)for(int i=-3;i<=3;i++){
            var pt=center.add(front.yRot(i*.38F).scale(2.6));
            l.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,pt.x,pt.y+1,pt.z,1,0,0,0,0);
        }
    }
    enum Action { IDLE, DRAW, LOAD, READY, RECOIL, BASH, STOW, RISE, CHOP, EQUIP, RESLING, UNSHEATHE, VOLLEY, LOB, PRIME, RETREAT, CHARGE }
    private static final EntityDataAccessor<Integer> RELOAD=SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> MOTION=SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> BLOCK_AFTER=SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> STAGGER=SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.LONG);
    int stunnedFor(){return (int)Math.max(0,entityData.get(STAGGER)-level().getGameTime());}
    boolean stunned(){return stunnedFor()>0;}
    private void thrownFrom(Soldier mount){
        if(!isAlive())return;
        var seat=position();
        if(isPassenger())stopRiding();
        // Start on the saddle, fall under gravity. Pick the clear side before imparting momentum.
        var side=Vec3.directionFromRotation(0,mount.getYRot()+90);
        if(level().noCollision(this,getBoundingBox().move(seat.subtract(position()))))setPos(seat);
        for(int sign:new int[]{1,-1}){
            var step=side.scale(sign*1.45);
            if(level().noCollision(this,getBoundingBox().expandTowards(step))){
                setDeltaMovement(side.scale(sign*(mount.brute()?.24:.19)).add(0,.12,0));hurtMarked=true;break;
            }
        }
        entityData.set(STAGGER,level().getGameTime()+60);
        act(Action.IDLE);cancelOrder();getNavigation().stop();setTarget(null);
        setAggressive(false);setZza(0);setXxa(0);
    }
    static final String FIRED="santalera:heavy_bolts";
    boolean dry(){return heavy() && getPersistentData().getInt(FIRED)>=15;}
    private static final EntityDataAccessor<Long> SINCE=SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.LONG);
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(COMPANY,false);b.define(FLAG,0);b.define(STAGGER,0L);
        b.define(RELOAD,36);
        b.define(MOTION,0);
        b.define(SINCE,0L);b.define(BLOCK_AFTER,0L);
    }
    Action action() { return Action.values()[entityData.get(MOTION)]; }
    int elapsed() { return (int)Math.max(0,level().getGameTime()-entityData.get(SINCE)); }
    void act(Action a) {
        if (action()==a) return;
        if(this instanceof Ivory i){
            if(a==Action.PRIME)entityData.set(RELOAD,Ivory.LOAD+random.nextInt(11)-5);
            if(a==Action.LOB || a==Action.VOLLEY)entityData.set(RELOAD,32+random.nextInt(5)-2);
        }
        entityData.set(MOTION,a.ordinal());
        entityData.set(SINCE,level().getGameTime());
    }
    void cancelOrder(){
        if(rising() || !isAlive() || brute() && slicing())return;
        locked=null;
        melee=false;modeUntil=0;penetrated();
        if(gunner())setItemSlot(EquipmentSlot.MAINHAND,heavy() && !isPassenger() && shattered()?prop(SABER.get()):new ItemStack(BOW.get()));
        act(Action.IDLE);
    }
    public static boolean gunnerRound(DamageSource source){
        return source.getDirectEntity() instanceof BoneShot shot && shot.getPersistentData().getBoolean("santalera:gunner");
    }
    public static boolean friendlyVolley(AbstractArrow arrow,Entity other){
        return arrow.getPersistentData().getBoolean("santalera:volley") && arrow.getOwner() instanceof Ivory s
            && other instanceof Soldier v && s.comrade(v);
    }
    boolean comrade(Soldier other) {
        if(Orders.plan(this).hate()==Orders.ALL)return !Orders.permittedHit(this,other);
        if(other instanceof Ivory && Orders.plan(this).hate()==Orders.OTHER)return false;
        if(Orders.plan(this).duel()!=null)return !Orders.permittedHit(this,other);
        return other!=this && (Formation.same(this,other) || (!Formation.member(this) && !Formation.member(other)));
    }
    static float yawTo(Entity from,Entity to) {
        return (float)Math.toDegrees(Math.atan2(from.getX()-to.getX(),to.getZ()-from.getZ()));
    }
    private void turn(LivingEntity enemy) {
        float yaw=yawTo(this,enemy);
        setYRot(Mth.approachDegrees(getYRot(),yaw,12));
        yBodyRot=Mth.approachDegrees(yBodyRot,yaw,12);
        getLookControl().setLookAt(enemy,16,18);
    }
    boolean aligned(LivingEntity enemy) {
        float yaw=yawTo(this,enemy);
        return Math.abs(Mth.wrapDegrees(getYRot()-yaw))<9
            && Math.abs(Mth.wrapDegrees(yBodyRot-yaw))<9 && Math.abs(Mth.wrapDegrees(yHeadRot-yaw))<10;
    }
    // Reject unseen orders from the flag bearer, its mount or a deployment target.
    // A ray trace must never synchronously request a missing chunk on behalf of a squad.
    @Override public boolean hasLineOfSight(Entity other) {
        if((Formation.member(this) || this instanceof Ivory) && level() instanceof ServerLevel world) {
            if(other.level()!=world)return false;
            var here=chunkPosition();
            var there=other.chunkPosition();
            for(int x=Math.min(here.x,there.x);x<=Math.max(here.x,there.x);x++)
                for(int z=Math.min(here.z,there.z);z<=Math.max(here.z,there.z);z++)
                    if(world.getChunkSource().getChunkNow(x,z)==null)return false;
        }
        return super.hasLineOfSight(other);
    }
    @Override public void setTarget(LivingEntity next) {
        if(next!=null && Formation.member(this) && (distanceToSqr(next)>searchRange()*searchRange() || !hasLineOfSight(next)))return;
        super.setTarget(next);
    }
    private void halt() {
        getNavigation().stop();
        setZza(0); setXxa(0);
        if(recoilTicks==0)setDeltaMovement(0,getDeltaMovement().y,0);
    }
    @Override public void travel(Vec3 input) {
        if(brute() && isDeadOrDying()){setDeltaMovement(Vec3.ZERO);return;}
        if (!level().isClientSide() && !(this instanceof Ivory) && (rising() || slicing() || swapping() || gunner() && !skirmishing && action()!=Action.IDLE)) {
            halt();
            super.travel(Vec3.ZERO);
        } else super.travel(input);
    }
    @Override public void tick() {
        super.tick();
        if(level().isClientSide()) return;
        if(isDeadOrDying())return;
        if(stunned()){getNavigation().stop();setTarget(null);return;}
        if(rising()){
            if(elapsed()>=100)finishRise();
            else {dig((ServerLevel)level());return;}
        }
        var target=getTarget();
        if(target!=null && pursuit.investigating() && hasLineOfSight(target))pursuit.clear();
        if(target!=null){
            if(hasLineOfSight(target))lostSight=0;else lostSight++;
            if((Formation.member(this) && lostSight>0) || !target.isAlive() || target instanceof Player p && (p.isCreative() || p.isSpectator())
                    || distanceToSqr(target)>searchRange()*searchRange() || lostSight>120) {
                setTarget(null);lostSight=0;
            }
        }else lostSight=0;
        if(!(this instanceof Ivory) && inCompany() && !Orders.fighting(this) && !Orders.plan(this).quiet() && !slicing()
                && getTarget()!=null && (tickCount+getId())%24==0){
            var chosen=Focus.scan(this,getTarget());
            if(chosen!=null && chosen!=getTarget())setTarget(chosen);
        }
        var memory=getPersistentData();
        if(tickCount==1 && memory.contains(SHIELD_READY))entityData.set(BLOCK_AFTER,memory.getLong(SHIELD_READY));
        if(tickCount==1 && memory.hasUUID(Ledger.ORIGINAL))Ledger.of((ServerLevel)level()).register(this);
        if(!Orders.plan(this).active() && memory.contains("santalera:home") && tickCount%20==0 && !isPassenger()){
            var home=net.minecraft.core.BlockPos.of(memory.getLong("santalera:home"));
            int limit=memory.getBoolean(Watch.TOWER)?3:memory.contains("santalera:section")?10:memory.contains("santalera:house")?12:22;
            restrictTo(home,limit);
            if(!Formation.member(this) && getTarget()==null && !home.closerToCenterThan(position(),limit))
                getNavigation().moveTo(home.getX()+.5,home.getY(),home.getZ()+.5,1);
        }
        Formation.orders(this);
        Patrol.march(this);
        if(this instanceof Ivory unit){unit.drill();return;}
        if(heavy() && isPassenger() && (slicing() || swapping() || getMainHandItem().is(SABER.get())))cancelOrder();
        combatTick();
        // Upgrade the duplicate vanilla shield from 1.0.0 saves.
        if(knife() && gunner() && !slicing() && !swapping() && (getTarget()==null || isPassenger()))changeWeapon(false);
        if (guard() && getOffhandItem().is(Items.SHIELD)) setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        if ((action()==Action.BASH && elapsed()>=12) || (action()==Action.STOW && elapsed()>=13)) act(Action.IDLE);
        if(heavy() && !isPassenger() && shattered() && action()==Action.IDLE && getMainHandItem().is(BOW.get()))
            setItemSlot(EquipmentSlot.MAINHAND,prop(SABER.get()));
    }
    public Soldier(EntityType<? extends Zombie> type, Level level) {
        super(type, level);
        getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.05);
        if(brute())getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.65);
        kit();
    }
    boolean brute(){return getType()==BRUTE.get();}
    boolean axeman(){return getType()==AXEMAN.get();}
    private static final EntityDataAccessor<Integer> FLAG=SynchedEntityData.defineId(Soldier.class,EntityDataSerializers.INT);
    int standard(){return entityData.get(FLAG);}
    void standard(int v){entityData.set(FLAG,v);}
    void finishRise(){act(Action.IDLE);}
    void emerge(){act(Action.RISE);}
    boolean rising(){return action()==Action.RISE;}
    boolean slicing(){return action()==Action.CHOP;}
    int strikeTime(){return brute()?15:axeman()?8:6;}
    boolean escort;
    float escortSide;
    int loadTicks(){return entityData.get(RELOAD);}
    private int recovery, recoilTicks;
    int interval(){return brute()?36:axeman()?24:heavy() || knife()?18:16;}
    static final int SPOT=64,RANGE=44;
    int searchRange(){return Formation.member(this)?(gunner()?SPOT:72):64;}
    void refreshRange(){
        entityData.set(COMPANY,Formation.member(this));
        var range=getAttribute(Attributes.FOLLOW_RANGE);
        if(range!=null)range.setBaseValue(searchRange());
    }
    private LivingEntity locked;
    private DamageSource fatal;
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag t){
        super.addAdditionalSaveData(t);
        t.putInt("Standard",standard());
        if(stunned())t.putLong("SaddleShock",entityData.get(STAGGER));
        if(rising())t.putInt("DigTicks",elapsed());
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag t){
        super.readAdditionalSaveData(t);
        if(brute())getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.65);
        if(heavy() && shattered())setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        if(guard() && shattered())setItemSlot(EquipmentSlot.MAINHAND,prop(SABER.get()));
        refreshRange();
        Patrol.outfit(this);
        standard(t.getInt("Standard"));
        entityData.set(STAGGER,t.getLong("SaddleShock"));
        if(getAttribute(Attributes.STEP_HEIGHT).getBaseValue()<1)getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.05);
        if(t.contains("DigTicks")){
            emerge();
            entityData.set(SINCE,level().getGameTime()-t.getInt("DigTicks"));
        }
        if(guard()||heavy()){
            getAttribute(Attributes.ARMOR).setBaseValue(guard()?0:2);
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(guard()?(shattered()?.23:.16):.26);
        }
        if(guard() && getMainHandItem().is(Items.SHIELD))setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(SHIELD.get()));
        if(heavy())setItemSlot(EquipmentSlot.MAINHAND,shattered()?prop(SABER.get()):new ItemStack(BOW.get()));
    }
    @Override public boolean isPushable(){return !rising() && super.isPushable();}
    @Override protected boolean isImmobile(){return stunned() || rising() || super.isImmobile();}
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound(){
        return brute()?SoundEvents.RAVAGER_AMBIENT:super.getAmbientSound();
    }
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source){
        return brute()?SoundEvents.RAVAGER_HURT:super.getHurtSound(source);
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound(){
        return brute()?SoundEvents.RAVAGER_DEATH:super.getDeathSound();
    }
    @Override public float getVoicePitch(){return brute()?.69f+random.nextFloat()*.08f:super.getVoicePitch();}
    private int bellowAfter;
    // SpawnEggItem checks isBaby after calling setBaby(true). Reject that path and legacy baby NBT.
    @Override public final void setBaby(boolean ignored){super.setBaby(false);}
    @Override protected boolean isSunSensitive(){return !Formation.member(this) && !brute() && !rising() && getItemBySlot(EquipmentSlot.HEAD).isEmpty() && super.isSunSensitive();}
    @Override public boolean isInvulnerableTo(DamageSource src){return rising() || super.isInvulnerableTo(src);}
    @Override public boolean hurt(DamageSource src,float amount){
        return !rising() && !(brute() && isDeadOrDying()) && super.hurt(src,amount);
    }
    @Override public void knockback(double strength,double x,double z){
        if(rising() || isDeadOrDying())return;
        if(heavy() && action()!=Action.IDLE){strength*=.6;recoilTicks=6;}
        super.knockback(strength,x,z);
    }
    @Override protected void addPassenger(Entity passenger){
        super.addPassenger(passenger);
        if(passenger instanceof Soldier s)Ledger.pair(s,this);
    }
    @Override public LivingEntity getControllingPassenger(){return brute()?null:super.getControllingPassenger();}
    @Override public Vec3 getPassengerRidingPosition(Entity rider){
        if(!brute())return super.getPassengerRidingPosition(rider);
        var behind=Vec3.directionFromRotation(0,getYRot()).scale(-.52);
        return position().add(behind).add(0,2.82,0);
    }
    @Override public Vec3 getVehicleAttachmentPoint(Entity mount){
        return mount instanceof Soldier s && s.brute()?Vec3.ZERO:super.getVehicleAttachmentPoint(mount);
    }
    int armorAt(Vec3 incoming){
        double dot=Vec3.directionFromRotation(0,getYRot()).dot(incoming.multiply(1,0,1).normalize());
        return dot>=.7071067?6:dot<=-.7071067?0:2;
    }
    @Override protected float getDamageAfterArmorAbsorb(DamageSource src,float damage){
        if(!guard() || src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR) || src.getSourcePosition()==null)
            return super.getDamageAfterArmorAbsorb(src,damage);
        var incoming=src.getDirectEntity() instanceof Projectile p?p.getDeltaMovement().reverse():src.getSourcePosition().subtract(position());
        Fracture.wear(this,src,damage);
        return net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(this,damage,src,armorAt(incoming)+getArmorValue(),
            (float)getAttributeValue(Attributes.ARMOR_TOUGHNESS));
    }
    @Override public void die(DamageSource cause){
        if(dead)return;
        var riders=java.util.List.copyOf(getPassengers());
        super.die(cause);
        if(!dead || level().isClientSide())return;
        for(var rider:riders)if(rider instanceof Soldier s)s.thrownFrom(this);
        Patrol.fallen(this);
        Ledger.death(this,cause);
        Formation.fallen(this);
        Watch.vacancy(this);
        if(brute()){
            ejectPassengers();
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            clearFire();
        }
    }
    @Override protected void dropAllDeathLoot(ServerLevel l,DamageSource cause){
        // Never expose the cosmetic saber to vanilla equipment/looting rolls.

        if(knife() || this instanceof Ivory)setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        if(brute())fatal=cause;
        else super.dropAllDeathLoot(l,cause);
    }
    @Override protected void tickDeath(){
        if(!brute()){super.tickDeath();return;}
        setDeltaMovement(Vec3.ZERO);
        if(level() instanceof ServerLevel level && deathTime%8==0) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SNEEZE,getX(),getY()+1.8,getZ(),5,.7,.65,.7,.035);
            if(deathTime%24==0)playSound(SoundEvents.SLIME_SQUISH,1,.42F+deathTime*.005F);
        }
        if(++deathTime>=100 && level() instanceof ServerLevel l && !isRemoved()){
            Detonation.explode(this,l);
            super.dropAllDeathLoot(l,fatal!=null?fatal:damageSources().generic());
            remove(RemovalReason.KILLED);
        }
    }
    private void combatTick(){
        if(recoilTicks>0)recoilTicks--;
        if(recovery>0)recovery--;
        if(swapping() && elapsed()>=swapTicks())act(Action.IDLE);
        if(!slicing())return;
        getNavigation().stop();
        if(locked!=null && locked.isAlive() && elapsed()<strikeTime()-2)turn(locked);
        if(elapsed()>=strikeTime() && locked!=null){
            double reach=heavy()?EDGE:knife()?2.5:2.55;
            if(brute())cleave();
            else if(locked.isAlive() && Orders.permittedHit(this,locked) && distanceToSqr(locked)<=reach*reach && Arms.facing(this,locked.position().subtract(position()))
                && getSensing().hasLineOfSight(locked)){
                locked.hurt(damageSources().mobAttack(this),knife()?6:axeman()?5:8);
            }
            playSound(SoundEvents.PLAYER_ATTACK_STRONG,1,brute()?.55F:.9F);
            locked=null;
        }
        if(elapsed()>=strikeTime()+(brute()?19:9))act(Action.IDLE);
    }
    private void dig(ServerLevel l){
        if(!isPassenger() && tickCount%4==0){
            var at=blockPosition().below();
            l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,l.getBlockState(at)),
                getX(),getY()+.12,getZ(),brute()?20:8,getBbWidth()*.55,.22,getBbWidth()*.55,.12);
            if(tickCount%20==0)playSound(SoundEvents.GRAVEL_BREAK,.6F,.65F);
        }
    }
    boolean guard() { return getType() == GUARD.get(); }
    boolean heavy() { return getType() == HEAVY.get(); }
    boolean gunner() { return heavy() || getType() == SHOOTER.get(); }
    boolean hasShield() { return heavy() && getOffhandItem().is(WALL.get()) || guard() && getMainHandItem().is(SHIELD.get()); }
    private static final String SHIELD_READY="santalera:shield_ready";
    void restShield(){
        long ready=level().getGameTime()+100;
        getPersistentData().putLong(SHIELD_READY,ready);
        entityData.set(BLOCK_AFTER,ready);
    }
    float stagger(float partial){
        float left=entityData.get(BLOCK_AFTER)-level().getGameTime()-partial;
        return hasShield()?Mth.clamp(Math.min(left,100-left)/5,0,1):0;
    }
    boolean shieldReady(){return hasShield() && level().getGameTime()>=getPersistentData().getLong(SHIELD_READY);}
    boolean covers(Vec3 hit,Vec3 velocity){
        if(!shieldReady() || !isAlive() || rising())return false;
        var front=Vec3.directionFromRotation(0,getYRot());
        double incoming=-front.dot(velocity);
        if(incoming<.57*velocity.horizontalDistance() || incoming<1e-5)return false;
        // Entity hits include a projectile margin. Project the incoming ray onto
        // the front of the shield to test height and width in the wearer's frame.
        var p=hit.subtract(position());
        double t=(p.dot(front)-.4)/incoming;
        if(t*incoming<-.85 || (t-1)*incoming>.5)return false;
        var contact=p.add(velocity.scale(t));
        double side=contact.x*front.z-contact.z*front.x;
        boolean low=heavy() && !isPassenger() && (action()==Action.LOAD || action()==Action.READY || action()==Action.RECOIL);
        return Math.abs(side)<=(heavy()?.42:.31) && contact.y>=(heavy()?.13:.42)
            && contact.y<=(heavy()?(low?1.31:1.46):1.34);
    }
    boolean shattered(){return getPersistentData().getBoolean("santalera:shattered");}
    boolean knife(){return (guard() || gunner() && !heavy()) && getMainHandItem().is(SABER.get());}
    int swapTicks(){return action()==Action.UNSHEATHE?10:4;}
    boolean swapping(){return action()==Action.UNSHEATHE || action()==Action.EQUIP || action()==Action.RESLING;}
    void absorbArrow(AbstractArrow arrow){
        if(!guard() || !hasShield() || rising() || !isAlive())return;
        double damage=arrow.getPersistentData().contains(BoneBow.DRAWN)?arrow.getPersistentData().getFloat(BoneBow.DRAWN)
            :arrow.getPersistentData().contains(Arms.POWER)?arrow.getPersistentData().getInt(Arms.POWER)
            :Math.ceil(arrow.getDeltaMovement().length()*arrow.getBaseDamage());
        wearShield(1+Mth.floor(damage));
    }
    void wearShield(int amount){
        if(!hasShield() || amount<=0 || rising() || !isAlive())return;
        var shield=heavy()?getOffhandItem():getMainHandItem();
        shield.hurtAndBreak(amount,this,heavy()?EquipmentSlot.OFFHAND:EquipmentSlot.MAINHAND);
        if(!shield.isEmpty())return;
        brokenShield();
    }
    void brokenShield(){
        if(shattered())return;
        setItemSlot(heavy()?EquipmentSlot.OFFHAND:EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        playSound(SoundEvents.SHIELD_BREAK,1,.72F);
        getPersistentData().putBoolean("santalera:shattered",true);
        if(guard())getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.23);
        if(heavy() && isPassenger())return;
        if(getMainHandItem().is(SABER.get()))return; // Do not cancel a committed slash.
        halt();
        setItemSlot(EquipmentSlot.MAINHAND,prop(SABER.get()));
        act(Action.UNSHEATHE);
    }
    private void changeWeapon(boolean blade){
        skirmishing=false;
        halt();
        setItemSlot(EquipmentSlot.MAINHAND,blade?prop(SABER.get()):new ItemStack(BOW.get()));
        act(blade?Action.EQUIP:Action.RESLING);
    }
    static AttributeSupplier stats(double hp,double speed,double armor,double damage) {
        return Zombie.createAttributes().add(Attributes.MAX_HEALTH,hp).add(Attributes.MOVEMENT_SPEED,speed)
            .add(Attributes.ARMOR,armor).add(Attributes.ATTACK_DAMAGE,damage).add(Attributes.FOLLOW_RANGE,64)
            .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE,0).build();
    }
    ItemStack prop(Item item){
        var stack=new ItemStack(item);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY);
        return stack;
    }
    private void kit() {
        setCanPickUpLoot(false);
        if (guard()) {
            setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(SHIELD.get()));
            setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        }
        if(brute())setItemSlot(EquipmentSlot.MAINHAND,prop(CLEAVER.get()));
        if(axeman())setItemSlot(EquipmentSlot.MAINHAND,prop(AXE.get()));
        if (gunner() && !(this instanceof Ivory)) setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(BOW.get()));
        if (heavy()) {
            var wall = new ItemStack(WALL.get());
            wall.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(1));
            setItemSlot(EquipmentSlot.OFFHAND,wall);
        }
        for (var slot : EquipmentSlot.values()) if (slot.getType() == EquipmentSlot.Type.HAND) setDropChance(slot,0);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
        MobSpawnType reason, SpawnGroupData data) {
        // Avoid vanilla jockeys, random armor, leader health modifiers and reinforcement rolls.
        kit();
        if(heavy() && reason==MobSpawnType.NATURAL)getPersistentData().putBoolean("santalera:wild",true);
        if (heavy() && (reason==MobSpawnType.SPAWN_EGG || reason==MobSpawnType.DISPENSER))
            getPersistentData().putBoolean("santalera:egg",true);
        if(reason==MobSpawnType.NATURAL)Patrol.wild(this);
        return data;
    }
    @Override protected boolean convertsInWater() { return false; }
    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean playerKill) {
        Salvage.drops(this,level,source);
    }
    @Override public boolean doHurtTarget(Entity target) {
        if(stunned() || guard() && hasShield() && !shieldReady() || heavy() && isPassenger() || rising() || swapping() || recovery>0 || Orders.plan(this).quiet() || target instanceof LivingEntity victim && !Orders.permittedHit(this,victim))return false;
        if(brute() || axeman() || heavy() || knife()){
            if(recovery>0 || slicing() || !(target instanceof LivingEntity v))return false;
            locked=v; recovery=interval();
            if(brute() && tickCount>=bellowAfter){
                playSound(ROAR.get(),.82f,.74f+random.nextFloat()*.08f);
                bellowAfter=tickCount+95+random.nextInt(45);
            }
            act(Action.CHOP);
            return true;
        }
        recovery=interval();
        if (!guard()) return super.doHurtTarget(target);
        act(Action.BASH);
        bashing = true;
        try {
            boolean hit = target.hurt(damageSources().mobAttack(this), 2);
            if (hit && target instanceof LivingEntity victim) {
                victim.knockback(.95,getX()-victim.getX(),getZ()-victim.getZ());
                playSound(SoundEvents.SHIELD_BLOCK,1,.68F);
            }
            return hit;
        } finally { bashing = false; }
    }
    final void daylightGoals(){
        goalSelector.addGoal(1,new RestrictSunGoal(this){
            @Override public boolean canUse(){return super.canUse() && isSunSensitive() && !Orders.plan(Soldier.this).active();}
        });
        goalSelector.addGoal(1,new Shelter(this));
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        daylightGoals();
        goalSelector.addGoal(1,new Goal(){
            {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
            @Override public boolean canUse(){return Formation.searching(Soldier.this);}
        });
        if (gunner()) goalSelector.addGoal(2,new FireFromCover());
        else {
            goalSelector.addGoal(2,new HoldRank());
            if (guard()) goalSelector.addGoal(2,new Intercept());
            goalSelector.addGoal(3,new MeleeAttackGoal(this,1,true){
                @Override protected void checkAndPerformAttack(LivingEntity target){
                    if(!isWithinMeleeAttackRange(target))finishApproach(target);
                    if(recovery==0 && !slicing() && canPerformAttack(target)){
                        swing(InteractionHand.MAIN_HAND);
                        doHurtTarget(target);
                    }
                }
            });
        }
        goalSelector.addGoal(5,new Goal(){
            {setFlags(EnumSet.of(Flag.MOVE));}
            @Override public boolean canUse(){return getPersistentData().getBoolean(Watch.TOWER) && getTarget()==null;}
            @Override public void tick(){if(tickCount%10<2)returnToPost();}
        });
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.9));
        goalSelector.addGoal(7,new LookAtPlayerGoal(this,Player.class,10));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
        targetSelector.addGoal(1,new HurtByTargetGoal(this,Soldier.class).setAlertOthers());
        targetSelector.addGoal(2,new Scout<>(Player.class,true));
        targetSelector.addGoal(3,new Scout<>(AbstractVillager.class,false));
        targetSelector.addGoal(4,new Scout<>(IronGolem.class,true));
    }
    // The vanilla target predicate captures FOLLOW_RANGE during construction, before enlistment.
    private final class Scout<T extends LivingEntity> extends NearestAttackableTargetGoal<T>{
        Scout(Class<T> type,boolean sight){super(Soldier.this,type,sight);}
        @Override protected void findTarget(){
            targetConditions.range(getFollowDistance());
            super.findTarget();
        }
    }
    private void returnToPost(){
        var post=net.minecraft.core.BlockPos.of(getPersistentData().getLong(Watch.HOME));
        // A path ending one block early can leave the muzzle behind the merlon.
        var nav=getNavigation();
        if (position().distanceToSqr(Vec3.atBottomCenterOf(post))<.16) nav.stop();
        else if (nav.isDone() || !post.equals(nav.getTargetPos())) nav.moveTo(nav.createPath(post,0),1.0);
    }
    private Soldier ally(boolean findGuard) {
        return level().getEntitiesOfClass(Soldier.class,getBoundingBox().inflate(12,4,12),
                s -> s != this && s.isAlive() && comrade(s) && (findGuard ? s.guard() : !s.guard()))
            .stream().min(Comparator.comparingDouble(s -> distanceToSqr(s) + (s.gunner() ? 0 : 25))).orElse(null);
    }
    // The vanilla navigator accepts the last node before our attack boxes overlap.
    // Finish that short, visible step on solid ground without changing attack range.
    private void finishApproach(LivingEntity target) {
        if(!getNavigation().isDone() || isPassenger() || !onGround() || slicing() || swapping()
                || distanceToSqr(target)>12 || !hasLineOfSight(target) || Orders.fixed(this))return;
        var next=position().add(bearing(this,target).scale(.8));
        var floor=net.minecraft.core.BlockPos.containing(next.add(0,-.15,0));
        if(level().hasChunkAt(floor) && !level().getBlockState(floor).getCollisionShape(level(),floor).isEmpty())
            getMoveControl().setWantedPosition(target.getX(),target.getY(),target.getZ(),1);
    }
    private void walk(Vec3 point,double speed) {
        if (position().distanceToSqr(point) < 1) getNavigation().stop();
        else getNavigation().moveTo(point.x,point.y,point.z,speed);
    }
    private static Vec3 bearing(Entity from, Entity to) {
        return to.position().subtract(from.position()).multiply(1,0,1).normalize();
    }
    private final class Intercept extends Goal {
        Soldier friend;
        Intercept() { setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK)); }
        @Override public boolean canUse() {
            if (!shieldReady() || getTarget() == null || distanceToSqr(getTarget()) < 12) return false;
            friend = ally(false);
            return friend != null && friend.distanceToSqr(getTarget()) < 24*24;
        }
        @Override public boolean canContinueToUse() {
            return shieldReady() && friend.isAlive() && getTarget()!=null && getTarget().isAlive()
                && distanceToSqr(getTarget()) >= 12 && distanceToSqr(friend)<196;
        }
        @Override public void tick() {
            var enemy = getTarget();
            if (enemy == null) return;
            getLookControl().setLookAt(enemy,45,40);
            if (tickCount % 6 < 2) walk(friend.position().add(bearing(friend,enemy).scale(2.2)),1.15);
        }
        @Override public void stop() { getNavigation().stop(); }
    }
    // Goal ticks precede Soldier.tick's visibility cleanup. Do not let one
    // stale tick replace an uphill route with a hidden enemy's new coordinates.
    private LivingEntity visibleOrderTarget(){
        var current=getTarget();
        if(inCompany() && current!=null && (!current.isAlive() || !hasLineOfSight(current))){
            setTarget(null);
            return null;
        }
        return current;
    }
    private final class HoldRank extends Goal {

        HoldRank() { setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK)); }
        @Override public boolean canUse() { return Formation.member(Soldier.this) || Orders.plan(Soldier.this).action()==Orders.ESCORT; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            var foe=visibleOrderTarget();
            if(slicing() || swapping() || Orders.plan(Soldier.this).quiet())return;
            var station=Formation.station(Soldier.this,foe);
            int directive=Orders.plan(Soldier.this).action();
            if(directive==Orders.ESCORT && (foe==null || distanceToSqr(foe)>12)){
                var buddy=Formation.lead(Soldier.this);
                if(buddy==null || buddy==Soldier.this)buddy=ally(false);
                if(buddy!=null){
                    var mark=foe!=null?foe:buddy.getTarget();
                    if(tickCount%5==0)walk(buddy.getRootVehicle().position().add(mark==null?new Vec3(1,0,1):bearing(buddy,mark).scale(1.8)),1.1);
                    return;
                }
            }
            if(brute() && !Orders.fighting(Soldier.this) && getFirstPassenger() instanceof Soldier rider && rider.standard()>0) {
                var mark=rider.getTarget();
                if(mark!=null && mark.isAlive() && hasLineOfSight(mark)){foe=mark;setTarget(mark);}
                station=foe==null?position():foe.position();
            }
            if(foe==null || !foe.isAlive()){
                if(!Orders.fixed(Soldier.this) && !pursuit.resume(Soldier.this))Formation.patrol(Soldier.this,station);
                return;
            }
            patrolUntil=0;

            if (foe!=null && foe.isAlive()) {
                turn(foe);
                double d=distanceToSqr(foe);
                if (d<(knife()?6.25:brute()?10.56:axeman()?4:3.2) && getSensing().hasLineOfSight(foe)) {
                    pursuit.clear();getNavigation().stop();
                    if(recovery==0) {
                        swing(InteractionHand.MAIN_HAND);
                        doHurtTarget(foe);

                    }
                    return;
                }
                if(Orders.fixed(Soldier.this)){getNavigation().stop();return;}
                if(d<12)finishApproach(foe);
                station=brute() && getFirstPassenger() instanceof Soldier rider && rider.pressing(foe) || directive==Orders.BLADE || Orders.free(Soldier.this) || Orders.plan(Soldier.this).duel()!=null
                    || directive==Orders.ADVANCE && !escort ? foe.position():Formation.meleePost(Soldier.this,foe,station);
            }
            double speed=guard()?1.12:axeman()?1:.85;
            if(inCompany() && station.equals(foe.position()))pursuit.approach(Soldier.this,foe,speed);
            else {
                pursuit.clear();
                if(tickCount%5==0)walk(station,speed);
            }
        }
    }
    private final class FireFromCover extends Goal {
        int aim,blind,flank=1,steady,loadTime,remainder;
        private void reloadBow(){
            aim=4+random.nextInt(20);
            loadTime=Arms.LOAD;
            if(heavy()){
                // Quarter-tick carry keeps the long-run cadence exact without changing aim or recoil.
                int extra=loadTime+aim+6+remainder;
                loadTime+=extra/4+random.nextInt(7)-3;
                remainder=extra%4;
            }else loadTime+=random.nextInt(5)-2;
            entityData.set(RELOAD,loadTime);
            act(Action.LOAD);
        }
        Soldier cover;
        private boolean clear(Vec3 direction) {
            var mob=Soldier.this;
            for(int i=1;i<=3;i++){
                var part=direction.scale(i*.5);
                var ground=net.minecraft.core.BlockPos.containing(position().add(part).add(0,-.15,0));
                if(!level().hasChunkAt(ground) || level().getBlockState(ground).getCollisionShape(level(),ground).isEmpty()
                    || !level().noCollision(mob,getBoundingBox().move(part)))return false;
            }
            return true;
        }
        private Vec3 retreat(LivingEntity foe){
            Vec3 back=bearing(foe,Soldier.this);
            if(back.lengthSqr()<.1)return null;
            for(float angle:new float[]{0,.78F*flank,-.78F*flank}){
                var dir=back.yRot(angle);
                if(clear(dir))return position().add(dir.scale(2.25));
            }
            return null;
        }
        private void stepTo(Vec3 spot){
            skirmishing=true;
            getNavigation().stop();
            getMoveControl().setWantedPosition(spot.x,spot.y,spot.z,.82);
        }
        private Soldier screen(LivingEntity foe){
            var me=Soldier.this;
            return level().getEntitiesOfClass(Soldier.class,getBoundingBox().inflate(16,4,16),
                s->s!=me && s.isAlive() && !s.gunner() && !s.isPassenger() && comrade(s)
                    && s.distanceToSqr(foe)<me.distanceToSqr(foe)+9 && hasLineOfSight(s))
                .stream().min(Comparator.comparingDouble(s->me.distanceToSqr(s)+(s.hasShield()?0:9))).orElse(null);
        }
        // Advance to the protected side of the front, never use the enemy's feet as a firing post.
        private Vec3 firingStep(LivingEntity foe,boolean seen,boolean far,double d){
            if(cover==null || !cover.isAlive() || !comrade(cover) || tickCount%10==0)cover=screen(foe);
            if(d<49){var back=retreat(foe);if(back!=null)return back;}
            var f=bearing(Soldier.this,foe);
            if(!seen || pressing(foe) || blockedUntil>tickCount){
                if(tickCount%30==0)flank=-flank;
                for(int sign:new int[]{flank,-flank}){
                    var side=new Vec3(-f.z*sign,0,f.x*sign);
                    if(clear(side))return position().add(side.scale(2));
                }
            }
            if(cover!=null && distanceToSqr(cover)<256){
                var axis=bearing(cover,foe);
                var place=cover.position().subtract(axis.scale(2.6));
                if(inCompany()){
                    double lane=Mth.clamp(getPersistentData().getFloat("Side")-cover.getPersistentData().getFloat("Side"),-2,2);
                    place=March.spread(Soldier.this,place.add(-axis.z*lane,0,axis.x*lane));
                }
                if(position().distanceToSqr(place)>3.24 && (far || d>64 || d<cover.distanceToSqr(foe)))return place;
                if(far)return position();
            }
            return far?March.spread(Soldier.this,position().add(f.scale(Math.min(6,Math.sqrt(d)-10)))):null;
        }
        int blockedUntil;
        FireFromCover() { setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK)); }
        @Override public boolean canUse() { return Formation.member(Soldier.this) || Orders.plan(Soldier.this).action()==Orders.SHOOT || heavy() && Orders.plan(Soldier.this).action()==Orders.BLADE || getTarget()!=null && getTarget().isAlive(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        private void drawBow(){
            if(!getMainHandItem().is(BOW.get()))setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(BOW.get()));
            act(Action.DRAW);
        }
        private void lower() {
            if (slicing() || swapping() || action()==Action.IDLE || action()==Action.STOW) return;
            getMainHandItem().set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY);
            setAggressive(false);
            act(heavy()?Action.STOW:Action.IDLE);
        }
        @Override public void stop() { lower(); getNavigation().stop(); }
        @Override public void tick() {
            var foe=visibleOrderTarget();
            boolean squad=Formation.member(Soldier.this);
            var slot=squad ? Formation.station(Soldier.this,foe) : position();
            if(slicing() || swapping() || Orders.plan(Soldier.this).quiet())return;
            int directive=Orders.plan(Soldier.this).action();
            boolean fixed=Orders.fixed(Soldier.this);
            if(dry() && isPassenger()){lower();return;}
            if((heavy() || pursuit.investigating()) && !isPassenger() && !fixed && foe==null){
                if(pursuit.investigating())lower();
                if(pursuit.resume(Soldier.this))return;
            }
            if (heavy() && !isPassenger() && (dry() || useBlade(foe) || directive==Orders.BLADE)){
                if(action()!=Action.IDLE && !getMainHandItem().is(SABER.get())){
                    lower();halt();return;
                }
                if(!getMainHandItem().is(SABER.get())){
                    setItemSlot(EquipmentSlot.MAINHAND,prop(SABER.get()));
                    act(Action.IDLE);
                }
                if(foe==null || !foe.isAlive()){getNavigation().stop();return;}
                turn(foe);
                if(circle(foe))return;
                if(distanceToSqr(foe)<2.85*2.85 && getSensing().hasLineOfSight(foe)){
                    getNavigation().stop();
                    doHurtTarget(foe);
                }else if(!fixed){
                    if(squad)pursuit.approach(Soldier.this,foe,1);else getNavigation().moveTo(foe,1);
                    finishApproach(foe);
                }
                return;
            }
            pursuit.clear();
            skirmishing=false;
            if(!heavy()){
                boolean active=foe!=null && foe.isAlive();
                double gap=active?distanceToSqr(foe):Double.MAX_VALUE;
                boolean foot=active && !fixed && !isPassenger() && !getPersistentData().getBoolean(Watch.TOWER);
                Vec3 step=foot && gap<49 ? retreat(foe):null;
                boolean desperate=foot && gap<=6.25 && hasLineOfSight(foe) && (gap<=1.44 || step==null);
                boolean fight=foot && (knife()?gap<20.25:desperate);
                if(fight!=knife()){changeWeapon(fight);return;}
                if(fight){
                    turn(foe);
                    if(gap<=6.25 && getSensing().hasLineOfSight(foe)){
                        getNavigation().stop();
                        if(recovery==0)doHurtTarget(foe);
                        else if(step!=null && gap>1.44)stepTo(step);
                    }else if(step!=null)stepTo(step);
                    else if(tickCount%5==0)getNavigation().moveTo(foe,1);
                    return;
                }
            }
            if(heavy() && !shattered() && getMainHandItem().is(SABER.get()))setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(BOW.get()));
            if (action()==Action.STOW) { halt(); return; }
            if (foe==null || !foe.isAlive()) {
                if(directive==Orders.SHOOT){
                    halt();
                    if(action()==Action.IDLE){if(heavy())drawBow();else reloadBow();}
                    if(action()==Action.DRAW && elapsed()>=16)reloadBow();
                    if(action()==Action.LOAD && elapsed()>=loadTime){
                        getMainHandItem().set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(new ItemStack(heavy()?Items.ARROW:ARROW.get())));
                        act(Action.READY);
                    }
                    if(action()==Action.RECOIL && elapsed()>=6)reloadBow();
                    return;
                }
                lower();
                if(!fixed && squad && action()==Action.IDLE)Formation.patrol(Soldier.this,slot);
                return;
            }
            patrolUntil=0;
            double d=distanceToSqr(foe);
            boolean seen=getSensing().hasLineOfSight(foe);
            blind=seen ? 0 : blind+1;
            boolean leader=!isPassenger() && squad && Formation.leader(Soldier.this);
            int reach=squad?RANGE:18;
            boolean far=d>reach*reach;
            boolean marching=leader && far && action()==Action.IDLE;
            boolean regroup=!fixed && !Orders.fighting(Soldier.this) && !isPassenger() && squad && !leader && position().subtract(slot).horizontalDistanceSqr()>36;
            if ((squad ? far || !seen : d>20*20 || blind>15) || marching) lower();
            if(fixed && (far || !seen)){getNavigation().stop();return;}
            boolean tower=getPersistentData().getBoolean(Watch.TOWER) && !Orders.plan(Soldier.this).active();
            if(tower && (!seen || d>18*18 || blockPosition().getY()<net.minecraft.core.BlockPos.of(getPersistentData().getLong(Watch.HOME)).getY())){
                lower();if(tickCount%10==0)returnToPost();return;
            }
            Vec3 step=null;
            if(!heavy() && !tower && !fixed && !isPassenger()){
                step=firingStep(foe,seen,far,d);
                if(far || !seen){
                    lower();
                    if(tickCount%5==0){
                        if(step!=null)walk(step,.92);
                        else if(squad)walk(slot,.92);
                        else if(d>64)getNavigation().moveTo(foe,.8);
                    }
                    return;
                }
                if(step!=null && (action()!=Action.READY || elapsed()<aim || blockedUntil>tickCount)){
                    if(d<49 || blockedUntil>tickCount)stepTo(step);
                    else {skirmishing=true;if(tickCount%5==0)walk(step,.9);}
                }
            }
            if (action()==Action.IDLE) {
                if (delay>0) { delay--; return; }
                if(!isPassenger() && !fixed && far && (Orders.fighting(Soldier.this) || directive==Orders.ADVANCE || leader)){
                    if(tickCount%6==0){
                        if(squad && !leader)walk(March.advance(Soldier.this,foe.position(),12),1);
                        else getNavigation().moveTo(foe,1);
                    }
                    return;
                }
                if (!isPassenger() && squad && !leader && (far || !seen || regroup && d>16*16)) {
                    if(tickCount%5==0){if(position().distanceToSqr(slot)<2 && !seen)getNavigation().moveTo(foe,.8);else walk(slot,1);}
                    return;
                }
                if(isPassenger() && (far || !seen))return;
                if (marching || far || !seen) {
                    if (tickCount%6==0) getNavigation().moveTo(foe,leader?.76:1);
                    return;
                }
                steady=0;
                setAggressive(true);
                if(heavy())drawBow();else reloadBow();
            }
            if(!skirmishing)halt();
            turn(foe);
            steady=seen && aligned(foe) && (onGround() || isPassenger())?steady+1:0;
            switch(action()) {
                case DRAW -> { if(elapsed()>=16) reloadBow(); }
                case LOAD -> {
                    if(elapsed()==1) playSound(SoundEvents.CROSSBOW_LOADING_START.value(),.8F,.85F);
                    if(elapsed()>=loadTime) {
                        var ammo=new ItemStack(heavy()?Items.ARROW:ARROW.get());
                        getMainHandItem().set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(ammo));
                        playSound(SoundEvents.CROSSBOW_LOADING_END.value(),.8F,.85F);
                        act(Action.READY);
                    }
                }
                case READY -> {
                    if (elapsed()>=aim && steady>=4 && getDeltaMovement().horizontalDistanceSqr()<.001) {
                        if(!hasLineOfSight(foe) || !fire(foe)){blockedUntil=tickCount+10;return;}
                        act(Action.RECOIL);
                    }
                }
                case RECOIL -> {
                    if(elapsed()>=6) {
                        if (regroup && d>16*16) lower();
                        else if (leader && far) lower();
                        else if (!fixed && !tower && !heavy() && !squad && cover==null) {
                            lower();
                            var f=bearing(Soldier.this,foe);
                            walk(position().add(-f.z*flank*2,0,f.x*flank*2),.85);
                            flank=-flank;
                            delay=11;
                        } else reloadBow();
                    }
                }
                default -> {}
            }
        }
        private int delay;
        private boolean fire(LivingEntity foe) {
            var bow=getMainHandItem();
            AbstractArrow bolt=heavy() ? new Arrow(level(),Soldier.this,new ItemStack(Items.ARROW),bow){
                @Override protected boolean canHitEntity(Entity v){
                    if(getOwner() instanceof Soldier shooter && v instanceof Soldier ally && shooter.comrade(ally))return false;
                    return super.canHitEntity(v);
                }
            } : new CarrionBolt(level(),Soldier.this,new ItemStack(ARROW.get()),bow);
            bolt.pickup=AbstractArrow.Pickup.DISALLOWED;
            Arms.tune(bolt,8,heavy()?0:60);
            Vec3 forward=bearing(Soldier.this,foe);
            double reach=Math.min(.82,position().subtract(foe.position()).horizontalDistance()*.45);
            Vec3 muzzle=position().add(forward.scale(reach)).add(0,heavy() && hasShield() && !isPassenger()?1.21:getEyeHeight()-.03,0);
            Vec3 aimAt=foe.position().add(0,foe.getBbHeight()*.63,0);
            if(level().clip(new ClipContext(getEyePosition(),muzzle,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,Soldier.this))
                    .getType()!=net.minecraft.world.phys.HitResult.Type.MISS) return false;
            bolt.setPos(muzzle);
            Vec3 diff=aimAt.subtract(muzzle);
            double distance=diff.horizontalDistance();
            if(Formation.member(Soldier.this)){
                if(!Ballistics.launch(Soldier.this,foe,bolt,diff))return false;
            }else bolt.shoot(diff.x,diff.y+.0046*distance*distance,diff.z,2.5F,1.9F);
            if(dry() || !level().addFreshEntity(bolt))return false;
            if(heavy())getPersistentData().putInt(FIRED,getPersistentData().getInt(FIRED)+1);
            playSound(SoundEvents.CROSSBOW_SHOOT,1,.88F+random.nextFloat()*.2F);
            bow.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY);
            return true;
        }
    }
}
