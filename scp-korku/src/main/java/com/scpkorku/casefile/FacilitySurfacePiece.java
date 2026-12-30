package com.scpkorku.casefile;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;

/**
 * Tesisin yüzeydeki tek izi (kullanıcının isteği: gizli, keşfedilmesi gereken bir yer): tel örgülü bir bahçede küçük,
 * eski bir "pompa istasyonu". Vakıf amblemi yok. İçinde çalışmayan asansörün şaftı ve çevresinde dönen merdiven,
 * tesisin girişine iner. Uzakta iki havalandırma bacası da var: ızgarası kırılırsa merdivenle aşağıya, test odasına ve
 * jeneratöre inilir.
 */
public class FacilitySurfacePiece extends FacilityBuilder {
    /** İstasyonun duvarları: şaftın dış duvarlarıyla aynı. */
    private static final int X0 = FacilityPlan.SHAFT_X - 1, X1 = FacilityPlan.SHAFT_X + 11, Z0 = FacilityPlan.SHAFT_Z - 1, Z1 = FacilityPlan.SHAFT_Z + 11;
    /** Bahçenin tel örgüsü. */
    private static final int YX0 = 61, YX1 = 87, YZ0 = -9, YZ1 = 19;
    /** Havalandırma bacaları: {x, z, odanın yüksekliği}; merdiveni batısındaki (1) ya da doğusundaki (-1) duvara tutunur. */
    private static final int[][] VENTS = {{27, 52, 8, 1}, {130, 80, 12, -1}};

    public FacilitySurfacePiece(long seed, int x, int floor, int z, Direction facing, int depth) {
        super(ModRegistry.FACILITY_SURFACE.get(), seed, x, floor, z, facing, depth);
    }

    public FacilitySurfacePiece(CompoundTag tag) {
        super(ModRegistry.FACILITY_SURFACE.get(), tag);
    }

    // Bahçe düzlenir; yer altına dokunulmaz
    @Override
    public BoundingBox getBeardifierBox() {
        return BoundingBox.fromCorners(getWorldPos(YX0 - 1, depth, YZ0 - 1), getWorldPos(YX1 + 1, depth + 8, YZ1 + 1));
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return TerrainAdjustment.BEARD_THIN;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        shaft(level, box, FacilityPlan.SHAFT_X, FacilityPlan.SHAFT_Z);
        station(level, box);
        yard(level, box);
        for (int[] v : VENTS) vent(level, box, generator, v[0], v[1], v[2], v[3]);
    }

