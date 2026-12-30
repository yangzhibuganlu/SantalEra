package dev.santalera;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import static dev.santalera.SantalEra.*;

/** Seeded once per site and replayed identically in each clipped chunk. */
final class Census {
    record House(int x,int z,int size,int turn,int people,boolean chest){}
    final List<House> lots=new ArrayList<>();
    final int[] camp={4,4,10,8};
    final boolean rider,crate;
    final int heavyTower;
    final Random rng;
    Census(long seed,int id){
        rng=new Random(seed^0x70beec91adL);
        rider=rng.nextInt(4)==0;crate=rng.nextBoolean();heavyTower=rng.nextInt(4);
        if(id==0){
            int homes=9+rng.nextInt(3);
            List<Integer> sizes=new ArrayList<>(List.of(1,1,1,1,2,2,2,3,3));
            while(sizes.size()<homes)sizes.add(1+rng.nextInt(2));
            sizes.add(4);
            while(sizes.size()<12)sizes.add(0);
            Collections.shuffle(sizes,rng);
            int index=0;
            for(int z:new int[]{-16,-6,6,16})for(int x:new int[]{-15,0,15}){
                int size=sizes.get(index++);
                int turn=(z==-16 || z==6)?0:2;
                lots.add(new House(x+rng.nextInt(3)-1,z,size,turn,size==4?5:size==0?0:size+1,
                    size>0 && size<4 && rng.nextInt(4)<size));
            }
        }else{
            // Preserve the original facility roll, including its seed. Siege riders are added on top.
            // A uniform random start around this ring gives each facility a zero-mean adjustment.
            int delta=50+(id==6?5:0)+(rng.nextInt(60)==0?1:0)-Formation.layout(id).size()-35-(rider?1:0);
            int[] ring={2,3,0,2,3,1,2,3,0,2,3,1,2,2,3,0,2,3,1,2,3,0,2,3,1,2};
            int start=rng.nextInt(ring.length);
            for(int i=0;i<Math.abs(delta);i++)camp[ring[(i+start)%ring.length]]+=Integer.signum(delta);
        }
    }
    Supplier<EntityType<Soldier>> resident(int size,int number,int index){
        int pick=rng.nextInt(10);
        if(number==1 && index==0)return HUSK;
        if(number==2 && index==0)return AXEMAN;
        if(size==1)return pick<6?HUSK:AXEMAN;
        return pick<4?HUSK:pick<6?AXEMAN:pick<8?GUARD:SHOOTER;
    }
}
