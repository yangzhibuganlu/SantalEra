package dev.santalera;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import static dev.santalera.SantalEra.*;

/** A vacancy is created by a confirmed death, never by an unloaded or wandering occupant. */
final class Watch extends SavedData {
    static final String POST="santalera:post",HOME="santalera:home",SITE="santalera:site",TOWER="santalera:tower";
    final Map<Long,CompoundTag> waiting=new HashMap<>();
    static Watch get(ServerLevel level){
        return level.getDataStorage().computeIfAbsent(new Factory<>(Watch::new,Watch::read,null),"santalera_reserves");
    }
    static Watch read(CompoundTag tag,HolderLookup.Provider provider){
        var data=new Watch();
        for(var entry:tag.getList("Vacancies",Tag.TAG_COMPOUND)){
            CompoundTag task=(CompoundTag)entry;
            data.waiting.put(task.getLong(POST),task);
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
        var l=new ListTag();
        for(var job:waiting.values())l.add(job.copy());
        tag.put("Vacancies",l);return tag;
    }
    static void vacancy(Soldier soldier){
        var tag=soldier.getPersistentData();
        if(!tag.contains(POST) || tag.getBoolean(Waves.MARK) || !(soldier.level() instanceof ServerLevel level)
                || level.dimension()!=Level.OVERWORLD)return;
        var job=new CompoundTag();
        for(String k:List.of(POST,HOME,SITE,TOWER,"santalera:house","santalera:section"))
            if(tag.contains(k))job.put(k,tag.get(k).copy());
        job.putString("Role",soldier.getType().toShortString());
        job.putInt("Seconds",600);
        var data=get(level);
        data.waiting.putIfAbsent(job.getLong(POST),job);data.setDirty();
    }
    static void tick(LevelTickEvent.Post event){
        if(event.getLevel() instanceof ServerLevel l && l.dimension()==Level.OVERWORLD &&
            l.getGameTime()%20==0 && !l.players().isEmpty() && l.getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL)get(l).advance(l);
    }
    void advance(ServerLevel l){
        for(var it=waiting.values().iterator();it.hasNext();){
            var job=it.next();
            var pos=BlockPos.of(job.getLong(POST));
            if(!l.hasChunkAt(pos))continue;
            var point=Vec3.atBottomCenterOf(pos);
            if(l.players().stream().noneMatch(p->p.isAlive() && !p.isSpectator() && !p.isCreative() && p.distanceToSqr(point)<=4096))continue;
            int remaining=job.getInt("Seconds");
            if(remaining>0){
                job.putInt("Seconds",--remaining);setDirty();
                if(remaining>0)continue;
            }
            if(l.players().stream().anyMatch(p->!p.isSpectator() && p.distanceToSqr(point)<144))continue;
            var role=switch(job.getString("Role")){
                case "remnant" -> HUSK;
                case "axeman" -> AXEMAN;
                case "shield_bearer" -> GUARD;
                case "crossbowman" -> SHOOTER;
                default -> null;
            };
            if(role==null)continue;
            var s=role.get().create(l);
            s.moveTo(point);s.setPersistenceRequired();
            if(!l.getBlockState(pos.below()).isFaceSturdy(l,pos.below(),Direction.UP) ||
                !l.noCollision(s,s.getBoundingBox()) || l.containsAnyLiquid(s.getBoundingBox()) ||
                !l.getEntities(s,s.getBoundingBox(),e->e instanceof net.minecraft.world.entity.LivingEntity).isEmpty()
                || !l.getWorldBorder().isWithinBounds(pos))continue;
            s.getPersistentData().merge(job);s.getPersistentData().remove("Seconds");
            if(l.addFreshEntity(s)){it.remove();setDirty();}
        }
    }
}
