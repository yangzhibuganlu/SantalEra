package dev.santalera;

import java.util.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.registries.DeferredItem;

import static dev.santalera.SantalEra.*;

/** Wire numbers stay separate from the 29 combat records. Saved bookmarks use registry paths. */
record ItemIndex(int code, DeferredItem<? extends Item> handle) {
    static final int GEAR=4, SUPPLIES=5, MISC=6;
    static final Map<Integer,ItemIndex> PAGES;
    static {
        var map=new TreeMap<Integer,ItemIndex>();
        group(map,101,List.of(SABER,AXE,CLEAVER,BoneGear.SWORD,BoneGear.DAGGER,BOW,BoneGear.LONGBOW,BoneGear.GUN,SHIELD,WALL));
        group(map,111,Kit.PIECES);
        group(map,115,BoneGear.ARMOR);
        group(map,201,List.of(ESSENCE,BoneGear.ESSENCE,ARROW,BoneGear.ROUND,Patrol.ZOMBIE,Patrol.BONE));
        // Retain the wire IDs of the book and flags for existing clients and bookmarks.
        group(map,302,List.of(BOOK));
        group(map,305,FLAGS);
        PAGES=Collections.unmodifiableMap(map);
    }
    private static void group(Map<Integer,ItemIndex> map,int first,List<? extends DeferredItem<? extends Item>> ids){
        for(var id:ids){
            if(map.put(first,new ItemIndex(first,id))!=null)throw new IllegalStateException("Duplicate folio ID "+first);
            first++;
        }
    }
    int section(){return code/100+3;}
    int ordinal(){return section()==MISC?(code==302?1:standard()+1):code%100;}
    String path(){return handle.getId().getPath();}
    String bookmark(){return "item."+path();}
    Item item(){return handle.get();}
    ItemStack stack(){return item().getDefaultInstance();}
    boolean armor(){return item() instanceof ArmorItem;}
    int standard(){return code>=305 && code<=318?code-304:0;}
}
