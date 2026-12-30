package com.scpkorku.scp469;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Çancının kulübesi: tek göz oda, önü açık, kapısı sökülmüş. Sundurmanın kirişinde bezlere sarılı çan asılı; dipte, yüzü
 * girişe dönük, melek oturur. Biraz ötede onu gözlemiş Vakıf ekibinin sönmüş ocağı.
 *
 * <p>Yerel eksenler: u girişe bakınca sağa, v girişten içeriye; duvarlar u=±3, v=0 ve v=6, döşeme y=0'ın altında.</p>
 */
public class AngelHutPiece extends SitePiece {
    private static final Direction[] SIDE = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int REACH = 30, WALL = 4;

    private final int side;
    private final Direction in, right;
    private final BlockPos door;

    AngelHutPiece(long seed, BlockPos center, int side) {
        super(ModRegistry.FALLEN_ANGEL_HUT.get(), seed, center, new BoundingBox(center.getX() - REACH, center.getY() - 14, center.getZ() - REACH,
                center.getX() + REACH, center.getY() + 40, center.getZ() + REACH));
        this.side = side;
        in = SIDE[side & 3];
        right = in.getClockWise();
        door = center.relative(in.getOpposite(), 3);
    }

    public AngelHutPiece(CompoundTag tag) {
        super(ModRegistry.FALLEN_ANGEL_HUT.get(), tag);
        side = tag.getInt("Side");
        in = SIDE[side & 3];
        right = in.getClockWise();
        door = center.relative(in.getOpposite(), 3);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super.addAdditionalSaveData(ctx, tag);
        tag.putInt("Side", side);
    }

    private BlockPos at(int u, int y, int v) {
        return door.relative(right, u).relative(in, v).above(y);
    }

    private float chance(BlockPos p) {
        return chance(p.getX(), p.getY(), p.getZ());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        if (Math.abs(chunk.getMiddleBlockX() - center.getX()) <= 20 && Math.abs(chunk.getMiddleBlockZ() - center.getZ()) <= 20) new Hut(level, box).build();
        path(level, box);
        prune(level, box);
        camp(level, box);
        for (int x = Math.max(box.minX(), center.getX() - REACH); x <= Math.min(box.maxX(), center.getX() + REACH); x++) {
            for (int z = Math.max(box.minZ(), center.getZ() - REACH); z <= Math.min(box.maxZ(), center.getZ() + REACH); z++) scatter(level, x, z);
        }
        BlockPos seat = at(0, 0, 4);
        if (!box.isInside(seat)) return;
        AngelEntity angel = ModRegistry.ANGEL.get().create(level.getLevel());
        if (angel == null) return;
        angel.setVoices(3 + (int) (chance(3, 2, 1) * 2)); // çancı ve ev halkı
        angel.setSize(2.0F);
        angel.waitAtHome();
        angel.moveTo(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5, in.getOpposite().toYRot(), 0);
        level.addFreshEntityWithPassengers(angel);
    }

    /** Kulübeye yaklaştıkça sıklaşan tüyler. */
    private void scatter(WorldGenLevel level, int x, int z) {
        int u = (x - door.getX()) * right.getStepX() + (z - door.getZ()) * right.getStepZ(), v = (x - door.getX()) * in.getStepX() + (z - door.getZ()) * in.getStepZ();
        boolean inside = Math.abs(u) < 3 && v > 0 && v < 6;
        double d = Math.hypot(u, v < 0 ? v : Math.max(0, v - 4) * 1.4);
        if (chance(x, 11, z) > (inside ? 0.42 : 0.30 * Math.exp(-d / 8.5))) return;
        if (Math.abs(u) <= 3 && v >= 0 && v <= 6 && !inside) return;
        feather(level, x, inside ? door.getY() : soil(level, x, z), z);
    }

    /** Girişe gelen unutulmuş patika: üstündeki gövdeler ve alçak dallar yok, kulübenin ağzı uzaktan seçilir. */
    private void path(WorldGenLevel level, BoundingBox box) {
        for (int v = -3; v >= -21; v--) {
            int bend = bend(v);
            for (int u = -2; u <= 2; u++) {
                BlockPos p = at(u + bend, 0, v);
                if (!box.isInside(p.atY(box.minY() + 1))) continue;
                unrock(level, p.getX(), p.getZ());
                int y = soil(level, p.getX(), p.getZ());
                uproot(level, p.getX(), y, p.getZ());
                boolean trodden = Math.abs(u) <= 1;
                clearLow(level, p.getX(), y + (trodden ? 0 : 1), p.getZ(), trodden ? 7 : 5);
                float c = chance(p.getX(), 21, p.getZ());
                if (trodden && c < 0.7F && level.getBlockState(p.atY(y - 1)).is(BlockTags.DIRT)) {
                    put(level, box, p.getX(), y - 1, p.getZ(), (c < 0.45F ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT).defaultBlockState());
                }
            }
        }
    }

