package com.scpkorku.scp469;

import com.scpkorku.ModRegistry;
import com.scpkorku.casefile.EvidenceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Kulübenin sundurmasında asılı, bezlere sarılmış çanı: vurunca boğuk bir tok ses. Kırınca içinden gerçek bir çan çıkar. */
public class MuffledBellBlock extends HorizontalDirectionalBlock {
    private static final VoxelShape SHAPE = Block.box(3.5, 0, 3.5, 12.5, 15, 12.5);

    public MuffledBellBlock() {
        super(Properties.of().mapColor(MapColor.WOOL).noOcclusion().strength(1.5F).sound(SoundType.WOOL));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && !p.isSpectator()) {
            level.playSound(null, pos, ModRegistry.SCP469_MUFFLED_BELL.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            EvidenceBlock.inspect(p, Scp469.ID, "bell");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
}
