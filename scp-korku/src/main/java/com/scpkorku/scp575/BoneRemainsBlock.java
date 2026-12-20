package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import com.scpkorku.casefile.EvidenceBlock;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Kemik kalıntısı: SCP-575'in sindiremediği kemik ve dişlerden kalan ezilmiş toz. Yerde ince bir katman.
 * Yuvayı belli eder: üstüne basınca çatırdar, arada bir toz uçuşur. Kırılınca kemik tozu düşer.
 */
public class BoneRemainsBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

    public BoneRemainsBlock() {
        super(Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).noCollission().noOcclusion().instabreak()
                .sound(SoundType.BONE_BLOCK).replaceable().pushReaction(PushReaction.DESTROY));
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

    /** Sağ tıklayan eğilip bakar: geriye yalnız kemik kalmış (kanıt; kullanıcının kararı: kendiliğinden bulunmaz). */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && !p.isSpectator()) EvidenceBlock.inspect(p, "scp575", "bones");
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(14) == 0) {
            level.addParticle(ParticleTypes.WHITE_ASH, pos.getX() + random.nextDouble(), pos.getY() + 0.1,
                    pos.getZ() + random.nextDouble(), 0.0, 0.01, 0.0);
        }
    }

    public static boolean canPlaceAt(Level level, BlockPos pos) {
        BlockState here = level.getBlockState(pos);
        return here.isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    public static boolean place(Level level, BlockPos pos) {
        if (!canPlaceAt(level, pos)) return false;
        level.setBlockAndUpdate(pos, ModRegistry.BONE_REMAINS.get().defaultBlockState());
        return true;
    }

    public static int countNear(Level level, BlockPos center, int r, int ry) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-r, -ry, -r), center.offset(r, ry, r))) {
            if (level.getBlockState(p).is(ModRegistry.BONE_REMAINS.get())) n++;
        }
        return n;
    }

    /**
     * Yuvalar: oyuncu bir SCP-575 yapısındayken, görmediği zifiri karanlık köşelere yavaş yavaş kemik kalıntısı
     * birikir. Dikkatli oyuncu için uyarı işaretidir. Işığa (seviye 0'dan fazla) hiç konmaz.
     */
    public static void scatterNest(ServerLevel level, ServerPlayer player) {
        RandomSource r = level.random;
        for (int attempt = 0; attempt < 4; attempt++) {
            int dx = r.nextInt(21) - 10, dz = r.nextInt(21) - 10;
            if (dx * dx + dz * dz < 25) continue;
            BlockPos pos = player.blockPosition().offset(dx, r.nextInt(5) - 2, dz);
            for (int k = 0; k < 4 && !canPlaceAt(level, pos); k++) pos = pos.below();
            if (!canPlaceAt(level, pos) || Scp575.light(level, pos) > 0 || !CalciumTrap.inLiveHaunt(level, pos)) continue; // kapanda yakalandığı yapıda yuva büyümez
            if (countNear(level, pos, 3, 2) >= 5 || countNear(level, pos, 8, 3) >= 20) continue;
            place(level, pos);
            return;
        }
    }
}
