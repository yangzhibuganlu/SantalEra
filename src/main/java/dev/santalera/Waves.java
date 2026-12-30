package dev.santalera;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3f;
import static dev.santalera.SantalEra.*;

final class Waves extends SavedData {
    static final String MARK = "santalera:legion";
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(110/255F,125/255F,107/255F),2.7F);
    private long due;
    private int pending;
    private float angle;
    int patrolClock;
    static int roll(net.minecraft.util.RandomSource random) {
        int grade=random.nextInt(100);
        if(grade<5)return 14;
        int[] pool=grade<35?new int[]{4,5,6,7,11,12,13}:new int[]{1,2,3,8,9,10};
        return pool[random.nextInt(pool.length)];
    }
    private void schedule(ServerLevel l){
        due=l.getDayTime()+(3+l.random.nextInt(5))*24000L;
        pending=0;
        setDirty();
    }
    private BlockPos center;
    private UUID target;
    private int age, variant;
    private boolean test;
    private static Waves state(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(() -> {
            var initial = new Waves();
            initial.schedule(level);
            initial.setDirty();
            return initial;
        },(tag,registries) -> {
            var data = new Waves();
            data.due=tag.getLong("Due");
            data.pending=tag.getInt("Pending");
            data.patrolClock=tag.getInt("PatrolClock");
            if(data.due<=0)data.schedule(level);
            return data;
        }),"santalera");
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("Due",due);
        tag.putInt("Pending",pending);
        tag.putInt("PatrolClock",patrolClock);
        return tag;
    }
    static void checkEntry(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide() && e.getEntity().getType() == HEAVY.get()
                && !e.getEntity().getPersistentData().getBoolean(MARK)
                && !e.getEntity().getPersistentData().getBoolean("santalera:wild")
                && !e.getEntity().getPersistentData().getBoolean("santalera:tower")
                && !e.getEntity().getPersistentData().getBoolean("santalera:egg")) e.setCanceled(true);
    }
    static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("santalera").requires(src -> src.hasPermission(2))
            .then(Commands.literal("raid").executes(c -> manual(c.getSource(),0))
                .then(Commands.argument("formation",IntegerArgumentType.integer(1,14))
                    .executes(c -> manual(c.getSource(),IntegerArgumentType.getInteger(c,"formation"))))));
    }
    private static int manual(CommandSourceStack src,int option) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player=src.getPlayerOrException();
        return call(player,option);
    }
    static int call(ServerPlayer player,int option){
        var level=player.serverLevel();
        if(level.dimension()!=Level.OVERWORLD || level.getDifficulty()==Difficulty.PEACEFUL){
            player.sendSystemMessage(Component.literal("请在非和平难度的主世界使用。"));
            return 0;
        }
        var data=state(level);
        if(data.center!=null || !data.prepare(level,player,true,option)){
            player.sendSystemMessage(Component.literal("已有预警，或附近没有足够的安全落脚点。"));
            return 0;
        }
        return 1;
    }
    static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension()!=Level.OVERWORLD) return;
        var data = state(level);
        if (level.getDifficulty()==Difficulty.PEACEFUL) { data.center=null; return; }
        Patrol.tick(level,data);
        if (data.center != null) { data.warning(level); return; }
        if (level.getGameTime()%200!=0 || !natural(level))return;
        if(data.due-level.getDayTime()>7*24000L)data.schedule(level);
        if(level.getDayTime()<data.due)return;
        if(data.pending==0){data.pending=roll(level.random);data.setDirty();}
        var players = new ArrayList<>(level.players());
        if (players.isEmpty()) return;
        Collections.rotate(players,level.random.nextInt(players.size()));
        for (var p:players) if (p.isAlive() && !p.isSpectator() && !p.isCreative() && data.prepare(level,p,false,data.pending)) break;
    }
    private static boolean natural(ServerLevel l) {
        return l.isNight() && l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
    }
    private boolean prepare(ServerLevel l,ServerPlayer p,boolean manual,int option) {
        int v=option==0?1+l.random.nextInt(3):option;
        var pos=find(l,p,manual,v);
        if(pos==null)return false;
        warn(l,p,pos,manual,v,facing(pos,p));
        return true;
    }
    private static BlockPos find(ServerLevel l,ServerPlayer p,boolean manual,int v){
        for(int n=0;n<48;n++){
            double a=manual && n<8?Math.toRadians(p.getYRot()+90)+n*.12:l.random.nextDouble()*Math.PI*2;
            int r=26+l.random.nextInt(21);
            int x=p.getBlockX()+(int)(Math.cos(a)*r),z=p.getBlockZ()+(int)(Math.sin(a)*r);
            if(!l.hasChunksAt(x-10,z-10,x+10,z+10))continue;
            var pos=ground(l,x,z);
            if(pos.closerToCenterThan(p.position(),52) && plan(l,pos,facing(pos,p),manual,v)!=null)return pos;
        }
        return null;
    }
    static boolean summonNearby(ServerLevel l,ServerPlayer p,int v){
        if(l.getDifficulty()==Difficulty.PEACEFUL)return false;
        var pos=find(l,p,true,v);
        if(pos==null)return false;
        int size=deploy(l,pos,p,true,v);
        if(size<=0)return false;
        p.sendSystemMessage(Component.translatable("message.santalera.call_arrival",
            Component.translatable("company.santalera."+v),size,pos.toShortString()).withStyle(ChatFormatting.GOLD));
        return true;
    }
    static boolean confirm(ServerPlayer p,BlockPos pos,int v,float yaw){
        var l=p.serverLevel();
        if(l.dimension()!=Level.OVERWORLD || l.getDifficulty()==Difficulty.PEACEFUL || pos==null
                || !pos.closerToCenterThan(p.position(),52) || state(l).center!=null || plan(l,pos,yaw,true,v)==null)return false;
        state(l).warn(l,p,pos,true,v,yaw);
        return true;
    }
    private void warn(ServerLevel l,ServerPlayer p,BlockPos pos,boolean manual,int v,float yaw){
            center=pos;target=p.getUUID();age=0;test=manual;variant=v;angle=yaw;
            for(var observer:l.players()) if (pos.closerToCenterThan(observer.position(),80))
                observer.sendSystemMessage(Component.translatable(variant==14?"message.santalera.union_warning":variant>=8?"message.santalera.ivory_warning":"message.santalera.warning",pos.toShortString())
                    .withStyle(ChatFormatting.GOLD,ChatFormatting.BOLD));
            l.playSound(null,pos,HORN.get(),SoundSource.HOSTILE,4F,1F);
    }
    static BlockPos ground(ServerLevel l,int x,int z) {
        return new BlockPos(x,l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
    }
    static float facing(BlockPos c,net.minecraft.world.entity.player.Player p){
        return (float)Math.toDegrees(Math.atan2(c.getX()+.5-p.getX(),p.getZ()-c.getZ()-.5));
    }
    static boolean fits(ServerLevel l,Vec3 feet,double width,double height,List<AABB> used){
        var pos=BlockPos.containing(feet);
        if(!l.getBlockState(pos.below()).isFaceSturdy(l,pos.below(),Direction.UP))return false;
        var box=AABB.ofSize(feet.add(0,height/2,0),width,height,width).deflate(.0001);
        if(!l.getWorldBorder().isWithinBounds(box) || !l.noCollision(box) || l.containsAnyLiquid(box))return false;
        for(var old:used)if(box.intersects(old))return false;
        if(!l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,box,m->!m.isSpectator()).isEmpty())return false;
        used.add(box);
        return true;
    }
    // A rider and mount occupy one tall column. Only real slots need safe footing.
    static List<Vec3> plan(ServerLevel l,BlockPos c,float yaw,boolean manual,int variant){
        var slots=Formation.layout(variant);
        var spots=new ArrayList<Vec3>();
        var used=new ArrayList<AABB>();
        for(int i=0;i<slots.size();i++){
            var slot=slots.get(i);
            var off=Formation.offset(yaw,slot.side(),slot.forward());
            boolean riding=Formation.isRider(slots,i);
            var type=riding?slots.get(i+1).type().get():slot.type().get();
            double lift=riding?(type==STEED.get()?1.45:2.82):0;
            Vec3 spot=null;
            search:for(int ring=0;ring<=4;ring++)for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;
                double x=c.getX()+.5+off.x+dx,z=c.getZ()+.5+off.z+dz;
                var bp=BlockPos.containing(x,0,z);
                if(!l.hasChunksAt(bp.getX()-2,bp.getZ()-2,bp.getX()+2,bp.getZ()+2))continue;
                var g=ground(l,bp.getX(),bp.getZ());
                if(Math.abs(g.getY()-c.getY())>5 || !manual && l.getMaxLocalRawBrightness(g)>7)continue;
                var feet=new Vec3(x,g.getY(),z);
                if(fits(l,feet,type.getWidth(),lift+slot.type().get().getHeight(),used)){spot=feet;break search;}
            }
            if(spot==null)return null;
            if(riding){spots.add(spot.add(0,lift,0));i++;}
            spots.add(spot);
        }
        return spots;
    }
    private void warning(ServerLevel l) {
        var p=l.getPlayerByUUID(target);
        if (p==null || !p.isAlive() || !center.closerToCenterThan(p.position(),64)
                || (!test && (!natural(l) || p.isSpectator() || p.isCreative()))
                || !l.hasChunksAt(center.getX()-10,center.getZ()-10,center.getX()+10,center.getZ()+10)) {
            center=null;
            return;
        }
        if (++age%2==0) {
            double r=age*.1;
            for (int i=0;i<48;i++) {
                double a=2*Math.PI*i/48 + age*.07;
                double x=center.getX()+.5+r*Math.cos(a),z=center.getZ()+.5+r*Math.sin(a);
                double y=ground(l,(int)Math.floor(x),(int)Math.floor(z)).getY()+.14;
                for (ServerPlayer viewer:l.players()) if (viewer.distanceToSqr(x,y,z)<80*80) {
                    l.sendParticles(viewer,DUST,true,x,y+.12,z,3,.13,.14,.13,.01);
                    if (i%6==0) l.sendParticles(viewer,ParticleTypes.CAMPFIRE_COSY_SMOKE,true,x,y,z,1,.12,.1,.12,.025);
                }
            }
        }
        if (age<60) return;
        {
            int n=deploy(l,center,p,test,variant,angle);
            if(n>0) {
                if (!test) { schedule(l); }
                for(var viewer:l.players()) if(center.closerToCenterThan(viewer.position(),80)) {
                    viewer.sendSystemMessage(Component.translatable("message.santalera.arrival."+variant,n)
                        .withStyle(ChatFormatting.RED,ChatFormatting.BOLD));
                    l.sendParticles(viewer,DUST,true,center.getX()+.5,center.getY()+.5,center.getZ()+.5,150,2,.45,2,.06);
                }
            } else p.sendSystemMessage(Component.literal("落点被占用，军团未能出土。"));
        }
        center=null;
    }
    static int deploy(ServerLevel l,BlockPos center,net.minecraft.world.entity.player.Player player,boolean manual,int variant) {
        return deploy(l,center,player,manual,variant,facing(center,player));
    }
    private static int deploy(ServerLevel l,BlockPos center,net.minecraft.world.entity.player.Player player,boolean manual,int variant,float angle) {
        var spots=plan(l,center,angle,manual,variant);
        if(spots==null)return 0;
        var slots=Formation.layout(variant);
        int size=variant>3?slots.size():Math.min(slots.size(),LIMIT.get());
        List<Soldier> troops=new ArrayList<>();
        for(int i=0;i<size;i++) {
            var slot=slots.get(i);
            var at=spots.get(i);
            Soldier mob=slot.type().get().create(l);
            if(mob==null)return 0;
            mob.moveTo(at.x,at.y,at.z,angle,0);
            mob.setYBodyRot(angle);mob.setYHeadRot(angle);
            Formation.join(mob,i==0?mob.getUUID():troops.getFirst().getUUID(),slot,angle,variant);
            if(!player.isCreative() && !player.isSpectator())mob.setTarget(player);
            Kit.issue(mob,variant,i);
            troops.add(mob);
        }
        for(var mob:troops)if(!l.addFreshEntity(mob)){
            troops.forEach(Soldier::discard);
            return 0;
        }
        if(!Formation.mountAll(slots,troops)){troops.forEach(Soldier::discard);return 0;}
        Salvage.allocate(troops);
        return size;
    }
}
