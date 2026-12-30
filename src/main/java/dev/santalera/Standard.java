package dev.santalera;

import net.minecraft.core.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.*;

final class Standard {
    static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(SantalEra.ID);
    static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,SantalEra.ID);
    static final java.util.List<java.util.function.Supplier<? extends Block>> poles=new java.util.ArrayList<>();
    static final java.util.function.Supplier<BlockEntityType<Pole>> TYPE=ENTITIES.register("standard",
        ()->BlockEntityType.Builder.of(Pole::new,poles.stream().map(java.util.function.Supplier::get).toArray(Block[]::new)).build(null));
    static final class Pole extends BlockEntity {
        Pole(BlockPos p,BlockState s){super(TYPE.get(),p,s);}
    }
    static DeferredItem<StandingAndWallBlockItem> register(int i){
        String name="standard_"+i;
        var base=BLOCKS.register(name,Standing::new);
        var side=BLOCKS.register("wall_"+name,Wall::new);
        poles.add(base);poles.add(side);
        return SantalEra.ITEMS.register(name,()->new StandingAndWallBlockItem(base.get(),side.get(),
            new Item.Properties().stacksTo(1),Direction.DOWN));
    }
    static abstract class Flag extends Block implements EntityBlock {
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Pole(p,s);}
        @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.ENTITYBLOCK_ANIMATED;}
        Flag(){super(Properties.of().strength(1).noCollission().noOcclusion().sound(SoundType.WOOD));}
        @Override protected BlockState updateShape(BlockState s,Direction d,BlockState n,LevelAccessor world,BlockPos p,BlockPos adjacent){
            return s.canSurvive(world,p)?s:Blocks.AIR.defaultBlockState();
        }
    }
    static final class Standing extends Flag {
        static final IntegerProperty ROT=BlockStateProperties.ROTATION_16;
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(ROT);}
        @Override protected boolean canSurvive(BlockState s,LevelReader l,BlockPos p){return l.getBlockState(p.below()).isSolid();}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            return defaultBlockState().setValue(ROT,RotationSegment.convertToSegment(c.getRotation()+180));
        }
        @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(ROT,r.rotate(s.getValue(ROT),16));}
        @Override protected BlockState mirror(BlockState s,Mirror m){return s.setValue(ROT,m.mirror(s.getValue(ROT),16));}
        @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return Block.box(4,0,4,12,16,12);}
    }
    static final class Wall extends Flag {
        static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACE);}
        @Override protected boolean canSurvive(BlockState s,LevelReader l,BlockPos p){
            return l.getBlockState(p.relative(s.getValue(FACE).getOpposite())).isSolid();
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            for(var d:c.getNearestLookingDirections())if(d.getAxis().isHorizontal()){
                var s=defaultBlockState().setValue(FACE,d.getOpposite());
                if(s.canSurvive(c.getLevel(),c.getClickedPos()))return s;
            }
            return null;
        }
        @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACE,r.rotate(s.getValue(FACE)));}
        @Override protected BlockState mirror(BlockState s,Mirror m){return s.setValue(FACE,m.mirror(s.getValue(FACE)));}
        @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
            return switch(s.getValue(FACE)){
                case NORTH -> Block.box(0,0,13,16,16,16);
                case SOUTH -> Block.box(0,0,0,16,16,3);
                case EAST -> Block.box(0,0,0,3,16,16);
                default -> Block.box(13,0,0,16,16,16);
            };
        }
    }
}
