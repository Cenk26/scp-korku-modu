package com.scpkorku.scp469;

import com.scpkorku.ModRegistry;
import com.scpkorku.casefile.EvidenceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Yere dökülmüş beyaz tüyler. Meleğe yaklaştıkça sıklaşır. Üstünden eğilmeden geçen hışırdatır: ses, en olmayacak
 * yerde. Sağ tıklayan eğilip bakar (kanıt).
 */
public class AngelFeatherBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

    public AngelFeatherBlock() {
        super(Properties.of().mapColor(MapColor.SNOW).noCollission().noOcclusion().instabreak()
                .sound(SoundType.WOOL).replaceable().pushReaction(PushReaction.DESTROY));
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity e) {
        if (!(level instanceof ServerLevel server) || !(e instanceof Player p) || p.isSpectator() || p.isShiftKeyDown() || p.getAbilities().flying) return;
        if (p.tickCount % 9 != 0 || p.position().distanceToSqr(p.xo, p.yo, p.zo) < 1.0E-4 && p.walkDist == p.walkDistO) return;
        server.playSound(null, pos, ModRegistry.SCP469_RUSTLE.get(), SoundSource.BLOCKS, 0.5F, 1.4F + server.random.nextFloat() * 0.3F);
        Angels.hear(server, p.position(), 0.03F, 34, p);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && !p.isSpectator()) EvidenceBlock.inspect(p, Scp469.ID, "feather");
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    static boolean place(Level level, BlockPos pos) {
        BlockState state = ModRegistry.ANGEL_FEATHER.get().defaultBlockState();
        BlockState here = level.getBlockState(pos);
        if (!(here.isAir() || here.canBeReplaced() && here.getFluidState().isEmpty()) || !state.canSurvive(level, pos)) return false;
        return level.setBlock(pos, state, 3);
    }

    /** Yakındaki ilk uygun yüksekliğe. */
    static void placeNear(Level level, BlockPos pos) {
        for (int i = 0; i < 6; i++) if (place(level, pos.below(i))) return;
    }
}
