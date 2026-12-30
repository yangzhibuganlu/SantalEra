package dev.santalera;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import static dev.santalera.SantalEra.*;
import static dev.santalera.Soldier.Action.*;

/** Reuse the squad, orders, emergence and standard protocol, with independent tactics and equipment. */
final class Ivory extends Soldier {
    private static final EntityDataAccessor<Boolean> ENGAGED=SynchedEntityData.defineId(Ivory.class,EntityDataSerializers.BOOLEAN);
    private float raised,oldRaised;
    float armsUp(float pt){return Mth.lerp(pt,oldRaised,raised);}
    static final EntityDataAccessor<Integer> STANCE=SynchedEntityData.defineId(Ivory.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Float> PITCH=SynchedEntityData.defineId(Ivory.class,EntityDataSerializers.FLOAT);
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(ENGAGED,false);b.define(DIAGONAL,false);b.define(STANCE,0);b.define(PITCH,0F);
    }
    Ivory(EntityType<? extends Zombie> type,Level level){
        super(type,level);refreshRange();
        if(!horse())setItemSlot(EquipmentSlot.MAINHAND,prop((bow()?BoneGear.LONGBOW.get():gun()?BoneGear.GUN.get():
            knight()?BoneGear.SWORD.get():BoneGear.DAGGER.get())));
        if(knight())equipKnight();
        for(var slot:EquipmentSlot.values())setDropChance(slot,0);
    }
    // Only these four issued stacks supply defense. Preserve the old NPC total, not the player set bonus.
    static int plateDefense(EquipmentSlot slot){
        return switch(slot){case HEAD->2;case CHEST->6;case LEGS->5;case FEET->3;default->0;};
    }
    static int fullDefense(){
        return BoneGear.ARMOR.stream().mapToInt(p->plateDefense(p.get().getEquipmentSlot())).sum();
    }
    private void equipKnight(){
        for(var piece:BoneGear.ARMOR){
            var slot=piece.get().getEquipmentSlot();
            var stack=prop(piece.get());
            int armor=plateDefense(slot);
            stack.set(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.builder().add(Attributes.ARMOR,
                new AttributeModifier(id("issued_"+slot.getName()),armor,AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(slot)).build());
            setItemSlot(slot,stack);
        }
        getPersistentData().putBoolean("santalera:issued",true);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag){
        super.readAdditionalSaveData(tag);
        if(knight() && !getPersistentData().getBoolean("santalera:issued")){
            getAttribute(Attributes.ARMOR).setBaseValue(0);
            equipKnight();
        }
    }
    boolean horse(){return getType()==STEED.get();}
    boolean saddleAligned(){return knight() || bow() && getMainHandItem().is(BoneGear.DAGGER.get());}
    boolean knight(){return getType()==KNIGHT.get();}
    boolean gun(){return getType()==MUSKET.get();}
    boolean bow(){return getType()==LONGBOWMAN.get();}
    @Override boolean gunner(){return gun() || bow();}
    @Override int searchRange(){return bow()?88:gun()?64:Formation.member(this)?72:44;}
    @Override boolean comrade(Soldier v){return isPassengerOfSameVehicle(v) || !Orders.permittedHit(this,v);}
    @Override protected SoundEvent getAmbientSound(){return horse()?SoundEvents.SKELETON_HORSE_AMBIENT:SoundEvents.SKELETON_AMBIENT;}
    @Override protected SoundEvent getHurtSound(DamageSource s){return horse()?SoundEvents.SKELETON_HORSE_HURT:SoundEvents.SKELETON_HURT;}
    @Override protected SoundEvent getDeathSound(){return horse()?SoundEvents.SKELETON_HORSE_DEATH:SoundEvents.SKELETON_DEATH;}
    @Override protected SoundEvent getStepSound(){return horse()?SoundEvents.HORSE_STEP:SoundEvents.SKELETON_STEP;}
    @Override public boolean killedEntity(ServerLevel l,LivingEntity other){return true;}
    @Override protected void dropCustomDeathLoot(ServerLevel l,DamageSource src,boolean player){
        Salvage.bone(this,l,src);
        int n=random.nextInt(3);
        if(n!=0)spawnAtLocation(new ItemStack(Items.BONE,n));
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor l,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData data){
        if(horse() && reason==MobSpawnType.NATURAL && !isVehicle()){
            Soldier rider=(random.nextBoolean()?KNIGHT:LONGBOWMAN).get().create(level());
            if(rider==null || !rider.startRiding(this,true))setSpawnCancelled(true);
            else {rider.moveTo(getX(),getY()+1.45,getZ(),getYRot(),0);positionRider(rider);}
        }
        if(reason==MobSpawnType.NATURAL)Patrol.wild(this);
        return data;
    }
    @Override public boolean canAddPassenger(Entity e){return horse() && !isVehicle() && e instanceof Ivory i && (i.knight() || i.bow());}
    @Override public LivingEntity getControllingPassenger(){return null;} // rider issues navigation to the horse explicitly
    @Override public Vec3 getPassengerRidingPosition(Entity rider){return position().add(0,1.45,0);}
    @Override public Vec3 getVehicleAttachmentPoint(Entity mount){return Vec3.ZERO;}
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand){return InteractionResult.PASS;}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        daylightGoals();
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.72){
            @Override public boolean canUse(){return !isPassenger() && !isVehicle() && !Formation.member(Ivory.this)
                && getTarget()==null && action()==IDLE && super.canUse();}
        });
    }
    @Override public void setTarget(LivingEntity v){
        if(v==null || !isVehicle() && distanceToSqr(v)<=searchRange()*searchRange() && hasLineOfSight(v))super.setTarget(v);
    }
    @Override void cancelOrder(){seen=null;strike=null;rotating=false;entityData.set(STANCE,0);if(!rising())act(IDLE);}
    @Override public boolean doHurtTarget(Entity e){return false;} // only the committed contact frame deals damage
    Volley.Mark seen;
    private static final EntityDataAccessor<Boolean> DIAGONAL=SynchedEntityData.defineId(Ivory.class,EntityDataSerializers.BOOLEAN);
    boolean diagonal(){return entityData.get(DIAGONAL);}
    private LivingEntity strike;
    
    private int next,slashed,detour,until;
    private Vec3 turnPoint,retreatFrom;
    @Override public void travel(Vec3 input){
        if(!level().isClientSide() && (rising() || !isPassenger() && (slicing() && knight() || tickCount>=detour && tickCount>=scatterUntil && (action()==LOB || action()==VOLLEY)))){
            getNavigation().stop();setZza(0);setXxa(0);super.travel(Vec3.ZERO);
        }else super.travel(input);
    }
    int company(){return Formation.member(this)?getPersistentData().getInt("Company"):0;}
    float depth(){return getPersistentData().getFloat("Forward");}
    @Override public EntityDimensions getDefaultDimensions(Pose pose){
        if(gun() && stance()>0 || bow() && stance()==2){
            float h=stance()==2?1.49F:1.76F;
            return EntityDimensions.scalable(.6F,h).withEyeHeight(h-.24F);
        }
        return super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(STANCE.equals(key))refreshDimensions();
    }
    private float previousCrouch,crouch,oldPitch,aimPitch;
    @Override public void tick(){
        super.tick();
        if(gun()){
            if(level().isClientSide()){
                oldRaised=raised;
                raised=Mth.approach(raised,entityData.get(ENGAGED)?1:0,.16f);
            }else entityData.set(ENGAGED,getTarget()!=null || action()==PRIME || slicing() || action()==RECOIL);
        }
        if(horse() && isVehicle() && !level().isClientSide()){
            var movement=getDeltaMovement();
            float heading=movement.horizontalDistanceSqr()>.0025?(float)Math.toDegrees(Math.atan2(-movement.x,movement.z)):yBodyRot;
            yBodyRot=Mth.approachDegrees(yBodyRotO,heading,12);
            yHeadRot=Mth.approachDegrees(yHeadRotO,yBodyRot,9);
            if(getFirstPassenger() instanceof Ivory rider && rider.saddleAligned()){
                yHeadRot=yBodyRot;rider.alignTo(this);
            }
        }
        if(saddleAligned() && getVehicle() instanceof Ivory mount)alignTo(mount);
        if(level().isClientSide()){
            previousCrouch=crouch;
            oldPitch=aimPitch;
            aimPitch=Mth.approach(aimPitch,action()==IDLE?0:pitch(),.15f);
            float target=stance()==2 || action()==LOB?1:stance()==1?.42f:0;
            if(getDeltaMovement().horizontalDistanceSqr()>.003 && gun())target=0;
            crouch=Mth.approach(crouch,target,.14f);
        }
    }
    float aimAngle(float partial){return Mth.lerp(partial,oldPitch,aimPitch);}
    float crouchAmount(float partial){return Mth.lerp(partial,previousCrouch,crouch);}
    int stance(){return entityData.get(STANCE);}
    float pitch(){return entityData.get(PITCH);}
    double muzzle(boolean high){return isPassenger()?.82:high?1.09:gun()?(stance()==2?1.09:stance()==1?1.52:1.53):company()==12?1.83:1.59;}
    @Override protected void updateWalkAnimation(float distance){
        // Vanilla walk phase follows displacement. Let a charging steed lengthen its stride.
        // Integrate actual displacement for foot phase, not a smoothed velocity.
        // Stride amplitude is eased separately in the steed renderer.
        float pace=Math.min(distance*(horse()?4.35f:4f),horse()?1.48f:1f);
        walkAnimation.update(isPassenger()?0:pace,horse()?1f:.38f);
        oldStride=stride;
        stride+=.46f*(Math.min(1f,(float)Math.sqrt(pace*1.6f))-stride);
    }
    private float stride,oldStride;
    float stride(float pt){
        return Mth.lerp(pt,oldStride,stride);
    }
    // Prefer intercepting a close attacker to gambling a loaded shot on a distant archer.
    double priority(LivingEntity target){
        double d=distanceToSqr(target);
        if(isPassenger() && Formation.member(this)){
            var chief=Formation.lead(this);
            if(chief!=null){
                double lane=target.position().subtract(chief.position()).dot(Formation.offset(chief.getPersistentData().getFloat("Heading"),1,0));
                double diff=lane-getPersistentData().getFloat("Side");
                d+=Math.min(150,diff*diff*2.5);
                d+=occupied.getOrDefault(target.getUUID(),0)*130;
            }
        }
        if(gun() && d<18*18 && !(target instanceof Soldier m && m.gunner())
                && !target.getMainHandItem().is(Items.BOW) && !target.getMainHandItem().is(Items.CROSSBOW))d*=.64;
        return d;
    }
    private final Map<UUID,Integer> occupied=new HashMap<>();
    void survey(){
        occupied.clear();
        if(!isPassenger() || !Formation.member(this))return;
        for(var peer:level().getEntitiesOfClass(Ivory.class,getBoundingBox().inflate(48),
            p->p!=this && p.isPassenger() && p.getTarget()!=null && Formation.same(this,p)))
            occupied.merge(peer.getTarget().getUUID(),1,Integer::sum);
    }
    private LivingEntity find(){
        var plan=Orders.plan(this);
        LivingEntity v=getTarget();
        if(v!=null && (!Orders.visible(this,v,plan,searchRange()) || v.isRemoved())){setTarget(null);v=null;}
        if(!Orders.fighting(this) && !(isPassenger() && v!=null && (slicing() || getVehicle() instanceof Ivory h && h.action()!=IDLE)) && (tickCount==1 || (tickCount+getId())%(v==null?8:24)==0)){
            survey();
            var best=Focus.scan(this,v);
            if(best!=null && best!=v)setTarget(best);
        }
        return getTarget();
    }
    private void alignTo(Ivory mount){
        setYRot(mount.yBodyRot);yHeadRot=yBodyRot=mount.yBodyRot;
    }
    private void face(Vec3 point){
        if(saddleAligned() && getVehicle() instanceof Ivory mount){
            if(mount.action()==IDLE && mount.until!=0)mount.face(point);
            alignTo(mount);return;
        }
        var d=point.subtract(position());
        float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        float rot=Mth.approachDegrees(horse()?yBodyRotO:getYRot(),yaw,horse()?12:20);
        setYRot(rot);yBodyRot=rot;yHeadRot=rot;
    }
    // Route for the rider's head as well as the horse, without changing either hitbox.
    @Override protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(net.minecraft.world.level.Level level){
        if(!horse())return super.createNavigation(level);
        return new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(this,level){
            @Override protected net.minecraft.world.level.pathfinder.PathFinder createPathFinder(int limit){
                nodeEvaluator=new net.minecraft.world.level.pathfinder.WalkNodeEvaluator(){
                    @Override public void prepare(net.minecraft.world.level.PathNavigationRegion region,Mob mount){
                        super.prepare(region,mount);
                        if(mount.isVehicle())entityHeight=4;
                    }
                };
                nodeEvaluator.setCanPassDoors(true);
                return new net.minecraft.world.level.pathfinder.PathFinder(nodeEvaluator,limit);
            }
        };
    }
    // Keep a continuous walking order on flat ground. Leave steps, gaps and obstacles to pathfinding.
    private double marchSpeed;
    boolean followStep(Vec3 goal,double pace,double distance){
        if(distance>4 || !onGround() || horizontalCollision || Math.abs(goal.y-getY())>.4 || Orders.fixed(this)
            || !level().hasChunkAt(BlockPos.containing(goal)))return false;
        if(distance<.28){getNavigation().stop();return true;}
        var delta=goal.subtract(position()).multiply(1,0,1);
        var corridor=getBoundingBox().expandTowards(delta);
        if(isVehicle())corridor=corridor.expandTowards(0,1.85,0);
        if(!level().noCollision(this,corridor))return false;
        for(int k=1;k<=4;k++){
            var floor=BlockPos.containing(position().add(delta.scale(k*.25))).below();
            if(!level().getBlockState(floor).isFaceSturdy(level(),floor,net.minecraft.core.Direction.UP))return false;
        }
        var nav=getNavigation();
        if(!nav.isDone())nav.stop();
        // On stone, AI movement input and acceleration both scale with the requested speed.
        // The leader's horizontal delta is post-friction. Convert it back to a walking command.
        double target=Math.max(.012,pace/.546+.07*(distance-.82));
        double ratio=Math.sqrt(target*.46)/Math.max(.05,getAttributeValue(Attributes.MOVEMENT_SPEED));
        double desired=Mth.clamp(ratio,.18,1.12);
        marchSpeed=marchSpeed==0?desired:marchSpeed+(desired-marchSpeed)*(horse()?.22:.36);
        getMoveControl().setWantedPosition(goal.x,getY(),goal.z,marchSpeed);
        return true;
    }
    void walkTo(Vec3 point,double speed){
        if(Orders.fixed(this) || isPassenger() || !level().hasChunkAt(BlockPos.containing(point)))return;
        var d=point.subtract(position()).horizontalDistanceSqr();
        // Resolve offset slots against local terrain instead of routing to air or into a hillside.
        var foot=BlockPos.containing(point);
        for(int dy:new int[]{0,1,-1,2,-2,3,-3}){
            var cell=foot.above(dy);
            if(level().getBlockState(cell.below()).isFaceSturdy(level(),cell.below(),net.minecraft.core.Direction.UP)
                    && level().getBlockState(cell).getCollisionShape(level(),cell).isEmpty()){
                point=new Vec3(point.x,cell.getY(),point.z);break;
            }
        }
        if(horizontalCollision && onGround() && d>1 && getDeltaMovement().horizontalDistanceSqr()<.008){
            routeAt=0;
            if(level().noCollision(this,getBoundingBox().move(0,1,0)))getJumpControl().jump();
        }
        if(d<(gun() && rotating?.25:.72) && Math.abs(point.y-getY())<1.3){getNavigation().stop();return;}
        if(tickCount<routeAt && !getNavigation().isDone())return;
        routeAt=tickCount+(horse()?5:6);
        // The coordinate overload can stop a block short. Require the actual
        // destination cell for lane changes, patrol offsets and the final melee approach.
        var nav=getNavigation();
        if(rotating && gun() || !gunner() && d<25 || getTarget()==null && Formation.member(this))nav.moveTo(nav.createPath(BlockPos.containing(point),0),speed);
        else nav.moveTo(point.x,point.y,point.z,speed);
    }
    private int routeAt;
    private long lineStart=-1,lastContact=-100;
    private Vec3 lineBase;
    private float lineHeading;
    private int laneTime,freeUntil,obstructed;
    private boolean inFront;
    private boolean rotating;
    // Share a firing line, not the constantly moving saddle of the standard bearer.
    private void line(Vec3 at){
        rotating=false;
        if(!gun() || company()!=12 || !(Formation.lead(this) instanceof Ivory chief))return;
        long now=level().getGameTime();
        if(chief.lineBase==null || now-chief.lastContact>40 || chief.getRootVehicle().distanceToSqr(chief.lineBase)>24*24){
            chief.lineBase=chief.guardPoint();
            chief.lineHeading=chief.getPersistentData().getFloat("Heading");
            chief.lineStart=now;
        }
        chief.lastContact=now;
        if(distanceToSqr(at)<10*10 || Formation.pressed(this))freeUntil=tickCount+42;
        if(tickCount<freeUntil || Orders.fixed(this))return;
        // Reorient if the engagement has moved to another side of the formation.
        Vec3 bearing=at.subtract(chief.lineBase);
        float aim=(float)Math.toDegrees(Math.atan2(-bearing.x,bearing.z));
        if(Math.abs(Mth.wrapDegrees(aim-chief.lineHeading))>38)chief.lineHeading=aim;
        rotating=true;
        int age=(int)(now-chief.lineStart);
        int rank=Mth.clamp(Math.round((6.6f-depth())/2.2f),0,2);
        laneTime=age-LOAD-40*rank;
        int phase=Math.floorMod(laneTime,120);
        boolean front=laneTime<0?(rank==0 || laneTime>=-28):phase<13 || phase>=92;
        float x=getPersistentData().getFloat("Side");
        // Separate outbound and returning files. Hold at the back until the next rank advances.
        float z=front?6.8f:phase<52?2.2f:4.4f;
        if(laneTime<0 && !front)z=laneTime< -52?2.2f:4.4f;
        var dest=chief.lineBase.add(Formation.offset(chief.lineHeading,x,z));
        double error=dest.subtract(position()).horizontalDistanceSqr();
        inFront=front && error<1.65;
        if(error>1.65 && ++obstructed>40){
            freeUntil=tickCount+60;obstructed=0;rotating=false;
            return;
        }
        if(error<=1.65)obstructed=0;
        if(error>.48)walkTo(dest,1.08);
        else getNavigation().stop();
        entityData.set(STANCE,error>.48?0:front?2:1);
    }
    static final int LOAD=90;
    static final String SPENT="santalera:quiver_used";
    boolean empty(){return bow() && getPersistentData().getInt(SPENT)>=20;}
    private Vec3 guard,screenCenter;
    private int scanAt;
    Vec3 guardPoint(){
        if(guard==null || position().subtract(guard).horizontalDistanceSqr()>24*24)
            guard=getRootVehicle().position();
        return guard;
    }
    boolean commander(){return company()==12 && knight() && Formation.lead(this)==this;}
    private boolean guardLine(Ivory mount,LivingEntity foe){
        Vec3 base=guardPoint();
        Ivory mover=mount==null?this:mount;
        // Guard the surviving line, not an abandoned rally point.
        if(tickCount>=scanAt || screenCenter==null){
            scanAt=tickCount+12;
            var guards=level().getEntitiesOfClass(Ivory.class,getBoundingBox().inflate(88),i->i.gun() && i.isAlive() && Formation.same(this,i));
            if(guards.isEmpty()){screenCenter=null;return false;}
            Vec3 sum=Vec3.ZERO;
            for(var gun:guards)sum=sum.add(gun.position());
            screenCenter=sum.scale(1d/guards.size());
        }
        if(screenCenter.subtract(base).horizontalDistanceSqr()>100){
            var toward=screenCenter.subtract(base).multiply(1,0,1).normalize();
            guard=base=screenCenter.subtract(toward.scale(4));lineBase=null;
        }
        // Fight intruders inside the screen. Never follow a distant target out of the patrol.
        if(foe!=null && (mover.distanceToSqr(foe)<7*7 || foe.position().subtract(screenCenter).horizontalDistanceSqr()<10*10 ||
                foe.position().subtract(base).horizontalDistanceSqr()<11*11)){
            if(mount!=null){
                mount.act(IDLE);mount.turnPoint=null;mount.until=mount.tickCount+28;
                if(mount.distanceToSqr(foe)>2.1*2.1)mount.walkTo(foe.position(),1.08);else mount.getNavigation().stop();
                mount.face(foe.position());
            }
            else if(distanceToSqr(foe)>2.65*2.65)walkTo(foe.position(),1.08);
            return false;
        }
        if(mount!=null)mount.resetRun();
        int phase=(int)(level().getGameTime()/42%4);
        float side=switch(phase){case 0->-7;case 2->7;default->0;};
        mover.walkTo(base.add(Formation.offset(getPersistentData().getFloat("Heading"),side,side==0?-2:2)),mount==null?1.06:.87);
        return true;
    }
    private int scatterUntil;
    private void scatter(Vec3 at){
        if(isPassenger() || Orders.fixed(this) || tickCount<scatterUntil)return;
        Vec3 back=position().subtract(at).multiply(1,0,1).normalize();
        if(back.lengthSqr()<.5)back=Formation.offset(getYRot(),0,-1);
        int sign=getPersistentData().getFloat("Side")<0?-1:1;
        if(getPersistentData().getFloat("Side")==0 && getId()%2==0)sign=-1;
        for(float angle:new float[]{.85f,-.85f,.35f,1.3f}){
            Vec3 goal=position().add(back.yRot(angle*sign).scale(5.5));
            var foot=BlockPos.containing(goal);
            if(!level().hasChunkAt(foot) || !level().getBlockState(foot.below()).isSolidRender(level(),foot.below()))continue;
            var path=getNavigation().createPath(BlockPos.containing(goal),0);
            if(path!=null && path.canReach() && getNavigation().moveTo(path,1.14)){
                scatterUntil=tickCount+23;detour=scatterUntil;return;
            }
        }
        scatterUntil=tickCount+8;
    }
    private boolean close;
    private boolean meleeMode(LivingEntity enemy){
        if(!gunner())return true;
        double d=enemy==null?Double.MAX_VALUE:distanceToSqr(enemy);
        boolean use=empty() || d<=(close?4.2*4.2:isPassenger()?2.75*2.75:3.15*3.15);
        if(use!=close){
            close=use;act(IDLE);rotating=false;entityData.set(STANCE,0);
            if(use)next=Math.min(next,tickCount+3);
        }
        if(bow() && getMainHandItem().is(BoneGear.DAGGER.get())!=use)
            setItemSlot(EquipmentSlot.MAINHAND,prop(use?BoneGear.DAGGER.get():BoneGear.LONGBOW.get()));
        return use;
    }
    void resetFormation(){
        rotating=false;lineBase=null;guard=null;screenCenter=null;
        routeAt=detour=freeUntil=scatterUntil=0;seen=null;
        if(!slicing())cancelOrder();
        getNavigation().stop();
    }
    void pursueFlag(Entity flag){walkTo(flag.position(),1.15);}
    void drill(){
        if(isNoAi() || !isAlive() || rising() || stunned() || Formation.searching(this))return;
        if(Orders.plan(this).quiet()){cancelOrder();return;}
        if(isVehicle())return;
        var mount=getVehicle() instanceof Ivory h?h:null;
        var target=find();
        if((gunner() || commander()) && (target==null || distanceToSqr(target)>8) && tickCount%2==0){
            var intruder=level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(commander()?9:3.2),
                t->Orders.visible(this,t,Orders.plan(this),commander()?9:3.2)).stream()
                .min(Comparator.comparingDouble(this::priority)).orElse(null);
            if(intruder!=null){setTarget(intruder);target=getTarget();}
        }
        if(target!=null)marching=false;
        var post=Formation.station(this,target);
        if(!isPassenger() && target==null && action()==IDLE && !getNavigation().isDone()){
            Vec3 step=getDeltaMovement();
            if(step.horizontalDistanceSqr()>.001)getLookControl().setLookAt(getX()+step.x*12,getEyeY(),getZ()+step.z*12);
        }
        if(target!=null && hasLineOfSight(target))seen=Volley.observe(this,target);
        if(!gunner())entityData.set(STANCE,0);
        var mark=target!=null?seen:Volley.report(this);
        if(mount!=null && (mount.rising() || Formation.searching(mount)))return;

        if(slicing()){finishStrike();return;}
        if(target!=null && (mount==null?this:mount).pursuit.investigating())(mount==null?this:mount).pursuit.clear();
        if(target==null && mark==null && inCompany() && !commander() &&
                (!gunner() || empty() || (mount==null?this:mount).pursuit.investigating())){
            var feet=mount==null?this:mount;
            if(feet.pursuit.resume(feet)){
                if(gunner() && feet.pursuit.investigating()){act(IDLE);entityData.set(STANCE,0);}
                return;
            }
        }
        if(mount!=null && knight() && company()==12 && !commander() && !Orders.fixed(this)
            && !Orders.fixed(mount) && !Orders.plan(mount).quiet() && wingGuard(mount,target,post))return;
        boolean melee=meleeMode(target);
        if(commander() && !Orders.fixed(this) && (mount==null || !Orders.fixed(mount) && !Orders.plan(mount).quiet())){
            if(guardLine(mount,target))return;
            if(screenCenter==null && mount!=null && target!=null){
                if(mount.distanceToSqr(target)<16){mount.act(IDLE);mount.until=mount.tickCount+30;mount.walkTo(target.position(),1.05);}
                else mount.cavalry(this,target);
            }
        }else if(mount!=null && !Orders.fixed(this) && !Orders.plan(mount).quiet() && !Orders.fixed(mount)){
            if(target==null){
                mount.resetRun();
                // A low branch can hide a target from the higher rider alone. Navigate
                // around the obstruction using the mount's sight, never strike through it.
                if(knight() && !commander() && tickCount%8==0){
                    var spotted=level().getEntitiesOfClass(LivingEntity.class,mount.getBoundingBox().inflate(32),
                        v->mount.distanceToSqr(v)<32*32 && Orders.eligible(this,v,Orders.plan(this)) && mount.hasLineOfSight(v))
                        .stream().min(Comparator.comparingDouble(this::priority)).orElse(null);
                    if(spotted!=null){
                        mount.walkTo(spotted.position(),1.04);return;
                    }
                }
                if(Formation.member(this))Formation.patrol(mount,post);
                else if(mount.getNavigation().isDone() && tickCount%100==0){
                    var p=net.minecraft.world.entity.ai.util.LandRandomPos.getPos(mount,9,3);
                    if(p!=null)mount.walkTo(p,.6);
                }
            }else if(bow() && !empty())mount.skirmish(this,target);
            else mount.cavalry(this,target);
        }
        if(gunner() && !melee && mark!=null){
            if(target!=null && distanceToSqr(mark.point())<100 && !(gun() && action()==PRIME && elapsed()>loadTicks()-14))scatter(mark.point());
            shoot(mark);return;
        }
        if(gunner() && melee && target!=null && !empty() && mount==null){
            if(distanceToSqr(target)>3.15*3.15 || tickCount<next && action()==IDLE && next-tickCount<10){
                scatter(target.position());
                if(getNavigation().isDone() && distanceToSqr(target)>3.15*3.15)close=false;
                if(distanceToSqr(target)>3.15*3.15)return;
            }else{
                getNavigation().stop();
                scatterUntil=detour=0;
            }
        }
        if(target==null){
            rotating=false;entityData.set(STANCE,0);
            if(action()!=IDLE){act(IDLE);}
            if(horse())resetRun();
            if(!isPassenger() && Formation.member(this))Formation.patrol(this,post);
            return;
        }
        if(horse()){cavalry(null,target);return;}
        if(isPassenger() || distanceToSqr(target)<12)face(target.position());
        if(mount!=null && mount.action()!=IDLE)return;
        if(mount!=null && mount.until==0 && !(bow() && !empty()))return;
        double reach=mount!=null?3.5:knight()?2.65:gunner()?3.16:2;
        if(distanceToSqr(target)<reach*reach && hasLineOfSight(target)){
            pursuit.clear();
            if(!isPassenger() && knight())getNavigation().stop();
            else if(!gunner() && !knight() && distanceToSqr(target)>1)walkTo(target.position(),1.05);
            if(tickCount>=next && Math.abs(Mth.wrapDegrees(yawTo(this,target)-getYRot()))<22){
                strike=target;if(knight())entityData.set(DIAGONAL,!diagonal());act(CHOP);next=tickCount+(knight()?30:22);
            }
        }else if(mount==null && (!commander() || screenCenter==null) && (!gunner() || empty())){
            var goal=Formation.meleePost(this,target,post);
            if(inCompany() && goal.equals(target.position()))pursuit.approach(this,target,1.08);
            else {pursuit.clear();walkTo(goal,1.08);}
        }
    }
    private void finishStrike(){
        int impact=knight()?12:7;
        if(strike!=null && elapsed()<impact-2 && hasLineOfSight(strike))face(strike.position());
        if(strike!=null && elapsed()>=impact){
            double reach=isPassenger()?3.85:knight()?3.15:gunner()?3.25:2.35;
            if(knight()){
                // Resolve the entire forward arc once on the contact frame, even if the original
                // opponent stepped out. A rider and its steed can never be their own victims.
                var plan=Orders.plan(this);
                var forward=Vec3.directionFromRotation(0,getYRot());
                for(var victim:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(reach))){
                    if(victim==this || victim==getVehicle() || isPassengerOfSameVehicle(victim)
                        || !victim.isAlive() || distanceToSqr(victim)>reach*reach
                        || !Orders.permittedHit(this,victim) || victim!=strike && !Orders.eligible(this,victim,plan)
                        || !hasLineOfSight(victim))continue;
                    var relative=victim.position().subtract(position()).multiply(1,0,1).normalize();
                    if(forward.dot(relative)>=.24)victim.hurt(damageSources().mobAttack(this),12);
                }
                if(level() instanceof ServerLevel l){
                    var point=position().add(forward.scale(1.55)).add(0,isPassenger()?.15:1.1,0);
                    l.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,point.x,point.y,point.z,1,0,0,0,0);
                }
            }else if(strike.isAlive() && distanceToSqr(strike)<=reach*reach && Orders.permittedHit(this,strike)
                && Math.abs(Mth.wrapDegrees(yawTo(this,strike)-getYRot()))<68 && hasLineOfSight(strike))
                strike.hurt(damageSources().mobAttack(this),gun()?5:3);
            playSound(SoundEvents.PLAYER_ATTACK_SWEEP,.7F,knight()?.7F:1.35F);
            if(isPassenger())slashed++;
            strike=null;
        }
        if(elapsed()>=impact+7){
            act(IDLE);
            if(gunner() && !isPassenger() && !empty() && getTarget()!=null)scatter(getTarget().position());
        }
    }

    private void shoot(Volley.Mark mark){
        var at=mark.point();
        double d=distanceToSqr(at);
        int range=gun()?18:72;
        if(gun() && company()==12 && Formation.lead(this) instanceof Ivory officer
                && officer.guardPoint().subtract(at).horizontalDistanceSqr()<=23*23)range=23;
        if(d>range*range){
            rotating=false;
            if(gun()){
                if(action()!=PRIME && tickCount>=next)act(PRIME);
            }else act(IDLE);
            entityData.set(STANCE,0);
            if(!isPassenger()){
                var axis=at.subtract(position()).multiply(1,0,1).normalize();
                var dest=gun()?at.subtract(axis.scale(13)):at;
                if(inCompany())dest=March.advance(this,at,gun()?13:25);
                walkTo(dest,gun()?1.09:.96);
            }
            return;
        }
        line(at);
        if(!rotating && gun())entityData.set(STANCE,company()==14 && d>100?1:0);
        if(!isPassenger() && !rotating && (tickCount>=detour || gun() && action()==PRIME && elapsed()>loadTicks()-14))getNavigation().stop();
        boolean walking=!isPassenger() && !getNavigation().isDone();
        if(!walking || tickCount<scatterUntil || rotating && inFront)face(at);
        else getLookControl().setLookAt(at.x,at.y,at.z);
        if(action()==RECOIL && elapsed()<7)return;
        if(tickCount<next){
            act(IDLE);
            if(bow() && d<100)entityData.set(STANCE,0);
            // Use recovery time only. A crowded firing line must still shoot on time.
            if(inCompany() && !rotating && !isPassenger() && !Orders.fixed(this) && d>=100 && next-tickCount==8){
                var apart=March.spread(this,position());
                if(apart.distanceToSqr(position())>.72){
                    walkTo(apart,.75);
                    detour=next;
                }
            }
            return;
        }
        boolean drawing=action()==LOB || action()==VOLLEY;
        boolean ready=drawing || action()==PRIME;
        int duration=ready?loadTicks():gun()?LOAD:32;
        if(gun() && !ready){act(PRIME);return;}
        if(bow() && tickCount>=scatterUntil && tickCount<detour && walking)return;
        if(ready && elapsed()<duration && elapsed()%5!=0)return;
        var path=Volley.aim(this,at);
        if(path==null){
            if(rotating && elapsed()>=duration){rotating=false;freeUntil=tickCount+52;}
            if(!isPassenger() && tickCount%12==0 && !rotating){
                detour=tickCount+18;
                if(!gun())act(IDLE);
                entityData.set(STANCE,0);
                walkTo(position().add(Formation.offset(getYRot(),tickCount/48%2==0?2:-2,0)),.9);
            }
            return;
        }
        var v=path.velocity();
        entityData.set(PITCH,(float)Math.atan2(v.y,v.horizontalDistance()));
        var style=gun()?PRIME:path.high()?LOB:VOLLEY;
        if(bow())entityData.set(STANCE,path.high() && !isPassenger()?2:0);
        // Retain draw progress across a target or trajectory change.
        if(action()!=style){
            if(drawing)entityData.set(MOTION,style.ordinal());
            else act(style);
        }
        if(elapsed()<duration)return;
        if(gun() && d>18*18){
            if(!rotating || inFront){
                var toward=at.subtract(position()).multiply(1,0,1).normalize();
                walkTo(inCompany()?March.advance(this,at,14):at.subtract(toward.scale(14)),1.05);
                detour=tickCount+14;
            }
            return;
        }
        // Stagger gun crews inside the existing twelve-tick rank window.
        if(rotating && (!inFront || laneTime<0 || laneTime%120>11 || laneTime%120<(loadTicks()-LOAD+5)/2))return;
        if(Math.abs(Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-v.x,v.z))-getYRot()))>32)return;
        if(!Volley.launch(this,path))return;
        if(bow() && isPassenger())getPersistentData().putInt(SPENT,getPersistentData().getInt(SPENT)+1);
        next=tickCount+(gun()?20:16);
        act(RECOIL);
    }
    private Vec3 center;
    private Vec3 infantry(Ivory rider){
        if(!Formation.member(rider))return null;
        if(center==null || tickCount%10==0){
            Vec3 total=Vec3.ZERO;
            int count=0;
            for(var ally:level().getEntitiesOfClass(Ivory.class,getBoundingBox().inflate(80),
                m->m.isAlive() && !m.horse() && (!m.isPassenger() || rider.company()==13) && (rider.company()!=12 || m.gun()) && Formation.same(m,rider))){
                total=total.add(ally.position());count++;
            }
            center=count==0?null:total.scale(1.0/count);
        }
        return center;
    }
    private Vec3 limit(Vec3 aim,Vec3 origin,double reach){
        if(origin==null)return aim;
        Vec3 delta=aim.subtract(origin);
        return delta.horizontalDistanceSqr()>reach*reach?origin.add(delta.scale(reach/delta.horizontalDistance())):aim;
    }
    private void skirmish(Ivory rider,LivingEntity v){
        var away=position().subtract(v.position()).multiply(1,0,1).normalize();
        double dist=distanceTo(v);
        var base=infantry(rider);
        if(tickCount%10!=0 && !getNavigation().isDone())return;
        if(base!=null && distanceToSqr(base)>17*17){walkTo(base,1.16);return;}
        int sign=(rider.getPersistentData().getFloat("Side")<0?-1:1)*(tickCount/100%2==0?1:-1);
        var side=new Vec3(-away.z,0,away.x).scale(sign*9);
        var goal=position().add(side).add(away.scale(dist<16?9:dist>37?-9:-1));
        if(base!=null && distanceToSqr(base)>13*13)goal=base.add(side.scale(.6));
        walkTo(limit(goal,base,14),1.12);
    }
    // Flank knights screen the gun line on contact. Use the guns' center, not the moving captain.
    private boolean screening;
    private int checkWing;
    private boolean wingGuard(Ivory mount,LivingEntity foe,Vec3 post){
        Vec3 guns=mount.infantry(this);
        if(guns==null)return false;
        if(tickCount>=checkWing){
            checkWing=tickCount+6;
            var plan=Orders.plan(this);
            var danger=level().getEntitiesOfClass(LivingEntity.class,new net.minecraft.world.phys.AABB(guns,guns).inflate(19),
                v->v.distanceToSqr(guns)<19*19 && Orders.visible(this,v,plan,searchRange())).stream()
                .min(Comparator.comparingDouble(v->v.distanceToSqr(guns)+.25*distanceToSqr(v))).orElse(null);
            if(danger!=null){setTarget(danger);foe=getTarget();}
        }
        double range=foe==null?0:foe.distanceToSqr(guns);
        if(range>23*23 || !screening && range>19*19){screening=false;return false;}
        screening=true;
        float side=Math.copySign(8.7f,getPersistentData().getFloat("Side"));
        float heading=getPersistentData().getFloat("Heading");
        var slot=guns.add(Formation.offset(heading,side,1.5f));
        mount.resetRun();
        if(foe!=null && (range<=10*10 || foe.distanceToSqr(slot)<36)){
            mount.until=mount.tickCount+24;
            mount.closeIn(this,foe,1.17);
            return false;
        }
        mount.walkTo(foe==null?post:slot,1.1);
        return true;
    }
    private void closeIn(Ivory rider,LivingEntity foe,double speed){
        var tag=rider.getPersistentData();
        float side=tag.getFloat("Side");
        if(distanceToSqr(foe)>4.41){
            Vec3 aim=foe.position();
            if(side!=0 && rider.knight() && Formation.member(rider)){
                // The two wings approach opposite shoulders, even against a lone player.
                var flank=aim.add(Formation.offset(tag.getFloat("Heading"),Math.copySign(1.52f,side),0));
                if(level().hasChunkAt(BlockPos.containing(flank)) &&
                    level().noCollision(this,getBoundingBox().move(flank.subtract(position())).expandTowards(0,1.85,0)))
                    aim=flank;
            }
            walkTo(aim,speed);
        }else getNavigation().stop();
        face(foe.position());
    }
    private int releasedUntil;
    private double lane;
    private boolean safeRun(Vec3 to){
        var delta=to.subtract(position()).multiply(1,0,1);
        int steps=Math.max(1,(int)Math.ceil(delta.length()*2));
        for(int k=1;k<=steps;k++){
            var pos=BlockPos.containing(position().add(delta.scale(k/(double)steps)));
            if(!level().hasChunkAt(pos) || level().getBlockState(pos.below()).isAir()
                && level().getBlockState(pos.below(2)).isAir())return false;
        }
        return true;
    }
    private boolean released(Ivory rider,double d){
        if(!rider.knight() || !Formation.member(rider) || rider.commander() || d<=6)return true;
        var chief=Formation.lead(rider);
        if(chief==null)return true;
        if(tickCount<releasedUntil || action()!=IDLE || until>tickCount)return true;
        long now=level().getGameTime();
        var t=chief.getPersistentData();
        long gate=t.getLong("santalera:next_charge");
        if(gate>now)return false;
        // One departure per wing per wave, never two knights leaving together for a lone target.
        boolean left=rider.getPersistentData().getFloat("Side")<0;
        String wing=left?"santalera:left_charge":"santalera:right_charge";
        if(t.getLong(wing)>now)return false;
        t.putLong(wing,now+37);t.putLong("santalera:next_charge",now+17);
        releasedUntil=tickCount+130;
        lane=Mth.clamp(rider.getPersistentData().getFloat("Side")*.7,-5.0,5.0);
        return true;
    }
    void resetRun(){until=0;turnPoint=null;act(IDLE);}
    private void cavalry(Ivory rider,LivingEntity foe){
        if(Orders.fixed(this) || rider!=null && (Orders.fixed(rider) || rider.slicing()))return;
        double d=distanceTo(foe);
        var base=rider==null?null:infantry(rider);
        boolean lancer=rider!=null && rider.knight() && Formation.member(rider);
        if(lancer && !released(rider,d)){
            var hold=Formation.station(rider,foe);
            if(rider==Formation.lead(rider))getNavigation().stop();
            else walkTo(hold,.9);
            return;
        }
        double leash=lancer?(rider.company()==13?60:46):22;
        if(base!=null && (distanceToSqr(base)>leash*leash || !lancer && foe.distanceToSqr(base)>20*20 && d>6)){
            resetRun();
            var wing=Formation.offset(rider.getPersistentData().getFloat("Heading"),rider.getPersistentData().getFloat("Side"),0);
            walkTo(distanceToSqr(base)>(leash-2)*(leash-2)?base.add(wing):limit(foe.position(),base,10).add(wing),1.03);
            return;
        }
        // Climb to the enemy's level before committing to a straight charge.
        if(inCompany() && Math.abs(foe.getRootVehicle().getY()-getY())>1.3){
            resetRun();pursuit.approach(this,foe,1.15);return;
        }
        pursuit.clear();
        if(until!=0){
            if(tickCount<until && (rider==null || rider.slashed<5)){
                if(rider!=null)closeIn(rider,foe,1.07);
                else {getNavigation().stop();face(foe.position());}
                return;
            }
            until=0;
        }
        if(action()==IDLE || turnPoint==null){
            if(d>(lancer?23:15)){
                var dir=foe.position().subtract(position()).multiply(1,0,1).normalize();
                walkTo(foe.position().add(-dir.z*lane,0,dir.x*lane),lancer?1.37:1.05);return;
            }
            act(RETREAT);
            retreatFrom=position();
            var away=position().subtract(foe.position()).multiply(1,0,1).normalize();
            float flank=rider==null?0:rider.getPersistentData().getFloat("Side");
            turnPoint=position().add(away.scale(6)).add(away.z*flank*.74,0,-away.x*flank*.74);
            // A flank can border a drop. Pick a supported withdrawal lane before turning.
            if(!safeRun(turnPoint)){
                for(float angle:new float[]{0,.68f,-.68f,1.24f,-1.24f}){
                    var alternative=position().add(away.yRot(angle).scale(5.5));
                    if(safeRun(alternative)){turnPoint=alternative;break;}
                }
                if(!safeRun(turnPoint)){
                    resetRun();until=tickCount+36;walkTo(foe.position(),1.18);return;
                }
            }
            getNavigation().stop();routeAt=0;
            if(rider!=null)rider.slashed=0;
        }
        if(action()==RETREAT){
            if(elapsed()<12 || distanceToSqr(retreatFrom)<16){
                if(elapsed()>52){resetRun();return;}
                if(elapsed()==24 && distanceToSqr(retreatFrom)<4){
                    var alternate=position().add(turnPoint.subtract(position()).yRot(1.05f));
                    if(safeRun(alternate))turnPoint=alternate;
                }
                walkTo(turnPoint,.98);return;
            }
            act(CHARGE);
            var toward=foe.position().subtract(position()).multiply(1,0,1).normalize();
            turnPoint=foe.position().add(toward.scale(2));
            getNavigation().stop();
            playSound(SoundEvents.SKELETON_HORSE_AMBIENT,1,.9F);
        }
        if(lancer && elapsed()<32 && elapsed()%4==0 && d>4 && hasLineOfSight(foe)){
            var line=foe.position().subtract(position()).multiply(1,0,1).normalize();
            turnPoint=foe.position().add(line.scale(1.6));
        }
        var ahead=turnPoint.subtract(position()).multiply(1,0,1).normalize();
        if(horizontalCollision || !safeRun(position().add(ahead.scale(2))) || rider!=null && !level().noCollision(this,getBoundingBox().expandTowards(ahead.scale(1.6)).expandTowards(0,1.86,0))){
            if(elapsed()<44){walkTo(foe.position(),1.22);return;}
            resetRun();until=tickCount+50;return;
        }
        face(turnPoint);
        getMoveControl().setWantedPosition(turnPoint.x,turnPoint.y,turnPoint.z,1.85);
        if(d<1.95 && hasLineOfSight(foe) && Orders.permittedHit(rider==null?this:rider,foe)){
            if(foe.hurt(damageSources().mobAttack(this),2))foe.knockback(rider==null?2.6:.52,getX()-foe.getX(),getZ()-foe.getZ());
            playSound(SoundEvents.HORSE_LAND,1,.8F);
        }else if(elapsed()<45 && distanceToSqr(turnPoint)>1)return;
        getNavigation().stop();act(IDLE);
        if(rider!=null){
            setDeltaMovement(getDeltaMovement().multiply(.18,1,.18));
            rider.face(foe.position());
        }
        until=tickCount+(rider==null?18:206);
    }
}
