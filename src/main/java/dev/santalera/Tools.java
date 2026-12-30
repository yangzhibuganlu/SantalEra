package dev.santalera;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import static dev.santalera.SantalEra.*;

final class Tools {
    static final String[] ACTIONS={"恢复自主","原地待命","附近游荡","编队巡游","原地防守","主动进攻","近战追击","驻定射击","寻盾射击","贴身护卫"};
    static final String[] HATES={"正常","无差别攻击","仅不攻击同种"};
    static final int BEGIN=10,LEFT=11,RIGHT=12,DROP=13,START=14,CANCEL=15,MODE=16,
        RESET=17,ALL=18,LEAVE=19,STATE=20,HOSTILITY=21;
    static Consumer<CompoundTag> open=t->{};
    record Show(CompoundTag data) implements CustomPacketPayload {
        static final Type<Show> TYPE=new Type<>(id("show"));
        static final StreamCodec<RegistryFriendlyByteBuf,Show> CODEC=StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG,Show::data,Show::new);
        public Type<Show> type(){return TYPE;}
    }
    record Pick(int mob,int tool,int option,int flags) implements CustomPacketPayload {
        static final Type<Pick> TYPE=new Type<>(id("pick"));
        static final StreamCodec<RegistryFriendlyByteBuf,Pick> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Pick::mob,ByteBufCodecs.VAR_INT,Pick::tool,
            ByteBufCodecs.VAR_INT,Pick::option,ByteBufCodecs.VAR_INT,Pick::flags,Pick::new);
        public Type<Pick> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent e){
        e.registrar("2").playToClient(Show.TYPE,Show.CODEC,(msg,ctx)->open.accept(msg.data))
            .playToServer(Pick.TYPE,Pick.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p)choose(p,msg);});
    }
    static boolean allowed(ServerPlayer p){return !p.isSpectator() && p.isAlive() && (p.isCreative() || p.hasPermissions(2));}
    static boolean officer(Mob m){return m instanceof Soldier s && Formation.leader(s) && Formation.member(s);}
    static void note(ServerPlayer p,String text){p.displayClientMessage(Component.literal(text),true);}
    static void book(ServerPlayer p){
        Ledger.inventory(p);
        var t=Ledger.of(p.serverLevel()).view(p.getUUID(),p.isCreative());
        t.putDouble("bows",BOW_RATE.get());
        PacketDistributor.sendToPlayer(p,new Show(t));
    }
    private static final class Session {
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        UUID focus;
        int serial;
        BattleDraft draft;
        Session(ServerPlayer p){dimension=p.level().dimension();}
    }
    private static final Map<ServerPlayer,Session[]> sessions=new WeakHashMap<>();
    private static Session session(ServerPlayer p,int tool){
        var pair=sessions.computeIfAbsent(p,k->new Session[2]);
        var session=pair[tool-1];
        if(session==null || session.dimension!=p.level().dimension())session=pair[tool-1]=new Session(p);
        return session;
    }
    static final class Staff extends net.minecraft.world.item.Item {
        final int tool;
        Staff(int tool){super(new Properties().stacksTo(1));this.tool=tool;}
        @Override public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(
            net.minecraft.world.level.Level l,net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand){
            if(player instanceof ServerPlayer p && allowed(p)){
                var session=session(p,tool);
                if(session.draft!=null)show(p,session,tool,null,"");
                else note(p,tool==1?"请右击要调节的生物":"请右击在任军团领队");
            }
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),l.isClientSide());
        }
    }
    static void click(PlayerInteractEvent.EntityInteractSpecific e){
        if(!(e.getItemStack().getItem() instanceof Staff staff) || !(e.getTarget() instanceof LivingEntity target))return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        if(!allowed(p)){note(p,"仅创造玩家或管理员可操作");return;}
        int tool=staff.tool;
        var session=session(p,tool);
        if(!target.isAlive() || !p.hasLineOfSight(target) || !p.canInteractWithEntity(target,1))return;
        if(tool==2 && (!(target instanceof Mob m) || !officer(m))){note(p,"军团调节手杖仅对在任领队生效");return;}
        if(!BattleDraft.actor(target) && (session.draft==null || !session.draft.accepts(target,false))){
            note(p,"请选择存活且有 AI 的生物");return;
        }
        show(p,session,tool,target,"");
    }
    private static int sequence;
    private static void show(ServerPlayer p,Session session,int tool,LivingEntity v,String error){
        var t=new CompoundTag();t.putInt("tool",tool);t.putInt("token",session.serial=++sequence);
        session.focus=v==null?null:v.getUUID();
        t.putString("error",error);
        if(v!=null){
            t.putString("who",(tool==2?Component.translatable("company.santalera."+((Soldier)v).standard()):v.getName()).getString()+" #"+v.getId());
        }
        var draft=session.draft;
        if(draft==null && v instanceof Mob m){
            var g=Orders.group(m);var mode=Orders.resolve(m);
            t.putInt("action",tool==2?g.getInt(Orders.ACT):mode.action());
            t.putInt("hate",tool==2?g.getInt(Orders.HATE):mode.hate());
            var opponents=tool==2?Orders.opponents(g):mode.duel();
            t.putInt("enemies",opponents==null?0:opponents.size());
            t.putBoolean("member",Orders.squad(m)!=null);
        }else if(draft!=null){
            t.putBoolean("draft",true);t.putBoolean("mutual",draft.mutual);t.putBoolean("clear",draft.clear);
            t.putBoolean("left",v!=null && draft.accepts(v,true));
            t.putBoolean("right",v!=null && draft.accepts(v,false));
            int i=0;
            for(var row:draft.roster.values()){
                t.putString("row"+i,row.name());t.putBoolean("a"+i,row.left());i++;
            }
            t.putInt("size",i);
        }
        PacketDistributor.sendToPlayer(p,new Show(t));
    }
    static void choose(ServerPlayer p,Pick msg){
        int i=msg.option,tool=msg.tool;
        if(tool==0){
            if(p.isAlive() && p.isHolding(BOOK.get()) && i>=1 && i<=999 && (msg.flags==0 || msg.flags==1)){
                var item=ItemIndex.PAGES.get(i);
                var ledger=Ledger.of(p.serverLevel());
                if(item==null && i>Ledger.IDS.size())return;
                if(!Ledger.known(ledger.view(p.getUUID(),p.isCreative()),item==null?i-1:i))return;
                ledger.bookmark(p.getUUID(),item==null?Ledger.IDS.get(i-1):item.bookmark(),msg.flags==1);
            }
            return;
        }
        if(!allowed(p) || tool<1 || tool>2 || !p.isHolding(tool==1?MOTION.get():HATE.get()))return;
        var s=session(p,tool);
        if(s.serial==0 || s.serial!=msg.mob)return;
        s.serial=0;
        boolean team=tool==2;
        var v=s.focus==null?null:p.serverLevel().getEntity(s.focus);
        var draft=s.draft;
        if(draft!=null){
            String error="";
            switch(i){
                case CANCEL->{s.draft=null;note(p,"已取消本次编组");return;}
                case START->{
                    error=draft.start(p.serverLevel());
                    if(error==null){s.draft=null;note(p,team || draft.mutual?"双方已同时开战":"已指派甲方攻击乙方");return;}
                }
                case MODE->{if(team)draft.clear=!draft.clear;else draft.mutual=!draft.mutual;}
                case DROP->{
                    int idx=msg.flags;
                    if(idx>=0 && idx<draft.roster.size())draft.roster.remove(new ArrayList<>(draft.roster.keySet()).get(idx));
                }
                case LEFT,RIGHT->{
                    if(!(v instanceof LivingEntity mob) || !p.canInteractWithEntity(mob,1) || !p.hasLineOfSight(mob)
                            || !draft.add(mob,i==LEFT))error="对象已移开或失效，请重新右击";
                }
                default->{return;}
            }
            show(p,s,tool,null,error);return;
        }
        if(!(v instanceof Mob m) || !BattleDraft.actor(m) || !p.canInteractWithEntity(m,1)
                || !p.hasLineOfSight(m) || team && !officer(m)){note(p,"对象已离开或失效");return;}
        if(i==BEGIN){
            var next=new BattleDraft(team);next.clear=team && msg.flags==1;
            if(next.add(m,true)){s.draft=next;show(p,s,tool,null,"");}
            return;
        }
        if(!team){
            if(i!=RESET && i!=ALL)return;
            Orders.individual(m,i==RESET?Orders.AUTO:Orders.ALL,Set.of());
            note(p,i==RESET?"已恢复常态，军团成员重新听令":"个体 · 无差别攻击");return;
        }
        if(i==LEAVE){
            Orders.unpair(Ledger.of(p.serverLevel()),Orders.squad(m));note(p,"本团已退出对阵");return;
        }
        int mode=msg.flags&255;
        if(i==STATE && mode<=5 || i==HOSTILITY && mode<=2){
            Orders.apply(m,true,i==STATE?Orders.ACT:Orders.HATE,mode,(msg.flags&256)!=0);
            note(p,"全军 · "+(i==HOSTILITY && mode==1?"无差别攻击团外目标":(i==STATE?ACTIONS:HATES)[mode]));
        }
    }
}