    /** Pompa istasyonu: yıpranmış beton, düz çatı, demir kapı, parmaklıklı küçük pencereler. */
    private void station(WorldGenLevel level, BoundingBox box) {
        int g = depth;
        for (int x = X0; x <= X1; x++) {
            for (int z = Z0; z <= Z1; z++) {
                boolean edge = x == X0 || x == X1 || z == Z0 || z == Z1;
                int dx = x - FacilityPlan.SHAFT_X, dz = z - FacilityPlan.SHAFT_Z;
                boolean core = dx >= 3 && dx <= 7 && dz >= 3 && dz <= 7, rim = core && (dx == 3 || dx == 7 || dz == 3 || dz == 7);
                for (int y = g + 1; y <= g + 6; y++) {
                    float c = chance(x, y, z), damp = patch(x, y, z);
                    BlockState s;
                    if (y == g + 6) s = (edge ? Blocks.SMOOTH_STONE : damp < 0.3F ? Blocks.GRAVEL : Blocks.GRAY_CONCRETE).defaultBlockState();
                    else if (edge) s = (y == g + 1 ? damp < 0.45F ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS
                            : damp < 0.25F ? c < 0.5F ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS
                            : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState();
                    else if (rim && y == g + 5) s = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
                    else if (rim) continue; // şaftın parmaklığı
                    else if (dx == 5 && dz == 5) s = (y == g + 5 ? Blocks.IRON_BLOCK : Blocks.CHAIN).defaultBlockState(); // makara
                    else s = Blocks.AIR.defaultBlockState();
                    put(level, box, s, x, y, z);
                }
                if (edge) put(level, box, Blocks.STONE_BRICK_SLAB, x, g + 7, z);
            }
        }
        // Kapı ve iki yanında düğme
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, IN);
        put(level, box, door, X0 + 2, g + 1, Z0);
        put(level, box, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), X0 + 2, g + 2, Z0);
        BlockState button = Blocks.STONE_BUTTON.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL);
        put(level, box, button.setValue(ButtonBlock.FACING, OUT), X0 + 3, g + 2, Z0 - 1);
        put(level, box, button.setValue(ButtonBlock.FACING, IN), X0 + 3, g + 2, Z0 + 1);
        sign(level, box, X0 + 5, g + 3, Z0 - 1, OUT, "station.1", "station.2", "station.3");
        for (int[] w : new int[][]{{X0 + 7, Z0}, {X0 + 9, Z0}, {X0, Z0 + 6}, {X1, Z0 + 6}, {X0 + 6, Z1}}) put(level, box, Blocks.IRON_BARS, w[0], g + 3, w[1]);
        // Çatıda baca ve paslı anten
        for (int y = g + 7; y <= g + 8; y++) put(level, box, Blocks.STONE_BRICKS, X1 - 3, y, Z1 - 3);
        put(level, box, Blocks.IRON_TRAPDOOR, X1 - 3, g + 9, Z1 - 3);
        for (int y = g + 7; y <= g + 11; y++) put(level, box, Blocks.IRON_BARS, X0 + 1, y, Z1 - 1);
        put(level, box, Blocks.LIGHTNING_ROD, X0 + 1, g + 12, Z1 - 1);
    }

    /** Tel örgü, kırık kapı, çakıl yol, su deposu, trafo, sönük direk lambası. */
    private void yard(WorldGenLevel level, BoundingBox box) {
        int g = depth;
        for (int x = YX0; x <= YX1; x++) {
            for (int z = YZ0; z <= YZ1; z++) {
                boolean edge = x == YX0 || x == YX1 || z == YZ0 || z == YZ1;
                if (!edge || z == YZ0 && x >= X0 + 1 && x <= X0 + 3) continue;
                ground(level, box, x, z);
                if ((x + z) % 4 == 0) {
                    for (int y = g + 1; y <= g + 2; y++) put(level, box, chance(x, y, z) < 0.4F ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL, x, y, z);
                } else if (chance(x, 9, z) > 0.1F) {
                    put(level, box, Blocks.IRON_BARS, x, g + 1, z);
                    if (chance(x, 10, z) > 0.25F) put(level, box, Blocks.IRON_BARS, x, g + 2, z);
                }
            }
        }
        for (int x = X0 + 1; x <= X0 + 3; x++) {
            for (int z = YZ0; z < Z0; z++) put(level, box, chance(x, g, z) < 0.5F ? Blocks.GRAVEL : Blocks.COARSE_DIRT, x, g, z);
        }
        put(level, box, Blocks.IRON_BARS, X0 + 4, g + 1, YZ0 + 1); // devrilmiş kapı kanadı
        // Su deposu ve istasyona giren boru
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.hypot(dx, dz) > 2.3) continue;
                ground(level, box, 84 + dx, 4 + dz);
                for (int y = g + 1; y <= g + 4; y++) put(level, box, y == g + 3 ? Blocks.CUT_COPPER : Blocks.LIGHT_GRAY_CONCRETE, 84 + dx, y, 4 + dz);
                put(level, box, Blocks.SMOOTH_STONE_SLAB, 84 + dx, g + 5, 4 + dz);
            }
        }
        put(level, box, Blocks.CUT_COPPER, X1 + 1, g + 2, 4);
        // Trafo ve direk
        for (int x = 63; x <= 64; x++) for (int z = 1; z <= 2; z++) {
            ground(level, box, x, z);
            put(level, box, Blocks.GRAY_CONCRETE, x, g + 1, z);
            put(level, box, x == 63 ? Blocks.IRON_BLOCK : Blocks.POLISHED_DEEPSLATE, x, g + 2, z);
        }
        ground(level, box, 65, -6);
        for (int y = g + 1; y <= g + 4; y++) put(level, box, Blocks.SPRUCE_FENCE, 65, y, -6);
        put(level, box, Blocks.REDSTONE_LAMP, 65, g + 5, -6);
    }

    /** Tel örgü ve eşya havada kalmasın: altı boşsa toprakla doldurur. */
    private void ground(WorldGenLevel level, BoundingBox box, int x, int z) {
        for (int y = depth; y >= depth - 3; y--) {
            BlockPos pos = getWorldPos(x, y, z);
            if (!box.isInside(pos) || !level.getBlockState(pos).canBeReplaced()) return;
            put(level, box, y == depth ? Blocks.COARSE_DIRT : Blocks.DIRT, x, y, z);
        }
    }

    /**
     * Havalandırma bacası: yüzeyde ızgaralı küçük taş kutu, altında odanın tavanına inen dar boru ve merdiveni.
     * Yüzeyin yüksekliği arazinin kendisinden okunur (her chunk aynı sonucu bulsun diye).
     */
    private void vent(WorldGenLevel level, BoundingBox box, ChunkGenerator generator, int x, int z, int room, int wallSide) {
        BlockPos at = getWorldPos(x, 0, z);
        if (Math.abs(at.getX() - box.getCenter().getX()) > 9 || Math.abs(at.getZ() - box.getCenter().getZ()) > 9) return;
        int surface = generator.getBaseHeight(at.getX(), at.getZ(), Heightmap.Types.OCEAN_FLOOR_WG, level, level.getLevel().getChunkSource().randomState())
                - 1 - getBoundingBox().minY();
        if (surface < room + 4) return;
        Direction face = wallSide > 0 ? Direction.EAST : Direction.WEST;
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, face);
        for (int y = 1; y <= surface + 2; y++) {
            boolean duct = y > room;
            if (duct) {
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    put(level, box, y > surface ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS, x + dx, y, z + dz);
                }
            }
            put(level, box, y == surface + 2 ? Blocks.IRON_BARS.defaultBlockState() : ladder, x, y, z);
        }
    }
}
