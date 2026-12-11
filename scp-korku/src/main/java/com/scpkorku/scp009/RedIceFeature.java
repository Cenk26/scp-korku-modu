package com.scpkorku.scp009;

import com.mojang.serialization.Codec;
import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * SCP-009 yalnızca buzul ve kar biyomlarında, mağara girişlerinde, korumasız halde oluşur:
 * girişin tavanından Kırmızı Buz sarkıtları sarkar, zemininde küçük bir Kırmızı Buz öbeği olur.
 * Mağara ağzı = üstü taş/toprak/kar/buz ile kapalı bir hava boşluğu ve yanındaki sütun gökyüzüne açık.
 */
public class RedIceFeature extends Feature<NoneFeatureConfiguration> {
    private static final int MAX_DEPTH = 24;

    public RedIceFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        BlockPos origin = ctx.origin();
        RandomSource random = ctx.random();

        // Dünya oluşumunda origin chunk köşesidir; /place feature ile çağrılınca oyuncunun durduğu yer.
        boolean fromCommand = (origin.getX() & 15) != 0 || (origin.getZ() & 15) != 0;
        int baseX = fromCommand ? origin.getX() - 8 : origin.getX();
        int baseZ = fromCommand ? origin.getZ() - 8 : origin.getZ();

        List<BlockPos> mouths = new ArrayList<>();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                BlockPos m = findMouth(level, baseX + dx, baseZ + dz);
                if (m != null) mouths.add(m);
            }
        }
        if (mouths.isEmpty()) return fromCommand && placeHere(level, origin, random);

        BlockPos center = mouths.get(random.nextInt(mouths.size()));
        BlockState icicle = ModRegistry.RED_ICE_ICICLE.get().defaultBlockState();
        BlockState ice = ModRegistry.RED_ICE.get().defaultBlockState();
        boolean placed = false;

        // Girişin tavanından sarkıtlar (bazıları 2 blok uzun).
        for (BlockPos m : mouths) {
            if (Math.abs(m.getX() - center.getX()) > 4 || Math.abs(m.getZ() - center.getZ()) > 4
                    || Math.abs(m.getY() - center.getY()) > 3 || random.nextFloat() > 0.6F) continue;
            level.setBlock(m, icicle, 2);
            placed = true;
            BlockPos below = m.below();
            if (random.nextInt(3) == 0 && level.isEmptyBlock(below) && level.isEmptyBlock(below.below())) {
                level.setBlock(below, icicle, 2);
            }
        }

        // Girişin zemininde küçük bir Kırmızı Buz öbeği.
        int radius = 1 + random.nextInt(2);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                BlockPos floor = findFloor(level, center.offset(dx, 0, dz));
                if (floor != null && isCold(level, floor)) {
                    level.setBlock(floor, ice, 2);
                    placed = true;
                }
            }
        }
        return placed;
    }

    /**
     * /place feature için: yakında mağara ağzı yoksa doğrudan oyuncunun bulunduğu yere koyar.
     * Üstte 8 blok içinde tavan varsa altına sarkıtlar, ayağının altına küçük bir öbek.
     */
    private static boolean placeHere(WorldGenLevel level, BlockPos origin, RandomSource random) {
        BlockState icicle = ModRegistry.RED_ICE_ICICLE.get().defaultBlockState();
        BlockState ice = ModRegistry.RED_ICE.get().defaultBlockState();
        boolean placed = false;

        for (int up = 1; up <= 8; up++) {
            BlockPos c = origin.above(up);
            if (level.isEmptyBlock(c)) continue;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if ((dx != 0 || dz != 0) && random.nextFloat() > 0.4F) continue;
                    BlockPos ceil = c.offset(dx, 0, dz);
                    BlockPos spot = ceil.below();
                    if (level.getBlockState(ceil).isFaceSturdy(level, ceil, Direction.DOWN) && level.isEmptyBlock(spot)) {
                        level.setBlock(spot, icicle, 2);
                        placed = true;
                    }
                }
            }
            break;
        }

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos floor = findFloor(level, origin.offset(dx, 0, dz));
                if (floor != null) {
                    level.setBlock(floor, ice, 2);
                    placed = true;
                }
            }
        }
        return placed;
    }

    /** Sütundaki en üstteki tavan altı boşluğu; yanı gökyüzüne açıksa (mağara ağzı) döner. */
    @Nullable
    private static BlockPos findMouth(WorldGenLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
        int bottom = Math.max(top - MAX_DEPTH, level.getMinBuildHeight() + 8);
        for (int y = top - 2; y > bottom; y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (!level.isEmptyBlock(p)) continue;
            BlockPos up = p.above();
            BlockState ceiling = level.getBlockState(up);
            if (!isNaturalGround(ceiling) || !ceiling.isFaceSturdy(level, up, Direction.DOWN)) continue;
            if (!isCold(level, p)) return null;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x + d.getStepX(), z + d.getStepZ()) <= y) {
                    return p;
                }
            }
            return null; // kapalı mağara, giriş değil
        }
        return null;
    }

    /** Verilen hava noktasından aşağı inip zemin bloğunu bulur. */
    @Nullable
    private static BlockPos findFloor(WorldGenLevel level, BlockPos start) {
        for (int i = 0; i < 12; i++) {
            BlockPos p = start.below(i);
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            return isNaturalGround(s) || s.is(Blocks.SNOW) ? p : null;
        }
        return null;
    }

    private static boolean isNaturalGround(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SNOW)
                || s.is(BlockTags.ICE) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY);
    }

    private static boolean isCold(WorldGenLevel level, BlockPos pos) {
        return level.getBiome(pos).value().coldEnoughToSnow(pos);
    }
}
