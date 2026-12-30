package dev.santalera;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import static dev.santalera.SantalEra.*;

public final class Outpost extends Structure {
    static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,ID);
    static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,ID);
    static final DeferredHolder<StructurePieceType,StructurePieceType> SITE=PIECES.register("settlement",()->(ctx,tag)->new Site(tag));
    static final DeferredHolder<StructurePieceType,StructurePieceType> ROAD=PIECES.register("approach",()->(ctx,tag)->new Road(tag));
    static final MapCodec<Outpost> VILLAGE_CODEC=simpleCodec(settings->new Outpost(settings,false));
    static final MapCodec<Outpost> CAMP_CODEC=simpleCodec(settings->new Outpost(settings,true));
    static final DeferredHolder<StructureType<?>,StructureType<Outpost>> VILLAGE=TYPES.register("zombie_village",()->()->VILLAGE_CODEC);
    static final DeferredHolder<StructureType<?>,StructureType<Outpost>> CAMP=TYPES.register("zombie_camp",()->()->CAMP_CODEC);
    final boolean military;
    Outpost(StructureSettings settings,boolean military){super(settings);this.military=military;}
    static void register(IEventBus bus){TYPES.register(bus);PIECES.register(bus);}
    @Override public StructureType<?> type(){return military?CAMP.get():VILLAGE.get();}
    static int company(RandomSource rng){return rng.nextInt(100)<12?4+rng.nextInt(4):1+rng.nextInt(3);}
    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c){
        if(c.heightAccessor() instanceof net.minecraft.server.level.ServerLevel l && l.dimension()!=Level.OVERWORLD)return Optional.empty();
        int x=c.chunkPos().getMiddleBlockX(),z=c.chunkPos().getMiddleBlockZ(), radius=military?26:24;
        int[] heights=new int[9];int n=0;
        for(int u:new int[]{-radius+2,0,radius-2})for(int v:new int[]{-radius+2,0,radius-2}){
            int y=c.chunkGenerator().getBaseHeight(x+u,z+v,Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState());
            if(y<c.chunkGenerator().getSeaLevel() || y+20>=c.heightAccessor().getMaxBuildHeight())return Optional.empty();
            heights[n++]=y;
        }
        Arrays.sort(heights);
        if(heights[8]-heights[0]>7)return Optional.empty();
        BlockPos origin=new BlockPos(x,heights[4],z);
        int turn=c.random().nextInt(4), roster=military?company(c.random()):0;
        long seed=c.random().nextLong();
        // Rotate a steep entrance toward a gentler approach. Retain the random choice on flat terrain.
        int direction=turn;
        if(military){
            int best=Integer.MAX_VALUE;
            for(int i=0;i<4;i++){
                int candidate=(turn+i)%4;
                int rise=0;
                for(int side:new int[]{0,-1,1,-3,3}){
                    BlockPos p=origin.offset(new BlockPos(side,0,radius+1).rotate(net.minecraft.world.level.block.Rotation.values()[candidate]));
                    int h=c.chunkGenerator().getBaseHeight(p.getX(),p.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState());
                    rise+=Math.abs(h-origin.getY())*(Math.abs(side)<2?4:1);
                }
                if(rise<best){direction=candidate;best=rise;}
                if(best==0)break;
            }
        }
        int facing=direction;
        return Optional.of(new GenerationStub(origin,b->{
            b.addPiece(new Site(origin,facing,roster,seed,radius));
            if(military){
                var rot=net.minecraft.world.level.block.Rotation.values()[facing];
                BlockPos end=origin.offset(new BlockPos(0,0,35).rotate(rot));
                int delta=c.chunkGenerator().getBaseHeight(end.getX(),end.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState())-origin.getY();
                b.addPiece(new Road(origin,rot,Math.clamp(delta,-4,4)));
            }
        }));
    }
    // Adjacent chunks can decorate across a chunk edge after our own decoration pass.
    // Only touch new surface foliage in this chunk. Loading an existing base never prunes it.
    static void trimCanopy(net.neoforged.neoforge.event.level.ChunkEvent.Load e){
        if(!e.isNewChunk() || !(e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk)
            || chunk.getLevel().dimension()!=Level.OVERWORLD)return;
        var here=chunk.getPos();
        for(var ref:chunk.getAllReferences().entrySet()){
            if(!(ref.getKey() instanceof Outpost outpost))continue;
            int radius=outpost.military?26:24;
            for(long packed:ref.getValue()){
                var source=new ChunkPos(packed);
                int cx=source.getMiddleBlockX(),cz=source.getMiddleBlockZ();
                for(int x=here.getMinBlockX();x<=here.getMaxBlockX();x++)
                for(int z=here.getMinBlockZ();z<=here.getMaxBlockZ();z++){
                    if(Math.abs(x-cx)>radius || Math.abs(z-cz)>radius)continue;
                    int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
                    int bottom=Math.max(chunk.getLevel().getSeaLevel(),top-17);
                    for(int y=top;y>=bottom;y--){
                        BlockPos p=new BlockPos(x,y,z);
                        var state=chunk.getBlockState(p);
                        if(state.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock
                           && !state.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT))
                            chunk.setBlockState(p,state.getFluidState().createLegacyBlock(),false);
                    }
                }
            }
        }
    }
    // The approach is an ordinary road. Only Site supplies a daylight boundary or occupants.
    static final class Road extends StructurePiece {
        final BlockPos origin;
        final net.minecraft.world.level.block.Rotation rotation;
        final int rise;
        Road(BlockPos origin,net.minecraft.world.level.block.Rotation rot,int rise){
            super(ROAD.get(),0,BoundingBox.fromCorners(origin.offset(new BlockPos(-4,-10,27).rotate(rot)),
                origin.offset(new BlockPos(4,17,34).rotate(rot))));
            this.origin=origin;rotation=rot;this.rise=rise;
        }
        Road(CompoundTag tag){
            super(ROAD.get(),tag);
            origin=BlockPos.of(tag.getLong("Origin"));rise=tag.getInt("Rise");
            rotation=net.minecraft.world.level.block.Rotation.values()[tag.getInt("Turn")];
        }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag tag){
            tag.putLong("Origin",origin.asLong());tag.putInt("Rise",rise);tag.putInt("Turn",rotation.ordinal());
        }
        @Override public void postProcess(WorldGenLevel world,StructureManager mgr,ChunkGenerator gen,RandomSource rng,
                BoundingBox clip,ChunkPos pos,BlockPos pivot){
            if(world.getLevel().dimension()!=Level.OVERWORLD)return;
            for(int z=27;z<=34;z++)for(int x=-4;x<=4;x++){
                var p=origin.offset(new BlockPos(x,0,z).rotate(rotation));
                if(!clip.isInside(p))continue;
                int y=rise*Math.max(0,z-30)/4;
                int top=world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,p.getX(),p.getZ())-origin.getY();
                for(int k=Math.max(-10,Math.min(top-1,y-3));k<y-1;k++)
                    world.setBlock(p.above(k),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),2);
                var surface=Math.abs(x)==4?net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE:
                    Masonry.TRACK[Math.floorMod(p.getX()*31+p.getZ()*13+x*z,Masonry.TRACK.length)];
                world.setBlock(p.above(y-1),surface.defaultBlockState(),2);
                for(int k=y;k<=17;k++){
                    var q=p.above(k);
                    if(!world.isEmptyBlock(q))world.setBlock(q,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),2);
                }
            }
        }
    }

    static final class Site extends StructurePiece {
        final int turn,roster;
        final long seed;
        final BlockPos origin;
        Site(BlockPos o,int t,int id,long seed,int r){
            super(SITE.get(),0,new BoundingBox(o.getX()-r,o.getY()-10,o.getZ()-r,o.getX()+r,o.getY()+17,o.getZ()+r));
            origin=o;turn=t;roster=id;this.seed=seed;
        }
        Site(CompoundTag tag){
            super(SITE.get(),tag);
            origin=BlockPos.of(tag.getLong("Origin"));turn=tag.getInt("Turn");roster=tag.getInt("Roster");seed=tag.getLong("Layout");
        }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag tag){
            tag.putLong("Origin",origin.asLong());tag.putInt("Turn",turn);tag.putInt("Roster",roster);tag.putLong("Layout",seed);
        }
        @Override public void postProcess(WorldGenLevel region,StructureManager mgr,ChunkGenerator gen,RandomSource rng,
                BoundingBox clip,ChunkPos pos,BlockPos pivot){
            if(region.getLevel().dimension()!=Level.OVERWORLD)return;
            new Masonry(this,region,clip).build();
        }
    }
}
