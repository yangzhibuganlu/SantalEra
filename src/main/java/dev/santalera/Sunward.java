package dev.santalera;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

public final class Sunward {
    public static final String SOLAR="santalera:sunburn";
    public static boolean inside(Zombie z){
        if(z instanceof Ivory)return false;
        if(!(z.level() instanceof ServerLevel l) || l.dimension()!=Level.OVERWORLD)return false;
        var p=z.blockPosition();
        var refs=l.getChunkAt(p).getAllReferences();
        if(refs.isEmpty() || refs.keySet().stream().noneMatch(s->s instanceof Outpost))return false;
        for(var start:l.structureManager().startsForStructure(new ChunkPos(p),s->s instanceof Outpost)){
            for(var piece:start.getPieces())if(piece instanceof Outpost.Site site &&
               p.getY()>=site.origin.getY()-2 && site.getBoundingBox().isInside(p))return true;
        }
        return false;
    }
    public static void tick(EntityTickEvent.Pre e){
        if(e.getEntity() instanceof Zombie z && !z.level().isClientSide() && z.getPersistentData().getBoolean(SOLAR)){
            if(z.getRemainingFireTicks()<=0)z.getPersistentData().remove(SOLAR);
            else if(z instanceof Soldier s && Formation.member(s) || inside(z)){
                z.clearFire();
                z.getPersistentData().remove(SOLAR);
            }
        }
    }
}
