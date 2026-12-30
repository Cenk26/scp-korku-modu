package com.scpkorku.casefile;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Yer altındaki tesis (planı {@link FacilityPlan#PLAN}). Önde giriş bölgesi (hol, ofisler, vaka odası, güvenlik, revir),
 * ortada kontrol noktası, solda hafif, sağda ağır muhafaza bölgesi.
 *
 * <p>Muhafaza birimleri hapishane hücresi değildir (kullanıcının uyarısı): koridordan bir kapıyla girilen gözlem
 * (ağırda yükseltilmiş kontrol) odası ve camın ardındaki hücre. Boş hücreleri oyuncular öteki SCP'ler için kullanır:
 * demir kapısı ve lambası gözlem tarafından şalterli, tabelası değiştirilebilir, kapalıyken SCP-009'un soğutuculu
 * odası olur. SCP-575'in birimi ağırdaki birimlerden biridir; hücresi kalsiyumdan, duvarı içeriden yarılmış.</p>
 *
 * <p>Kanıtlar sağ tıkla okunur ({@link EvidenceBlock}): ışıkla ilgili olay raporu güvenlik odasında, kalsiyumla ilgili
 * bakım fişi 575'in kontrol odasında; kemik kalıntıları her yerde.</p>
 */
public class FacilityMainPiece extends FacilityBuilder {
    private static final FacilityPlan P = FacilityPlan.PLAN;
    /** Koridorlar: {x0, z0, x1, z1, x boyunca mı}. */
    private static final int[][] CORRIDORS = {{8, 20, 55, 24, 1}, {93, 20, 141, 24, 1}, {72, 33, 76, 38, 0}, {4, 44, 59, 48, 1},
            {22, 49, 25, 123, 0}, {48, 49, 51, 123, 0}, {4, 124, 51, 127, 1}, {89, 44, 150, 48, 1}, {100, 49, 104, 121, 0},
            {132, 49, 136, 121, 0}, {100, 122, 136, 126, 1}};

    public FacilityMainPiece(long seed, int x, int floor, int z, Direction facing, int depth) {
        super(ModRegistry.FACILITY_MAIN.get(), seed, x, floor, z, facing, depth);
    }

    public FacilityMainPiece(CompoundTag tag) {
        super(ModRegistry.FACILITY_MAIN.get(), tag);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        excavate(level, box, P);
        for (int[] c : CORRIDORS) corridor(level, box, P, c[0], c[1], c[2], c[3], c[4] == 1);

        // Giriş bölgesi
        lobby(level, box);
        caseRoom(level, box);
        archive(level, box);
        director(level, box);
        dorm(level, box);
        canteen(level, box);
        security(level, box);
        infirmary(level, box);
        radio(level, box);
        servers(level, box);
        storeroom(level, box);
        checkpoint(level, box);
        // Hafif muhafaza
        int n = 1;
        for (int[] u : FacilityPlan.LIGHT) lightUnit(level, box, u[0], u[1], u[2], n++);
        dClass(level, box);
        testRoom(level, box);
        depot(level, box);
        tunnel(level, box);
        // Ağır muhafaza
        n = 1;
        for (int[] u : FacilityPlan.HEAVY) heavyUnit(level, box, u[0], u[1], u[2], n++);
        scp575(level, box);
        generator(level, box);
        electrical(level, box);
        incinerator(level, box);
        guardPost(level, box);
        signs(level, box);

        for (int[] c : CORRIDORS) debris(level, box, P, c[0], c[1], c[2], c[3], c[0] >= 89 ? 0.06F : c[0] == 72 ? 0.02F : 0.04F);
        debris(level, box, P, 52, 125, 99, 127, 0.08F);
        debris(level, box, P, 62, 40, 86, 52, 0.03F);
        debris(level, box, P, 3, 84, 20, 96, 0.05F);
        debris(level, box, P, 106, 107, 130, 118, 0.05F);
        debris(level, box, P, 120, 86, 130, 99, 0.12F);
    }

    // ---------------------------------------------------------------- giriş bölgesi
    private void lobby(WorldGenLevel level, BoundingBox box) {
        for (int x = 67; x <= 81; x++) { // zeminde amblem; merdivenden inen düz görür
            for (int z = 15; z <= 29; z++) {
                int ink = emblem(x - 74, 22 - z, 6.3);
                if (ink > 0) put(level, box, ink == 2 ? Blocks.BLACK_CONCRETE : Blocks.WHITE_CONCRETE, x, 0, z);
            }
        }
        for (int x : new int[]{61, 87}) for (int z : new int[]{17, 27}) pillar(level, box, x, z, 9);
        // Danışma, bekleme sıraları, turnikeler, tavandan sarkan sönük lambalar
        for (int x = 80; x <= 85; x++) put(level, box, x == 80 || x == 85 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_ANDESITE, x, 1, 26);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, 82, 2, 26);
        put(level, box, Blocks.POTTED_DEAD_BUSH, 84, 2, 26);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), 83, 1, 27);
        for (int z = 15; z <= 18; z++) put(level, box, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST), 58, 1, z);
        for (int z = 26; z <= 29; z++) put(level, box, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST), 58, 1, z);
        for (int x = 72; x <= 76; x += 2) for (int y = 1; y <= 2; y++) put(level, box, Blocks.IRON_BARS, x, y, 30);
        for (int x : new int[]{68, 80}) {
            for (int y = 8; y <= 9; y++) put(level, box, Blocks.CHAIN, x, y, 22);
            put(level, box, Blocks.REDSTONE_LAMP, x, 7, 22);
        }
        bones(level, box, 1, new int[][]{{63, 24}, {64, 25}, {85, 16}});
        put(level, box, Blocks.SKELETON_SKULL, 64, 1, 24);
        cobweb(level, box, 58, 9, 14);
        cobweb(level, box, 90, 9, 30);
    }

    private void pillar(WorldGenLevel level, BoundingBox box, int x, int z, int h) {
        for (int y = 1; y <= h; y++) put(level, box, y <= 1 || y == h ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS, x, y, z);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            put(level, box, upside(Blocks.DEEPSLATE_BRICK_STAIRS, d.getOpposite()), x + d.getStepX(), h, z - d.getStepZ());
        }
    }

    /** Vaka odası: pano arka duvarda. Işığı yanan tek oda. Tesis defteri köşedeki fıçıda. */
    private void caseRoom(WorldGenLevel level, BoundingBox box) {
        put(level, box, ModRegistry.CASE_BOARD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, IN), 46, 2, 6);
        for (int x = 45; x <= 47; x++) put(level, box, top(Blocks.SPRUCE_SLAB), x, 1, 6);
        put(level, box, Blocks.CANDLE, 47, 2, 6);
        for (int x = 44; x <= 49; x++) for (int z = 11; z <= 12; z++) put(level, box, top(Blocks.SPRUCE_SLAB), x, 1, z);
        put(level, box, Blocks.WHITE_CARPET, 45, 2, 11);
        put(level, box, Blocks.WHITE_CARPET, 47, 2, 12);
        put(level, box, Blocks.CANDLE, 46, 2, 12);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, 49, 2, 11);
        for (int x : new int[]{45, 48}) {
            put(level, box, stairs(Blocks.SPRUCE_STAIRS, OUT), x, 1, 10);
            put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), x, 1, 13);
        }
        put(level, box, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 46, 5, 11);
        shelf(level, box, 40, 7, 40, 17, 3);
        shelf(level, box, 50, 6, 53, 6, 3);
        desk(level, box, 50, 15, -1);
        loot(level, box, 41, 1, 6, Direction.UP, "chests/facility"); // tesis defteri burada
        put(level, box, Blocks.CAULDRON, 53, 1, 17);
        cobweb(level, box, 53, 5, 18);
    }

    private void archive(WorldGenLevel level, BoundingBox box) {
        for (int z : new int[]{8, 11, 14}) {
            shelf(level, box, 26, z, 29, z, 3);
            shelf(level, box, 32, z, 36, z, 3);
        }
        desk(level, box, 26, 17, -1);
        for (int x = 25; x <= 37; x++) if (chance(x, 40, 6) < 0.3F) put(level, box, Blocks.WHITE_CARPET, x, 1, 7);
        bones(level, box, 1, new int[][]{{31, 12}, {30, 13}});
        cobweb(level, box, 37, 5, 6);
        cobweb(level, box, 25, 5, 18);
    }

    private void director(WorldGenLevel level, BoundingBox box) {
        shelf(level, box, 10, 6, 22, 6, 3);
        desk(level, box, 15, 9, -1);
        for (int x = 13; x <= 19; x++) for (int z = 11; z <= 16; z++) put(level, box, Blocks.RED_CARPET, x, 1, z);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), 15, 1, 12);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), 17, 1, 12);
        put(level, box, Blocks.SKELETON_SKULL, 16, 1, 7);
        bones(level, box, 1, new int[][]{{17, 7}});
        put(level, box, Blocks.POTTED_DEAD_BUSH, 10, 1, 18);
        put(level, box, Blocks.POTTED_DEAD_BUSH, 22, 1, 18);
        cobweb(level, box, 22, 5, 7);
    }

    private void dorm(WorldGenLevel level, BoundingBox box) {
        for (int x = 11; x <= 29; x += 3) {
            bed(level, box, Blocks.LIGHT_GRAY_BED, x, 37, IN);
            if (x < 29) put(level, box, Blocks.BARREL, x + 1, 1, 38);
            if (x < 18 || x > 23) bed(level, box, Blocks.LIGHT_GRAY_BED, x, 27, OUT);
        }
        for (int x = 14; x <= 27; x++) if (x < 19 || x > 22) put(level, box, top(Blocks.SPRUCE_SLAB), x, 1, 32);
        bones(level, box, 2, new int[][]{{14, 37}});
        put(level, box, Blocks.SKELETON_SKULL, 14, 2, 38);
        cobweb(level, box, 10, 5, 38);
        cobweb(level, box, 31, 5, 26);
    }

    private void canteen(WorldGenLevel level, BoundingBox box) {
        for (int x : new int[]{37, 47}) {
            for (int z : new int[]{29, 33}) {
                for (int i = 0; i < 5; i++) {
                    put(level, box, top(Blocks.SMOOTH_STONE_SLAB), x + i, 1, z);
                    if (chance(x + i, 34, z) < 0.8F) put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), x + i, 1, z + 1);
                    if (chance(x + i, 35, z) < 0.6F) put(level, box, stairs(Blocks.SPRUCE_STAIRS, OUT), x + i, 1, z - 1);
                }
            }
        }
        for (int x = 34; x <= 41; x++) put(level, box, x == 35 ? Blocks.SMOKER : x == 37 ? Blocks.CAULDRON : Blocks.SMOOTH_STONE, x, 1, 38);
        put(level, box, Blocks.CAKE, 39, 2, 38);
        for (int y = 1; y <= 2; y++) put(level, box, Blocks.IRON_BLOCK, 55, y, 37);
        bones(level, box, 1, new int[][]{{43, 30}, {44, 35}, {52, 36}, {51, 37}});
        cobweb(level, box, 34, 5, 26);
    }

    /** Güvenlik: ekran duvarı, boşaltılmış silah dolapları. Masada ışıkla ilgili olay raporu (kanıt). */
    private void security(WorldGenLevel level, BoundingBox box) {
        for (int x = 96; x <= 107; x++) {
            for (int y = 2; y <= 4; y++) put(level, box, (x + y) % 5 == 0 ? Blocks.CRACKED_DEEPSLATE_TILES : x % 3 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.BLACK_STAINED_GLASS, x, y, 6);
            put(level, box, Blocks.POLISHED_DEEPSLATE, x, 1, 6);
        }
        desk(level, box, 97, 9, 1);
        desk(level, box, 102, 9, 1);
        evidence(level, box, 97, 2, 9, "scp575", "light");
        for (int z = 7; z <= 15; z++) for (int y = 1; y <= 3; y++) put(level, box, z % 3 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.IRON_BARS, 108, y, z);
        loot(level, box, 107, 1, 17, Direction.UP, SUPPLIES);
        bones(level, box, 1, new int[][]{{100, 13}, {101, 14}, {104, 12}});
        put(level, box, Blocks.SKELETON_SKULL, 100, 1, 14);
        cobweb(level, box, 95, 5, 18);
    }

    private void infirmary(WorldGenLevel level, BoundingBox box) {
        for (int z = 7; z <= 16; z += 3) {
            bed(level, box, Blocks.WHITE_BED, 123, z, Direction.EAST);
            if (z < 16) for (int y = 1; y <= 2; y++) put(level, box, Blocks.WHITE_STAINED_GLASS_PANE, 123, y, z + 1);
        }
        for (int z = 7; z <= 13; z++) put(level, box, z % 3 == 0 ? Blocks.CAULDRON : Blocks.SMOOTH_QUARTZ, 111, 1, z);
        put(level, box, Blocks.BREWING_STAND, 111, 2, 8);
        put(level, box, Blocks.BREWING_STAND, 111, 2, 11);
        for (int x = 116; x <= 118; x++) put(level, box, top(Blocks.SMOOTH_STONE_SLAB), x, 1, 12); // ameliyat masası
        bones(level, box, 2, new int[][]{{116, 12}, {117, 12}});
        put(level, box, Blocks.SKELETON_SKULL, 118, 2, 12);
        put(level, box, Blocks.REDSTONE_WIRE, 117, 1, 13);
        put(level, box, Blocks.REDSTONE_WIRE, 118, 1, 14);
        loot(level, box, 112, 1, 17, Direction.UP, SUPPLIES);
        cobweb(level, box, 124, 5, 6);
    }

    private void radio(WorldGenLevel level, BoundingBox box) {
        machine(level, box, 128, 6, 139, 6, 3);
        machine(level, box, 140, 8, 140, 14, 2);
        desk(level, box, 129, 10, 1);
        desk(level, box, 135, 10, 1);
        for (int x = 130; x <= 138; x += 4) put(level, box, Blocks.LIGHTNING_ROD, x, 4, 6);
        bones(level, box, 1, new int[][]{{136, 13}});
        cobweb(level, box, 127, 5, 18);
    }

    private void servers(WorldGenLevel level, BoundingBox box) {
        for (int z : new int[]{28, 31, 34, 37}) {
            machine(level, box, 96, z, 101, z, 3);
            machine(level, box, 106, z, 111, z, 3);
        }
        cobweb(level, box, 95, 5, 26);
        cobweb(level, box, 112, 5, 38);
    }

    private void storeroom(WorldGenLevel level, BoundingBox box) {
        racks(level, box, 116, 139, new int[]{29, 33, 37}, 126, 129);
        loot(level, box, 116, 1, 27, Direction.UP, SUPPLIES);
        cobweb(level, box, 140, 7, 26);
    }

    /** Raf sıraları: x boyunca, {@code gap0-gap1} arası geçit. */
    private void racks(WorldGenLevel level, BoundingBox box, int x0, int x1, int[] rows, int gap0, int gap1) {
        for (int z : rows) {
            for (int x = x0; x <= x1; x++) {
                if (x >= gap0 && x <= gap1) continue;
                boolean post = (x - x0) % 5 == 0 || x == x1 || x == gap0 - 1 || x == gap1 + 1;
                for (int y = 1; y <= 5; y++) {
                    float c = chance(x, y, z);
                    put(level, box, post ? Blocks.IRON_BARS.defaultBlockState() : y % 2 == 0 ? top(Blocks.SPRUCE_SLAB)
                            : (c < 0.25F ? Blocks.BARREL : c < 0.4F ? Blocks.SPRUCE_PLANKS : c < 0.48F ? Blocks.LIGHT_GRAY_WOOL : Blocks.AIR).defaultBlockState(), x, y, z);
                }
            }
        }
    }

    /** Kontrol noktası: geçitte turnike, merkezde camlı nöbet kulübesi, iki bölgenin kapıları. */
    private void checkpoint(WorldGenLevel level, BoundingBox box) {
        for (int x = 72; x <= 76; x += 2) put(level, box, Blocks.IRON_BARS, x, 1, 36);
        for (int x = 71; x <= 77; x++) {
            for (int z = 44; z <= 48; z++) {
                boolean ring = x == 71 || x == 77 || z == 44 || z == 48;
                if (!ring || x == 74 && z == 48) continue;
                for (int y = 1; y <= 3; y++) put(level, box, y == 1 ? Blocks.POLISHED_DEEPSLATE : chance(x, y, z) < 0.2F ? Blocks.AIR : Blocks.GLASS_PANE, x, y, z);
                put(level, box, Blocks.SMOOTH_STONE_SLAB, x, 4, z);
            }
        }
        for (int x = 72; x <= 76; x++) put(level, box, top(Blocks.SMOOTH_STONE_SLAB), x, 1, 45);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, 73, 2, 45);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, 75, 2, 45);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), 74, 1, 46);
        // Kapıların önünde şerit; ağırın kepengi yarıya inmiş
        for (int z = 44; z <= 48; z++) {
            put(level, box, stripe(z), 62, 0, z);
            put(level, box, stripe(z), 86, 0, z);
            for (int y = 4; y <= 5; y++) put(level, box, Blocks.IRON_BARS, 88, y, z);
        }
        bones(level, box, 1, new int[][]{{66, 50}, {67, 51}, {82, 42}});
        put(level, box, Blocks.SKELETON_SKULL, 67, 1, 50);
    }

    // ---------------------------------------------------------------- muhafaza birimleri
    /** Hafif birim: koridordan gözlem odasına, oradan camlı duvardaki kapıyla 7x7x5'lik hücreye. */
    private void lightUnit(WorldGenLevel level, BoundingBox box, int x, int z, int side, int n) {
        int wall = side > 0 ? x + 7 : x - 1;
        boolean ajar = n == 2 || n == 5;
        cellFront(level, box, wall, z, side, 7, false, Component.translatable("sign.scpkorku.cell", "L-" + n), ajar);
        Direction away = side > 0 ? Direction.EAST : Direction.WEST;
        for (int dz = 3; dz <= 5; dz++) put(level, box, dz == 4 ? Blocks.DAYLIGHT_DETECTOR.defaultBlockState() : top(Blocks.SMOOTH_STONE_SLAB), wall + 2 * side, 1, z + dz);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, away), wall + 3 * side, 1, z + 4);
        put(level, box, Blocks.BARREL, wall + 5 * side, 1, z);
        unitSign(level, box, wall + 6 * side, z + 1, side, "L-" + n);
        int far = side > 0 ? x : x + 6;
        cobweb(level, box, far, 5, z);
        if (n % 2 == 1) cobweb(level, box, far, 5, z + 6);
        if (ajar) bones(level, box, 1, new int[][]{{far, z + 6}, {far, z + 5}, {far + side, z + 6}});
    }

    /** Birimin koridordaki kapısının yanında küçük tabela. @param doorX kapının x'i */
    private void unitSign(WorldGenLevel level, BoundingBox box, int doorX, int z, int side, String name) {
        signText(level, box, doorX + side, 3, z, side > 0 ? Direction.EAST : Direction.WEST, Component.translatable("sign.scpkorku.unit", name));
    }

    /**
     * Ağır birim: koridordan kontrol odasına. Odanın hücre tarafı iki blok yükseltilmiş; oradaki konsoldan camın ardındaki
     * 9x9x6'lık hücreye yukarıdan bakılır. Hücrenin kapısı aşağıda, merdivenin yanında.
     */
    private void heavyUnit(WorldGenLevel level, BoundingBox box, int x, int z, int side, int n) {
        int wall = side > 0 ? x + 9 : x - 1;
        boolean ajar = n == 3;
        Direction front = side > 0 ? Direction.EAST : Direction.WEST;
        BlockState lever = Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, front);
        // Duvar: üstte gözlem camı, köşede lamba, aşağıda kapı
        for (int dz = 6; dz <= 8; dz++) for (int y = 1; y <= 3; y++) put(level, box, Blocks.POLISHED_DEEPSLATE, wall, y, z + dz);
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, front.getOpposite())
                .setValue(DoorBlock.OPEN, ajar).setValue(DoorBlock.POWERED, ajar);
        put(level, box, door, wall, 1, z + 7);
        put(level, box, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), wall, 2, z + 7);
        put(level, box, lever.setValue(LeverBlock.POWERED, ajar), wall + side, 2, z + 8);
        for (int dz = 1; dz <= 7; dz++) for (int y = 4; y <= 6; y++) put(level, box, Blocks.GLASS, wall, y, z + dz);
        put(level, box, Blocks.REDSTONE_LAMP, wall, 4, z);
        put(level, box, lever, wall + side, 4, z);
        signText(level, box, wall + side, 3, z + 7, front, Component.translatable("sign.scpkorku.cell", "H-" + n), Component.translatable("sign.scpkorku.empty"));
        // Yükseltilmiş gözlem yeri, merdiveni, korkuluğu ve konsolu
        for (int d = 1; d <= 3; d++) {
            for (int dz = 0; dz <= 4; dz++) {
                put(level, box, Blocks.POLISHED_DEEPSLATE, wall + side * d, 1, z + dz);
                put(level, box, dz % 2 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE, wall + side * d, 2, z + dz);
                if (d == 3) put(level, box, Blocks.IRON_BARS, wall + side * d, 3, z + dz);
            }
            put(level, box, Blocks.POLISHED_DEEPSLATE, wall + side * d, 1, z + 5);
            put(level, box, stairs(Blocks.STONE_BRICK_STAIRS, OUT), wall + side * d, 2, z + 5);
            put(level, box, stairs(Blocks.STONE_BRICK_STAIRS, OUT), wall + side * d, 1, z + 6);
        }
        for (int dz = 1; dz <= 4; dz++) put(level, box, dz == 2 || dz == 3 ? Blocks.DAYLIGHT_DETECTOR.defaultBlockState() : top(Blocks.SMOOTH_STONE_SLAB), wall + side, 3, z + dz);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, front), wall + 2 * side, 3, z + 2);
        machine(level, box, Math.min(wall + 6 * side, wall + 5 * side), z, Math.max(wall + 6 * side, wall + 5 * side), z + 1, 2);
        put(level, box, Blocks.BARREL, wall + 6 * side, 1, z + 3);
        unitSign(level, box, wall + 7 * side, z + 5, side, "H-" + n);
        int far = side > 0 ? x : x + 8;
        cobweb(level, box, far, 6, z);
        cobweb(level, box, far, 6, z + 8);
        if (ajar) bones(level, box, 1, new int[][]{{far, z + 8}, {far + side, z + 8}, {far, z + 7}, {far + 2 * side, z + 4}});
    }

    /**
     * SCP-575'in birimi: ağırdaki öteki birimler gibi, ama hücre kalsiyumdan ve 7x7x5 (kapanın sınırı). Kapısı yok,
     * duvarı içeriden yarılmış: gedikleri (10 blok) kalsiyumla kapatılıp lamba yakılınca yeniden kapan olur. Lambanın
     * arkası da kalsiyum; şalter kontrol odasında. Masada kalsiyumla ilgili bakım fişi (kanıt).
     */
    private void scp575(WorldGenLevel level, BoundingBox box) {
        int x = FacilityPlan.SCP575[0], z = FacilityPlan.SCP575[1], wall = x + 7;
        BlockState plaster = ModRegistry.CALCIUM_PLASTER.get().defaultBlockState();
        fill(level, box, plaster, x - 1, 0, z - 1, wall, 6, z + 7);
        air(level, box, x, 1, z, x + 6, 5, z + 6);
        put(level, box, Blocks.REDSTONE_LAMP, wall, 2, z + 3);
        put(level, box, plaster, wall + 1, 2, z + 3);
        put(level, box, Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL)
                .setValue(LeverBlock.FACING, Direction.EAST), wall + 2, 2, z + 3);
        // Kapının yerinde boşluk, camın yerinde yarık; arka ve yan duvarda çatlaklar (taşa açılır)
        for (int[] h : new int[][]{{wall, 1, z + 5}, {wall, 2, z + 5}, {wall, 3, z + 1}, {wall, 4, z + 1}, {wall, 3, z + 2}}) put(level, box, Blocks.AIR, h[0], h[1], h[2]);
        for (int[] h : new int[][]{{x - 1, 2, z + 2}, {x - 1, 3, z + 2}, {x + 3, 6, z + 4}, {x + 3, 2, z - 1}, {x + 4, 2, z - 1}}) {
            put(level, box, chance(h[0], h[1], h[2]) < 0.5F ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE, h[0], h[1], h[2]);
        }
        signText(level, box, wall + 1, 3, z + 5, Direction.EAST, Component.translatable("sign.scpkorku.scp575"));
        sign(level, box, wall + 1, 3, z + 4, Direction.EAST, "light.1", "light.2");
        put(level, box, Blocks.GRAVEL, wall + 1, 1, z + 4);
        put(level, box, rubble(0.5F), wall + 1, 1, z + 1);
        put(level, box, plaster, wall + 2, 1, z);
        // Kontrol odası: masa, kanıt, malzeme
        for (int dz = -1; dz <= 1; dz++) put(level, box, top(Blocks.SMOOTH_STONE_SLAB), wall + 5, 1, z + dz);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, wall + 5, 2, z - 1);
        evidence(level, box, wall + 5, 2, z + 1, "scp575", "calcium");
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST), wall + 6, 1, z);
        loot(level, box, wall + 6, 1, z + 7, Direction.UP, SUPPLIES);
        unitSign(level, box, wall + 7, z + 4, 1, "H-7");
        bones(level, box, 1, new int[][]{{x + 2, z + 2}, {x + 3, z + 3}, {x + 5, z + 1}, {x + 4, z + 6}, {x + 1, z + 5}, {wall + 2, z + 6}, {wall + 3, z + 7}});
        put(level, box, Blocks.SKELETON_SKULL, x + 5, 1, z + 5);
    }

    // ---------------------------------------------------------------- hafif muhafaza
    /** D sınıfı personelin koğuşu: hapishane hücresi burada, SCP'ler için değil. Parmaklıklı ranzalar, ortada masalar. */
    private void dClass(WorldGenLevel level, BoundingBox box) {
        for (int row = 0; row < 2; row++) {
            int back = row == 0 ? 80 : 100, bars = row == 0 ? 83 : 97, dir = row == 0 ? 1 : -1;
            for (int x = 3; x <= 20; x++) {
                if (x % 3 == 0 && x > 3) for (int k = 0; k <= 2; k++) for (int y = 1; y <= 4; y++) put(level, box, Blocks.STONE_BRICKS, x, y, back + dir * k);
                if (x % 3 != 1) for (int y = 1; y <= 3; y++) put(level, box, Blocks.IRON_BARS, x, y, bars);
                put(level, box, Blocks.ORANGE_CONCRETE, x, 4, bars);
                if (x % 3 == 2) bed(level, box, Blocks.ORANGE_BED, x, back + dir, dir > 0 ? OUT : IN);
            }
        }
        for (int z = 87; z <= 92; z += 5) for (int x = 6; x <= 17; x++) put(level, box, top(Blocks.SMOOTH_STONE_SLAB), x, 1, z);
        put(level, box, Blocks.CAULDRON, 3, 1, 90);
        bones(level, box, 1, new int[][]{{11, 89}, {12, 90}, {16, 94}, {5, 81}});
        put(level, box, Blocks.SKELETON_SKULL, 12, 2, 92);
        cobweb(level, box, 20, 5, 84);
    }

    /** Test odası: beyaz, ortada şeritli deney alanı; arkadaki kabinden camla bakılır. */
    private void testRoom(WorldGenLevel level, BoundingBox box) {
        for (int x = 33; x <= 40; x++) {
            for (int z = 58; z <= 65; z++) {
                boolean rim = x == 33 || x == 40 || z == 58 || z == 65;
                put(level, box, rim ? stripe(x + z) : chance(x, 0, z) < 0.15F ? Blocks.BLACK_CONCRETE.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState(), x, 0, z);
            }
        }
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, OUT), 36, 1, 61);
        put(level, box, Blocks.CHAIN, 37, 8, 62);
        bones(level, box, 1, new int[][]{{37, 62}, {38, 61}, {35, 63}});
        put(level, box, Blocks.SKELETON_SKULL, 38, 1, 62);
        for (int x = 29; x <= 44; x++) {
            for (int y = 2; y <= 4; y++) put(level, box, chance(x, y, 73) < 0.08F ? Blocks.AIR : Blocks.GLASS, x, y, 73);
            put(level, box, x % 4 == 1 ? Blocks.DAYLIGHT_DETECTOR.defaultBlockState() : top(Blocks.SMOOTH_STONE_SLAB), x, 1, 74);
            if (x % 3 == 0) put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), x, 1, 75);
        }
        machine(level, box, 27, 80, 33, 80, 2);
        cobweb(level, box, 46, 8, 52);
        cobweb(level, box, 46, 5, 80);
    }

    private void depot(WorldGenLevel level, BoundingBox box) {
        racks(level, box, 28, 45, new int[]{89, 93, 97, 106, 116}, 36, 37);
        loot(level, box, 28, 1, 87, IN, SUPPLIES);
        loot(level, box, 45, 1, 119, OUT, SUPPLIES);
        for (int[] b : new int[][]{{40, 101}, {41, 101}, {41, 102}, {30, 110}, {31, 111}}) put(level, box, Blocks.BARREL, b[0], 1, b[1]);
        put(level, box, Blocks.BARREL, 41, 2, 101);
        for (int x : new int[]{32, 41}) for (int z : new int[]{91, 111}) put(level, box, Blocks.REDSTONE_LAMP, x, 8, z);
        bones(level, box, 1, new int[][]{{33, 100}, {34, 101}});
        cobweb(level, box, 27, 7, 120);
        cobweb(level, box, 46, 7, 86);
    }

    /** İki bölgeyi arkadan birleştiren dar bakım tüneli: tavanda boru, sarkan kablolar. */
    private void tunnel(WorldGenLevel level, BoundingBox box) {
        for (int x = 52; x <= 99; x++) {
            put(level, box, top(Blocks.CUT_COPPER_SLAB), x, 3, 127);
            if (x % 6 == 0) put(level, box, Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.X), x, 3, 125);
        }
        bones(level, box, 1, new int[][]{{70, 126}, {71, 126}, {88, 125}});
    }

    // ---------------------------------------------------------------- ağır muhafaza
    /** Jeneratör: ortada bakır kaplı çekirdek, çevresinde şerit ve parmaklık, tavana çıkan borular. */
    private void generator(WorldGenLevel level, BoundingBox box) {
        int cx = 118, cz = 67;
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                double d = Math.hypot(dx, dz);
                int x = cx + dx, z = cz + dz;
                if (d <= 4.4) {
                    for (int y = 1; y <= 12; y++) {
                        boolean shell = d > 3.3;
                        if (!shell && y > 1 && y < 12) {
                            put(level, box, d < 1.5 ? Blocks.WEATHERED_COPPER : Blocks.AIR, x, y, z);
                            continue;
                        }
                        boolean window = y >= 3 && y <= 8 && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
                        put(level, box, window ? Blocks.LIME_STAINED_GLASS : y % 4 == 1 ? Blocks.POLISHED_DEEPSLATE : Blocks.WEATHERED_CUT_COPPER, x, y, z);
                    }
                } else if (d > 5.6 && d <= 6.6) {
                    put(level, box, stripe(x + z), x, 0, z);
                    if (Math.abs(dx) > 1 && Math.abs(dz) > 1) put(level, box, Blocks.IRON_BARS, x, 1, z);
                }
            }
        }
        for (int z : new int[]{63, 71}) {
            for (int x = 122; x <= 129; x++) put(level, box, Blocks.CUT_COPPER, x, 10, z);
            for (int y = 1; y <= 10; y++) put(level, box, y % 4 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.CUT_COPPER, 129, y, z);
        }
        machine(level, box, 108, 80, 127, 80, 3);
        for (int x = 108; x <= 112; x++) put(level, box, Blocks.POLISHED_DEEPSLATE, x, 1, 55);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, 109, 2, 55);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, 111, 2, 55);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, OUT), 110, 1, 56);
        bones(level, box, 1, new int[][]{{110, 58}, {111, 59}, {125, 76}});
        cobweb(level, box, 106, 12, 80);
        cobweb(level, box, 130, 12, 54);
    }

    private void electrical(WorldGenLevel level, BoundingBox box) {
        for (int z = 87; z <= 99; z++) {
            if (z < 91 || z > 94) machine(level, box, 106, z, 106, z, 3);
            machine(level, box, 117, z, 117, z, 3);
        }
        for (int z = 88; z <= 98; z += 2) put(level, box, Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR), 111, 1, z);
        for (int x = 108; x <= 115; x++) if (chance(x, 1, 93) < 0.6F) put(level, box, Blocks.REDSTONE_WIRE, x, 1, 93);
        loot(level, box, 116, 1, 86, Direction.UP, SUPPLIES);
        cobweb(level, box, 116, 5, 100);
    }

    /** Atık yakma: fırın sırası, küller, kafatasları. */
    private void incinerator(WorldGenLevel level, BoundingBox box) {
        for (int x = 121; x <= 129; x++) {
            put(level, box, Blocks.BLAST_FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, OUT), x, 1, 100);
            put(level, box, Blocks.POLISHED_DEEPSLATE, x, 2, 100);
            put(level, box, x % 2 == 0 ? Blocks.HOPPER : Blocks.POLISHED_DEEPSLATE, x, 3, 100);
        }
        for (int x = 120; x <= 130; x++) {
            for (int z = 86; z <= 97; z++) if (patch(x, 7, z) < 0.3F) put(level, box, Blocks.GRAY_CONCRETE_POWDER, x, 0, z);
        }
        put(level, box, Blocks.SKELETON_SKULL, 124, 1, 95);
        put(level, box, Blocks.SKELETON_SKULL, 127, 1, 92);
    }

    private void guardPost(WorldGenLevel level, BoundingBox box) {
        for (int x = 107; x <= 129; x++) {
            boolean post = x % 3 == 0;
            for (int y = 1; y <= 3; y++) put(level, box, post ? Blocks.POLISHED_DEEPSLATE : y == 1 && chance(x, y, 106) < 0.4F ? Blocks.BARREL : Blocks.IRON_BARS, x, y, 106);
        }
        for (int x = 108; x <= 117; x += 3) bed(level, box, Blocks.GRAY_BED, x, 117, IN);
        for (int x = 116; x <= 122; x++) put(level, box, top(Blocks.SPRUCE_SLAB), x, 1, 112);
        loot(level, box, 128, 1, 117, Direction.UP, SUPPLIES);
        bones(level, box, 1, new int[][]{{119, 113}, {120, 111}});
        put(level, box, Blocks.SKELETON_SKULL, 119, 2, 112);
        cobweb(level, box, 130, 5, 118);
    }

    // ---------------------------------------------------------------- tabelalar ve kanıtlar
    private void evidence(WorldGenLevel level, BoundingBox box, int x, int y, int z, String scp, String clue) {
        BlockPos pos = getWorldPos(x, y, z);
        if (!box.isInside(pos)) return;
        put(level, box, ModRegistry.EVIDENCE.get().defaultBlockState(), x, y, z);
        if (level.getBlockEntity(pos) instanceof EvidenceBlockEntity e) e.set(scp, clue);
    }

    private void signs(WorldGenLevel level, BoundingBox box) {
        sign(level, box, 77, 3, 14, IN, "zone.entrance.1", "zone.entrance.2");
        sign(level, box, 74, 6, 30, OUT, "checkpoint");
        sign(level, box, 58, 3, 19, Direction.EAST, "office");
        sign(level, box, 90, 3, 19, Direction.WEST, "guard");
        // Koridordan odalara: kapının solunda
        sign(level, box, 45, 3, 20, IN, "case");
        sign(level, box, 29, 3, 20, IN, "archive");
        sign(level, box, 14, 3, 20, IN, "director");
        sign(level, box, 19, 3, 24, OUT, "dorm");
        sign(level, box, 43, 3, 24, OUT, "canteen");
        sign(level, box, 100, 3, 20, IN, "guard");
        sign(level, box, 116, 3, 20, IN, "infirmary");
        sign(level, box, 132, 3, 20, IN, "radio");
        sign(level, box, 102, 3, 24, OUT, "server");
        sign(level, box, 126, 3, 24, OUT, "storage");
        sign(level, box, 62, 6, 46, Direction.EAST, "zone.light.1", "zone.light.2", "alone");
        sign(level, box, 86, 6, 46, Direction.WEST, "zone.heavy.1", "zone.heavy.2", "alone");
        sign(level, box, 22, 3, 87, Direction.EAST, "dclass.1", "dclass.2");
        sign(level, box, 25, 3, 59, Direction.WEST, "test");
        sign(level, box, 48, 3, 75, Direction.EAST, "observe");
        sign(level, box, 25, 3, 99, Direction.WEST, "depot");
        sign(level, box, 51, 3, 124, Direction.WEST, "tunnel");
        sign(level, box, 104, 3, 65, Direction.WEST, "reactor");
        sign(level, box, 104, 3, 91, Direction.WEST, "electric");
        sign(level, box, 132, 3, 91, Direction.EAST, "waste");
        sign(level, box, 104, 3, 109, Direction.WEST, "guardpost");
    }
}
