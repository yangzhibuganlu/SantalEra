package dev.santalera;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import static dev.santalera.SantalEra.*;

/** Replace the candidate inside the vanilla natural-spawn loop, before
 * positioning and finalization. Keep the original mob cap and collision checks. */
public final class Wild {
    public static Mob substitute(Mob original,BlockPos pos){
        if(original==null || !(original.level() instanceof ServerLevel l) || l.dimension()!=Level.OVERWORLD)return original;
        boolean bones=original.getType()==EntityType.SKELETON;
        if(!bones && original.getType()!=EntityType.ZOMBIE || l.random.nextInt(4)!=0)return original;
        var pool=l.getBiome(pos).value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap();
        var allowed=bones?HOST:java.util.List.of(SHOOTER,GUARD,HUSK,AXEMAN,BRUTE,HEAVY);
        var types=new java.util.ArrayList<EntityType<Soldier>>();
        int total=0;
        var weights=new java.util.ArrayList<Integer>();
        for(var supplier:allowed){
            var type=supplier.get();
            int w=0;
            for(var e:pool)if(e.type==type)w+=e.getWeight().asInt();
            // Multiply by 100 before the extra rarity roll to retain rare units.
            w*=type==STEED.get() || type==BRUTE.get()?1:type==HEAVY.get()?5:100;
            if(w<=0 || !l.noCollision(type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5)))continue;
            if(type==STEED.get() && (!l.getBlockState(pos.above(2)).isAir() || !l.getBlockState(pos.above(3)).isAir()))continue;
            total+=w;types.add(type);weights.add(total);
        }
        if(total<=0)return original;
        int roll=l.random.nextInt(total);
        for(int k=0;k<types.size();k++)if(roll<weights.get(k)){
            var replacement=types.get(k).create(l);
            return replacement==null?original:replacement;
        }
        return original;
    }
}
