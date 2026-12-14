package com.scpkorku.scp1861;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Denizaltının içinde su seviyesi sekizde birlik adımlarla yükselen bloklar. Su akmaz, yayılmaz, kendi kendine
 * değişmez: seviyeyi yalnızca {@link Voyage} belirler.
 */
public class InteriorBlock extends Block {
    /** 0 kuru, 8 ağzına kadar su. */
    public static final IntegerProperty FLOOD = IntegerProperty.create("flood", 0, 8);

    public InteriorBlock(BlockBehaviour.Properties props) {
        super(props);
        registerDefaultState(defaultBlockState().setValue(FLOOD, 0));
    }

    /** Kırılmaz, düşürmez, içi boş. */
    static BlockBehaviour.Properties fixture() {
        return Properties.of().strength(-1.0F, 3600000.0F).noLootTable().noOcclusion();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FLOOD);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        int f = state.getValue(FLOOD);
        return f == 0 ? Fluids.EMPTY.defaultFluidState() : f == 8 ? Fluids.WATER.getSource(false) : Fluids.WATER.getFlowing(f, false);
    }

    /** Yalnızca su. */
    public static final class Flood extends InteriorBlock {
        public Flood() {
            super(fixture().noCollission().replaceable());
        }

        @Override
        public RenderShape getRenderShape(BlockState state) {
            return RenderShape.INVISIBLE;
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return Shapes.empty();
        }
    }

    /** Tavandaki kafesli lamba. Su değince söner. */
    public static final class Lamp extends InteriorBlock {
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        private static final VoxelShape SHAPE = box(4, 10, 4, 12, 16, 12);

        public Lamp() {
            super(fixture().lightLevel(s -> s.getValue(LIT) ? 13 : 0));
            registerDefaultState(defaultBlockState().setValue(LIT, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LIT);
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return SHAPE;
        }
    }

    /** Bir yüzeye dayanan parça (boru, merdiven, kapak). {@link #FACING} dayandığı yüzeyden odaya bakar. */
    public static final class Fitting extends InteriorBlock {
        public static final DirectionProperty FACING = BlockStateProperties.FACING;
        private final VoxelShape[] shapes = new VoxelShape[6];

        /** @param depth yüzeyden ne kadar çıkar (1/16 blok); from-to dikey aralık */
        public Fitting(int depth, int from, int to) {
            super(fixture());
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
            shapes[Direction.DOWN.ordinal()] = box(0, 16 - depth, 0, 16, 16, 16);
            shapes[Direction.UP.ordinal()] = box(0, 0, 0, 16, depth, 16);
            shapes[Direction.NORTH.ordinal()] = box(0, from, 16 - depth, 16, to, 16);
            shapes[Direction.SOUTH.ordinal()] = box(0, from, 0, 16, to, depth);
            shapes[Direction.WEST.ordinal()] = box(16 - depth, from, 0, 16, to, 16);
            shapes[Direction.EAST.ordinal()] = box(0, from, 0, depth, to, 16);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FACING);
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return shapes[state.getValue(FACING).ordinal()];
        }
    }
}
