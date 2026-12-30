package com.scpkorku.scp469;

import com.scpkorku.ModRegistry;
import com.scpkorku.casefile.EvidenceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/** Kulübenin blok araçları. Chunk'lar ayrı üretilir: rastgelelik yalnız konumdan ve tohumdan gelir. */
abstract class SitePiece extends StructurePiece {
    protected final long seed;
    protected final BlockPos center;

    protected SitePiece(StructurePieceType type, long seed, BlockPos center, BoundingBox box) {
        super(type, 0, box);
        this.seed = seed;
        this.center = center;
    }

    protected SitePiece(StructurePieceType type, CompoundTag tag) {
        super(type, tag);
        this.seed = tag.getLong("Seed");
        this.center = BlockPos.of(tag.getLong("Center"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putLong("Seed", seed);
        tag.putLong("Center", center.asLong());
    }

    protected float chance(int x, int y, int z) {
        long h = Mth.getSeed(x, y, z) ^ seed;
        h = h * 0x5DEECE66DL + 0xBL;
        return ((h ^ h >>> 21) >>> 8 & 0xFFFF) / 65536.0F;
    }

    protected static boolean put(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        BlockPos p = new BlockPos(x, y, z);
        return box.isInside(p) && level.setBlock(p, state, 2);
    }

    /** Ağaç, ot ve kar altındaki asıl zemin: üstünde durulan boşluğun yüksekliği. */
    protected static int soil(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
        while (p.getY() > level.getMinBuildHeight() + 4) {
            BlockState s = level.getBlockState(p.move(0, -1, 0));
            if (s.isAir() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.canBeReplaced() || s.getCollisionShape(level, p).isEmpty()
                    || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BEE_NEST)) continue;
            return p.getY() + 1;
        }
        return p.getY() + 1;
    }

    /** Bu sütundan geçen gövdeyi (kalın ladinlerde bitişik sütunlarla birlikte) kaldırır; yaprakları yerinde kalır. */
    protected static void uproot(WorldGenLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = y; k < y + 40 && level.getBlockState(p.set(x, k, z)).is(BlockTags.LOGS); k++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (level.getBlockState(p.set(x + dx, k, z + dz)).is(BlockTags.LOGS)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    /** Ormanın yosunlu kayaları: bu sütunda duranı kaldırır, gömülü dibini toprakla kapatır. */
    protected static void unrock(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, soil(level, x, z) - 1, z);
        int n = 0;
        for (; n < 6 && level.getBlockState(p).is(Blocks.MOSSY_COBBLESTONE); n++) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            p.move(0, -1, 0);
        }
        if (n >= 2) level.setBlock(p.move(0, 1, 0), Blocks.COARSE_DIRT.defaultBlockState(), 2);
    }

    protected static void feather(WorldGenLevel level, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        BlockState feather = ModRegistry.ANGEL_FEATHER.get().defaultBlockState(), here = level.getBlockState(p);
        if ((here.isAir() || here.canBeReplaced() && here.getFluidState().isEmpty()) && feather.canSurvive(level, p)) level.setBlock(p, feather, 2);
    }

    protected static void evidence(WorldGenLevel level, BoundingBox box, int x, int y, int z, String clue) {
        if (put(level, box, x, y, z, ModRegistry.EVIDENCE.get().defaultBlockState())
                && level.getBlockEntity(new BlockPos(x, y, z)) instanceof EvidenceBlockEntity e) e.set(Scp469.ID, clue);
    }
}
