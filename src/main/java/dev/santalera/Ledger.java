package dev.santalera;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import static dev.santalera.SantalEra.*;

/** All dimensions share one registry. Individual orders and original unit ids travel with the mob. */
public final class Ledger extends SavedData {
    static final List<Supplier<EntityType<Soldier>>> TYPES=List.of(SHOOTER,GUARD,HUSK,HEAVY,BRUTE,AXEMAN);
    static final int ALL=(1<<29)-1;
    static final String ORIGINAL="santalera:originalSquad", PAIR="santalera:pair", COUNT="santalera:strength";
    final CompoundTag data;
    Ledger(){this(new CompoundTag());}
    Ledger(CompoundTag root){data=root;}
    static Ledger of(ServerLevel l){
        return l.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(Ledger::new,(tag,p)->new Ledger(tag),null),"santalera_registry");
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){return tag.merge(data);}
    static void start(ServerStartedEvent e){
        var l=e.getServer().overworld();
        var ledger=of(l);
        if(!ledger.data.contains("Gift")){
            ledger.data.putBoolean("Gift",l.getGameTime()==0);
            ledger.setDirty();
        }
    }
    static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer player){
            of(player.serverLevel()).give(player);
            inventory(player);
        }
    }
    boolean give(ServerPlayer player){
        var key="Received"+player.getUUID();
        if(!data.getBoolean("Gift") || data.getBoolean(key))return false;
        var copy=new ItemStack(BOOK.get());
        if(!player.addItem(copy))player.drop(copy,false);
        data.putBoolean(key,true);setDirty();return true;
    }
    int pages(UUID user){return data.getInt("Pages"+user);}
    void add(UUID user,int bits){
        data.putInt("Pages"+user,pages(user)|bits);setDirty();
    }
    // Permanent author-approved numbers. Never derive them from display order or translation.
    static final List<String> IDS=List.of("001","002","003","004","005","006","007","008",
        "009","010","011","012","013","014","015",
        "016","017","018","019","020","021","022","023","024","025","026","027","028","029");
    static final String RIDE="santalera:rideId", KIND="santalera:rideKind", DONE="santalera:counted";
    CompoundTag profile(UUID user){return data.getCompound("Reader"+user);}
    private static final class Items {
        static final Map<net.minecraft.world.item.Item,String> KEYS=new IdentityHashMap<>();
        static {for(var page:ItemIndex.PAGES.values())KEYS.put(page.item(),"obtained."+page.path());}
    }
    public static void obtain(ServerPlayer player,ItemStack stack){
        if(stack.isEmpty())return;
        String key=Items.KEYS.get(stack.getItem());
        if(key==null)return;
        var ledger=of(player.serverLevel());
        var profile=ledger.profile(player.getUUID());
        if(profile.getBoolean(key))return;
        profile.putBoolean(key,true);
        ledger.data.put("Reader"+player.getUUID(),profile);
        ledger.setDirty();
    }
    static void inventory(ServerPlayer player){
        var bag=player.getInventory();
        for(int i=0;i<bag.getContainerSize();i++)obtain(player,bag.getItem(i));
    }
    CompoundTag view(UUID user,boolean creative){
        var t=profile(user).copy();
        t.putInt("pages",creative?ALL:pages(user));
        if(creative)for(var key:Items.KEYS.values())t.putBoolean(key,true);
        return t;
    }
    static boolean known(CompoundTag t,int index){
        var item=ItemIndex.PAGES.get(index);
        return item!=null?t.getBoolean("obtained."+item.path()):
            index>=0 && index<IDS.size() && (t.getInt("pages") & (1<<index))!=0;
    }
    void bookmark(UUID user,String id,boolean value){
        if(!IDS.contains(id) && ItemIndex.PAGES.values().stream().noneMatch(entry->entry.bookmark().equals(id)))return;
        var t=profile(user);
        if(value)t.putBoolean("star"+id,true);else t.remove("star"+id);
        data.put("Reader"+user,t);setDirty();
    }
    private void credit(UUID user,int index){
        var t=profile(user);String k="kills"+IDS.get(index);
        t.putLong(k,t.getLong(k)+1);
        data.put("Reader"+user,t);
        add(user,1<<index); // retain the historical bitfield, never infer counts from it
    }
    static void pair(Soldier rider,Soldier mount){
        boolean cavalry=rider instanceof Ivory i && (i.bow() || i.knight()) && mount instanceof Ivory h && h.horse();
        if(rider.level().isClientSide() || !cavalry && (!rider.gunner() || !mount.brute()))return;
        var r=rider.getPersistentData();var m=mount.getPersistentData();
        if(r.hasUUID(RIDE) || m.hasUUID(RIDE))return;
        UUID id=UUID.randomUUID();
        for(var t:List.of(r,m)){
            t.putUUID(RIDE,id);t.putInt(KIND,cavalry?(rider.gunner()?20:21):rider.heavy()?7:6);
        }
        r.putBoolean(PAIR,true);
    }
    static void enlist(List<Soldier> team){
        var id=team.getFirst().getUUID();
        for(var s:team){
            var t=s.getPersistentData();
            if(!t.hasUUID(ORIGINAL))t.putUUID(ORIGINAL,id);
            t.putInt(COUNT,Math.max(t.getInt(COUNT),team.size()));
            if(s.getVehicle() instanceof Soldier v)pair(s,v);
        }
        if(team.getFirst().level() instanceof ServerLevel l && l.getServer().isSameThread()){
            var ledger=of(l);
            for(var s:team)ledger.register(s);
        }
    }
    // An original 1.6 save knows the total, but may not yet have loaded every UUID.
    void register(Soldier s){
        var t=s.getPersistentData();
        if(!t.hasUUID(ORIGINAL))return;
        String key="Fallen"+t.getUUID(ORIGINAL);
        var r=data.getCompound(key);
        String name="u"+s.getUUID();
        if(r.contains(name))return;
        r.putBoolean(name,true);
        int base=Math.max(t.getInt(COUNT),r.getInt("base"));
        r.putInt("base",base);
        if(t.getBoolean("santalera:extra"))r.putInt("extras",r.getInt("extras")+1);
        data.put(key,r);setDirty();
    }
    static void reinforce(Soldier s,UUID id){
        var t=s.getPersistentData();
        if(t.hasUUID(ORIGINAL) || !(s.level() instanceof ServerLevel l) || !l.getServer().isSameThread())return;
        var ledger=of(l);
        int base=ledger.data.getCompound("Fallen"+id).getInt("base");
        if(base<=0)return;
        t.putUUID(ORIGINAL,id);t.putInt(COUNT,base);t.putBoolean("santalera:extra",true);
        ledger.register(s);
    }
    static void death(Soldier s,DamageSource source){
        if(!(s.level() instanceof ServerLevel l))return;
        UUID killer=null;
        if(source.getEntity() instanceof ServerPlayer p
            && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
            && (source.getDirectEntity()==p && source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)
                || source.getDirectEntity() instanceof Projectile shot && shot.getOwner()==p
                    && source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)))killer=p.getUUID();
        of(l).record(s,killer);
    }
    private boolean fallen(String key,UUID member,UUID killer,int expected,int index){
        var r=data.getCompound(key);
        if(r.contains("m"+member))return false;
        r.putBoolean("m"+member,true);
        r.putInt("dead",r.getInt("dead")+1);
        if(killer!=null)r.putBoolean("p"+killer,true);
        setDirty();
        if(r.getInt("dead")<expected){data.put(key,r);return false;}
        if(index<IDS.size())for(String k:r.getAllKeys())if(k.startsWith("p"))credit(UUID.fromString(k.substring(1)),index);
        data.remove(key);return true;
    }
    void record(Soldier s,UUID killer){
        var t=s.getPersistentData();
        if(t.getBoolean(DONE))return;
        t.putBoolean(DONE,true);
        if(killer!=null)for(int i=0;i<TYPES.size();i++)
            if(s.getType()==TYPES.get(i).get())credit(killer,i);
        if(killer!=null && s instanceof Ivory)for(int i=0;i<HOST.size();i++)
            if(s.getType()==HOST.get(i).get())credit(killer,15+i);
        if(t.hasUUID(RIDE))fallen("Ride"+t.getUUID(RIDE),s.getUUID(),killer,2,t.getInt(KIND));
        if(!t.hasUUID(ORIGINAL) || t.getInt(COUNT)<1)return;
        var id=t.getUUID(ORIGINAL);int unit=t.getInt("Company");
        if(unit<1 || unit>14)return;
        register(s);
        String key="Fallen"+id;
        var r=data.getCompound(key);
        if(fallen(key,s.getUUID(),killer,r.getInt("base")+r.getInt("extras"),unit>=8?14+unit:7+unit)){
            Orders.unpair(this,id);data.remove("Orders"+id);
        }
    }
}
