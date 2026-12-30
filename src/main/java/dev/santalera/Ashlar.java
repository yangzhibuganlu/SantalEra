package dev.santalera;

import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import static dev.santalera.SantalEra.*;

final class Ashlar {
    static BlockBehaviour.Properties stone(){return BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS)
        .strength(1.5F,6).requiresCorrectToolForDrops();}
    static final DeferredBlock<Block> BRICK=Standard.BLOCKS.register("verdigris_bricks",()->new Block(stone()));
    static final DeferredBlock<StairBlock> STAIR=Standard.BLOCKS.register("verdigris_brick_stairs",()->new StairBlock(BRICK.get().defaultBlockState(),stone()));
    static final DeferredBlock<SlabBlock> SLAB=Standard.BLOCKS.register("verdigris_brick_slab",()->new SlabBlock(stone()));
    static final DeferredBlock<WallBlock> WALL=Standard.BLOCKS.register("verdigris_brick_wall",()->new WallBlock(stone().forceSolidOn()));
    static final java.util.List<DeferredItem<BlockItem>> ALL=java.util.List.of(
        ITEMS.registerSimpleBlockItem(BRICK),ITEMS.registerSimpleBlockItem(STAIR),
        ITEMS.registerSimpleBlockItem(SLAB),ITEMS.registerSimpleBlockItem(WALL));
    static void init(){}
}