    /** Gözlem yeri patikanın hangi yanında. */
    private int hand() {
        return chance(7, 7, 7) < 0.5F ? -1 : 1;
    }

    private int bend(int v) {
        return (int) Math.round(1.6 * Math.sin((v + 3) * 0.16 + side) - 1.6 * Math.sin(side));
    }

    /**
     * Kulübenin ağzını ve patikayı kapatan dalları budar. Komşu chunk'ın ağaçları sonradan buraya taşar: her chunk kendi
     * on blok çevresini de temizler.
     */
    private void prune(WorldGenLevel level, BoundingBox box) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int v = -21; v <= 7; v++) {
            int half = v >= -9 ? 4 : 2, off = v >= -9 ? 0 : bend(v), left = off - half, right0 = off + half;
            if (v >= -17 && v <= -11) { // patikadan gözlem yeri de görünsün
                if (hand() > 0) right0 = 13;
                else left = -13;
            }
            for (int u = left; u <= right0; u++) {
                BlockPos c = at(u, 0, v);
                if (c.getX() < box.minX() - 10 || c.getX() > box.maxX() + 10 || c.getZ() < box.minZ() - 10 || c.getZ() > box.maxZ() + 10) continue;
                int from = v >= -2 ? door.getY() : soil(level, c.getX(), c.getZ()), high = v >= -2 ? 10 : v >= -9 ? 7 : 5;
                for (int y = from; y < from + high; y++) {
                    if (level.getBlockState(p.set(c.getX(), y, c.getZ())).is(BlockTags.LEAVES)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    // ---------------------------------------------------------------- gözlem yeri

    /** Vakıf ekibi buradan izlemiş: sönmüş ateş, oturdukları kütük, panel dolu fıçı, yarım kalmış not. */
    private void camp(WorldGenLevel level, BoundingBox box) {
        int hand = hand();
        for (int u = -3; u <= 4; u++) {
            for (int v = -17; v <= -11; v++) {
                BlockPos p = at(hand * (9 + u), 0, v);
                if (!box.isInside(p.atY(box.minY() + 1))) continue;
                unrock(level, p.getX(), p.getZ());
                uproot(level, p.getX(), soil(level, p.getX(), p.getZ()), p.getZ());
            }
        }
        spot(level, box, hand * 9, -14, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false).setValue(CampfireBlock.FACING, in));
        for (int k = -1; k <= 1; k++) spot(level, box, hand * 9 + k, -16, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis()));
        BlockPos barrel = spot(level, box, hand * 11, -15, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        if (barrel != null) {
            RandomizableContainerBlockEntity.setLootTable(level, RandomSource.create(seed ^ barrel.asLong()), barrel, new ResourceLocation(ScpKorku.MODID, "chests/angel_camp"));
        }
        BlockPos table = spot(level, box, hand * 11, -14, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        if (table != null) evidence(level, box, table.getX(), table.getY() + 1, table.getZ(), "room");
    }

    private BlockPos spot(WorldGenLevel level, BoundingBox box, int u, int v, BlockState s) {
        BlockPos p = at(u, 0, v);
        if (!box.isInside(p.atY(box.minY() + 1))) return null;
        int y = soil(level, p.getX(), p.getZ());
        uproot(level, p.getX(), y, p.getZ());
        clearLow(level, p.getX(), y, p.getZ(), 2);
        put(level, box, p.getX(), y, p.getZ(), s);
        return p.atY(y);
    }

    private static void clearLow(WorldGenLevel level, int x, int y, int z, int high) {
        for (int k = 0; k < high; k++) {
            BlockPos p = new BlockPos(x, y + k, z);
            if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    // ---------------------------------------------------------------- kulübe

    private final class Hut {
        private final WorldGenLevel level;
        private final BoundingBox box;

        Hut(WorldGenLevel level, BoundingBox box) {
            this.level = level;
            this.box = box;
        }

        private void set(int u, int y, int v, BlockState s) {
            BlockPos p = at(u, y, v);
            if (box.isInside(p)) level.setBlock(p, s, 2);
        }

        private void set(int u, int y, int v, Block b) {
            set(u, y, v, b.defaultBlockState());
        }

        void build() {
            for (int u = -4; u <= 4; u++) {
                for (int v = -9; v < 0; v++) if (box.isInside(at(u, 0, v).atY(box.minY() + 1))) unrock(level, at(u, 0, v).getX(), at(u, 0, v).getZ());
            }
            for (int u = -5; u <= 5; u++) for (int v = -4; v <= 8; v++) ground(u, v);
            for (int u = -3; u <= 3; u++) {
                for (int v = 0; v <= 6; v++) {
                    boolean edge = Math.abs(u) == 3 || v == 0 || v == 6, corner = Math.abs(u) == 3 && (v == 0 || v == 6);
                    float c = chance(at(u, -1, v));
                    set(u, -1, v, edge ? c < 0.6F ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE : c < 0.14F ? Blocks.COARSE_DIRT : Blocks.SPRUCE_PLANKS);
                    for (int y = 0; y < WALL; y++) {
                        if (corner) set(u, y, v, Blocks.SPRUCE_LOG);
                        else if (edge) set(u, y, v, plank(u, y, v));
                        else set(u, y, v, y == 0 && chance(at(u, 0, v)) < 0.45F ? Blocks.GRAY_CARPET : Blocks.AIR);
                    }
                }
            }
            for (int u = -1; u <= 1; u++) for (int y = 0; y < 3; y++) set(u, y, 0, y == 0 && u == 0 ? Blocks.GRAY_CARPET : Blocks.AIR);
            for (int u = -1; u <= 1; u++) set(u, 3, 0, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis()));
            roof();
            porch();
            inside();
        }

        /** Yer yer çürüyüp düşmüş tahtalar: aralarından içerideki solgunluk seçilir. */
        private Block plank(int u, int y, int v) {
            float c = chance(at(u, y, v));
            if (y > 0 && y < 3 && c < 0.07F) return Blocks.AIR;
            return c < 0.62F ? Blocks.SPRUCE_PLANKS : c < 0.82F ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.DARK_OAK_PLANKS;
        }

        /** Altını doldurur, üstünü boşaltır. Gövdeler kalkar ama yüksekteki yapraklar kalır: tepesi kapalı, içerisi karanlık. */
        private void ground(int u, int v) {
            BlockPos p = at(u, 0, v);
            if (!box.isInside(p.atY(box.minY() + 1))) return;
            int soil = soil(level, p.getX(), p.getZ()), floor = door.getY();
            boolean in = Math.abs(u) <= 3 && v >= 0 && v <= 6, near = Math.abs(u) <= 4 && v >= -2 && v <= 7;
            uproot(level, p.getX(), soil, p.getZ());
            if (near) {
                for (int y = in ? floor : Math.max(soil, floor); y < floor + 10; y++) clearLow(level, p.getX(), y, p.getZ(), 1);
                if (soil > floor) {
                    for (int y = floor; y < soil; y++) clearLow(level, p.getX(), y, p.getZ(), 1);
                    if (!in) put(level, box, p.getX(), floor - 1, p.getZ(), Blocks.PODZOL.defaultBlockState());
                }
            }
            if (in) {
                for (int y = floor - 2; y >= floor - 9 && y >= soil - 1; y--) put(level, box, p.getX(), y, p.getZ(), Blocks.COBBLESTONE.defaultBlockState());
            } else if (near && v < 0 && soil < floor) { // sundurma havada kalmasın
                for (int y = floor - 1; y >= soil - 1 && y >= floor - 6; y--) put(level, box, p.getX(), y, p.getZ(), Blocks.COARSE_DIRT.defaultBlockState());
            } else if (near && Math.abs(u) <= 1 && v < 0 && level.getBlockState(at(u, -1, v)).is(BlockTags.DIRT)) {
                put(level, box, p.getX(), floor - 1, p.getZ(), Blocks.COARSE_DIRT.defaultBlockState());
            }
        }

        private void roof() {
            BlockState stair = Blocks.DARK_OAK_STAIRS.defaultBlockState();
            for (int u = -4; u <= 4; u++) {
                for (int k = 0; k <= 4; k++) {
                    int y = WALL - 1 + k;
                    if (k < 4) {
                        if (chance(at(u, y, k - 1)) > 0.05F || k == 0) set(u, y, k - 1, stair.setValue(StairBlock.FACING, in));
                        if (chance(at(u, y, 7 - k)) > 0.05F || k == 0) set(u, y, 7 - k, stair.setValue(StairBlock.FACING, in.getOpposite()));
                    } else {
                        set(u, y, 3, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                    }
                    if (Math.abs(u) == 3) for (int v = k; v <= 6 - k; v++) if (k > 0 && k < 4) set(u, y, v, plank(u, y, v));
                }
            }
        }

        /** Sundurma; kirişin dışarı taşan ucunda çan asılı. */
        private void porch() {
            for (int u = -2; u <= 2; u += 4) {
                for (int y = 0; y < 3; y++) set(u, y, -2, Blocks.SPRUCE_FENCE);
                set(u, 3, -2, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis()));
            }
            for (int u = -1; u <= 3; u++) if (u != 2) set(u, 3, -2, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis()));
            for (int u = -2; u <= 3; u++) set(u, 4, -2, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            set(3, 2, -2, ModRegistry.MUFFLED_BELL.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in.getOpposite()));
        }

        private void inside() {
            BlockState bed = Blocks.GRAY_BED.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in.getOpposite());
            set(2, 0, 2, bed.setValue(BedBlock.PART, BedPart.FOOT));
            set(2, 0, 1, bed.setValue(BedBlock.PART, BedPart.HEAD));
            set(-2, 0, 1, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
            set(-2, 1, 1, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, false));
            set(-2, 3, 5, Blocks.COBWEB);
            set(2, 3, 5, Blocks.COBWEB);
            set(2, 4, 2, Blocks.COBWEB);
        }
    }
}
