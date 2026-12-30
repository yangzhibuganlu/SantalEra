package dev.santalera;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import static dev.santalera.SantalEra.*;
import static dev.santalera.Formation.Slot;

/** Offset from the original bearer. A mounted post is always two consecutive records. */
final class IvoryRanks {
    private final List<Slot> files=new ArrayList<>();
    void add(Supplier<EntityType<Soldier>> type,float x,float z){files.add(new Slot(type,x,z));}
    void row(Supplier<EntityType<Soldier>> type,int count,float depth,float shift){
        for(int k=0;k<count;k++)add(type,(k-(count-1)/2f)*1.8f+shift,depth);
    }
    void horse(Supplier<EntityType<Soldier>> type,float x,float z){add(type,x,z);add(STEED,x,z);}
    static List<Slot> layout(int variant){
        IvoryRanks f=new IvoryRanks();
        switch(variant){
            case 8 -> {
                f.add(KNIGHT,0,0);
                for(int sign:new int[]{1,-1})f.add(MUSKET,sign*1.8f,0);
                f.row(LONGBOWMAN,5,-2.2f,0);
                for(int k=1;k<=2;k++)f.row(PIKET,5,k*2.2f,0);
            }
            case 9 -> {
                f.add(KNIGHT,0,0);
                for(int col:new int[]{-2,-1,1,2})f.add(KNIGHT,col*1.8f,0);
                for(int k=1;k<=3;k++)f.row(PIKET,5,-k*2.2f,0);
                f.row(MUSKET,2,-8.8f,0);
            }
            case 10 -> {
                for(int x:new int[]{0,-4,4})f.horse(LONGBOWMAN,x,0);
                for(int k=1;k<=3;k++)f.row(PIKET,5,k*2.2f,0);
            }
            case 11 -> {
                f.horse(LONGBOWMAN,0,0);
                for(int k=3;k>=1;k--){
                    f.row(LONGBOWMAN,5,k*2.2f,0);
                    for(int sign:new int[]{1,-1})f.add(PIKET,sign*5.4f,k*2.2f);
                }
            }
            case 12 -> {
                f.horse(KNIGHT,0,0);
                for(int rank=0;rank<3;rank++)for(int x=-2;x<=2;x++)
                    f.add(MUSKET,x*3f+rank-1,6.6f-2.2f*rank);
                for(int sign:new int[]{-1,1})f.horse(KNIGHT,sign*9.3f,4.4f);
            }
            case 13 -> {
                for(int col:new int[]{0,-1,1,-2,2,-3,3})f.horse(KNIGHT,col*2.35f,-Math.abs(col)*1.2f);
                for(int sign:new int[]{1,-1})f.horse(LONGBOWMAN,sign*5,-6.4f);
            }
            case 14 -> {
                f.add(HEAVY,0,0);f.add(BRUTE,0,0);
                f.row(HEAVY,5,7.2f,0);
                f.row(MUSKET,5,4.8f,-.52f);
                f.row(LONGBOWMAN,5,2.4f,.52f);
                for(int sign:new int[]{1,-1}){
                    f.add(SHOOTER,sign*6,3);f.add(BRUTE,sign*6,3);
                    f.horse(KNIGHT,sign*7,6);
                }
            }
            default -> throw new IllegalArgumentException("Unknown company "+variant);
        }
        return f.files;
    }
}
