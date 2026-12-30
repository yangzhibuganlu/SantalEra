package dev.santalera;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.ClipContext;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class Horn extends Item {
    static Runnable open=()->{};
    Horn(){super(new Properties().stacksTo(1));}
    @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand){
        if(p instanceof ServerPlayer sp){
            var selected=active.get(sp);
            if(selected==null)PacketDistributor.sendToPlayer(sp,new Choice(0));
            else if(p.isShiftKeyDown()){
                active.remove(sp);
                sp.displayClientMessage(Component.literal("已取消召唤"),true);
            }else if(Waves.confirm(sp,selected.center,selected.unit,selected.yaw))active.remove(sp);
            else sp.displayClientMessage(Component.literal("落点不可用，或已有军团正在集结"),true);
        }
        return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),l.isClientSide());
    }
    record Selection(int unit,BlockPos center,float yaw){}
    private static final java.util.Map<ServerPlayer,Selection> active=new java.util.WeakHashMap<>();
    private static final DustParticleOptions OK=new DustParticleOptions(new Vector3f(.42f,.95f,.68f),1.2f),
        NO=new DustParticleOptions(new Vector3f(1,.25f,.1f),1.2f);
    static void preview(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p))return;
        Patrol.retry(p);
        var selection=active.get(p);
        if(selection==null)return;
        if(!p.isAlive() || p.isSpectator() || !p.isHolding(SantalEra.CALL.get())){active.remove(p);return;}
        if(p.tickCount%5!=0)return;
        var l=p.serverLevel();
        var from=p.getEyePosition();
        var to=from.add(p.getViewVector(1).scale(48));
        BlockPos center=null;
        if(l.hasChunksAt(BlockPos.containing(from),BlockPos.containing(to))){
            var hit=l.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            var at=hit.getType()==HitResult.Type.MISS?BlockPos.containing(to):hit.getBlockPos();
            center=Waves.ground(l,at.getX(),at.getZ());
            if(!center.closerToCenterThan(p.position(),52))center=null;
        }
        float yaw=center==null?0:Waves.facing(center,p);
        var spots=center==null?null:Waves.plan(l,center,yaw,true,selection.unit);
        boolean ok=spots!=null && l.dimension()==Level.OVERWORLD && l.getDifficulty()!=Difficulty.PEACEFUL;
        active.put(p,new Selection(selection.unit,ok?center:null,yaw));
        if(center!=null){
            for(var slot:Formation.layout(selection.unit)){
                var offset=Formation.offset(yaw,slot.side(),slot.forward());
                int x=(int)Math.floor(center.getX()+.5+offset.x),z=(int)Math.floor(center.getZ()+.5+offset.z);
                if(!ok && l.hasChunkAt(new BlockPos(x,0,z)))l.sendParticles(p,NO,true,x+.5,Waves.ground(l,x,z).getY()+.12,z+.5,3,.1,.04,.1,0);
            }
            if(ok)for(var spot:spots){
                int y=Waves.ground(l,(int)Math.floor(spot.x),(int)Math.floor(spot.z)).getY();
                for(int i=0;i<4;i++)l.sendParticles(p,OK,true,spot.x+((i&1)-.5)*.6,y+.12,spot.z+((i>>1)-.5)*.6,1,.02,.02,.02,0);
            }
        }
        p.displayClientMessage(Component.translatable("company.santalera."+selection.unit).append(ok?"  ·  右键确认  ·  潜行右键取消":"  ·  请瞄准其他地面  ·  潜行右键取消"),true);
    }
    record Choice(int unit) implements CustomPacketPayload {
        static final Type<Choice> TYPE=new Type<>(SantalEra.id("horn"));
        static final StreamCodec<RegistryFriendlyByteBuf,Choice> CODEC=StreamCodec.composite(ByteBufCodecs.VAR_INT,Choice::unit,Choice::new);
        public Type<Choice> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent e){
        e.registrar("1").playBidirectional(Choice.TYPE,Choice.CODEC,(msg,ctx)->{
            if(ctx.flow().isClientbound()){open.run();return;}
            if(ctx.player() instanceof ServerPlayer p && p.isAlive() && !p.isSpectator()
                && p.isHolding(SantalEra.CALL.get()) && msg.unit>=1 && msg.unit<=14)
                active.put(p,new Selection(msg.unit,null,0));
        });
    }
}
