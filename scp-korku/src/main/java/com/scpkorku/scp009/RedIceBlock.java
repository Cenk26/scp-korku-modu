package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * SCP-009: Kırmızı Buz.
 * - Soğukta (karlı biyom ya da buz/kar yanında) sabittir; suya değince suyu kırmızı buza çevirir.
 * - Sıcakta buharlaşır: ateş/lav yanında hemen, ılık biyomlarda yavaş yavaş. Geriye zehirli kırmızı buhar kalır.
 * - Soğutucu yakınındaysa ne yayılır ne buharlaşır.
 * - Kırılırsa ya da patlarsa buhar bırakır. Güvenli taşımanın tek yolu: Numune Kabı.
 * - Üstünde yürüyen enfekte olur (koruyucu çizme hariç).
 */
public class RedIceBlock extends HalfTransparentBlock {

    public RedIceBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_RED)
                .friction(0.98F)
                .randomTicks()
                .strength(0.5F)
                .sound(SoundType.GLASS)
                .noOcclusion()
                .lightLevel(s -> 4)
                .pushReaction(PushReaction.BLOCK)
                .isValidSpawn((state, level, pos, type) -> false)
                .isRedstoneConductor((state, level, pos) -> false));
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!level.isClientSide && entity instanceof LivingEntity living) {
            Scp009.contact(living);
        }
        super.stepOn(level, pos, state, entity);
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (Scp009.isContained(level, pos)) return;
        if (evaporateIfUnstable(level, pos, random, 2.5F)) return;
        if (!level.getGameRules().getBoolean(ModRegistry.RULE_SCP009_SPREAD)) return;

        for (Direction dir : Direction.values()) {
            BlockPos n = pos.relative(dir);
            if (random.nextFloat() < 0.4F && isConvertibleWater(level.getBlockState(n))) {
                level.setBlockAndUpdate(n, defaultBlockState());
            }
        }
    }

    /**
     * Sıcakta buharlaşma: ateş/lav yanında kesin, ılık biyomda %50 ihtimalle.
     * Buharlaştıysa bloğu kaldırır, kırmızı buhar bırakır ve true döner.
     */
    public static boolean evaporateIfUnstable(ServerLevel level, BlockPos pos, RandomSource random, float vaporRadius) {
        boolean evaporate = isHot(level, pos) || (!isCold(level, pos) && random.nextFloat() < 0.5F);
        if (!evaporate) return false;
        level.removeBlock(pos, false);
        Scp009.releaseVapor(level, pos, vaporRadius, 20 * 20);
        return true;
    }

    private static boolean isConvertibleWater(BlockState s) {
        if (!s.getFluidState().is(FluidTags.WATER)) return false;
        return s.getBlock() instanceof LiquidBlock
                || s.is(Blocks.BUBBLE_COLUMN)
                || s.is(Blocks.SEAGRASS) || s.is(Blocks.TALL_SEAGRASS)
                || s.is(Blocks.KELP) || s.is(Blocks.KELP_PLANT);
    }

    public static boolean isCold(Level level, BlockPos pos) {
        if (level.getBiome(pos).value().coldEnoughToSnow(pos)) return true;
        for (Direction dir : Direction.values()) {
            BlockState s = level.getBlockState(pos.relative(dir));
            if (s.is(BlockTags.ICE) || s.is(BlockTags.SNOW)) return true;
        }
        return false;
    }

    public static boolean isHot(Level level, BlockPos pos) {
        if (level.dimensionType().ultraWarm()) return true;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.FIRE) || s.is(Blocks.LAVA) || s.is(Blocks.MAGMA_BLOCK)
                    || (s.is(BlockTags.CAMPFIRES) && s.getValue(CampfireBlock.LIT))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel server && !player.isCreative()) {
            Scp009.releaseVapor(server, pos, 3.0F, 30 * 20);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void wasExploded(Level level, BlockPos pos, Explosion explosion) {
        if (level instanceof ServerLevel server) {
            Scp009.releaseVapor(server, pos, 4.0F, 40 * 20);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(5) == 0) {
            level.addParticle(Scp009.RED_DUST,
                    pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(),
                    0.0, 0.0, 0.0);
        }
    }
}
