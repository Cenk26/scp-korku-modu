package com.scpkorku.casefile;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * GEÇİCİ geliştirme aracı: yeni küçük tesisin ilk taslağı (kullanıcı, 2026-12-21). Kullanıcı bunu Tesis Atölyesi'nde
 * elle değiştirecek; mod tesisi sonra buradan değil, kaydedilen şablonlardan kurar.
 *
 * <ul>
 *   <li><b>Yüzey:</b> eski pompa istasyonu, batıya merdiven boşluğuyla büyütülmüş. Üst katta yarı yıkık araştırma odası:
 *   vaka panosu, Tesis Defteri, olay raporu.</li>
 *   <li><b>Aşağısı doğrudan muhafaza:</b> merdivenin dibinden tek koridor, iki yanında ikişer birim (H-1..H-4, boş),
 *   sonunda SCP-575'in loş kontrol odası ve kalsiyum hücresi (H-5).</li>
 * </ul>
 * Derinlik sabit 32: muhafaza y 0-23, yüzey y 24-45 (iki şablon, structure block 48 sınırına sığsın diye).
 */
final class TesisTaslak extends FacilityBuilder {
    static final int DEPTH = 2 * TURN;
    private static final FacilityPlan P = FacilityPlan.small();
    /** İstasyon: eskisi x 68-80; batıdaki merdiven boşluğuyla 62-80. */
    private static final int X0 = 62, X1 = FacilityPlan.SHAFT_X + 11, Z0 = FacilityPlan.SHAFT_Z - 1, Z1 = FacilityPlan.SHAFT_Z + 11;
    private static final int DOOR_X = 70;
    /** Bahçenin tel örgüsü. */
    private static final int YX0 = 55, YX1 = 87, YZ0 = -9, YZ1 = 19;
    /** Şablonlar (plan koordinatı): {x0, y0, z0, x1, y1, z1}. */
    static final int[] MUHAFAZA = {57, 0, 0, 91, 23, 47}, YUZEY = {55, 24, -10, 87, 45, 19};

    TesisTaslak(long seed, BlockPos corner) {
        super(ModRegistry.FACILITY_MAIN.get(), seed, corner.getX(), corner.getY(), corner.getZ(), Direction.NORTH, DEPTH);
    }

    /** Plan koordinatının dünyadaki yeri; {@code corner} yapının köşesi (yüz kuzey). */
    static BlockPos world(BlockPos corner, int x, int y, int z) {
        return new BlockPos(corner.getX() + x, corner.getY() + y, corner.getZ() + D - 1 - FRONT - z);
    }

    /** Planda verilen şablon kutusunun dünyadaki kutusu. */
    static BoundingBox worldBox(BlockPos corner, int[] b) {
        return BoundingBox.fromCorners(world(corner, b[0], b[1], b[2]), world(corner, b[3], b[4], b[5]));
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        excavate(level, box, P);
        corridor(level, box, P, 72, 14, 76, 33, false);
        int n = 1;
        for (int z : new int[]{15, 24}) {
            unit(level, box, 58, z, 1, n++);
            unit(level, box, 84, z, -1, n++);
        }
        scp575(level, box);
        sign(level, box, 76, 3, 14, IN, "zone.heavy.1", "zone.heavy.2", "alone");
        debris(level, box, P, 72, 14, 76, 33, 0.05F);
        shaft(level, box, FacilityPlan.SHAFT_X, FacilityPlan.SHAFT_Z);
        station(level, box);
        researchRoom(level, box);
        yard(level, box);
    }

    // ---------------------------------------------------------------- muhafaza
    /** Birim: koridordan gözlem odasına, oradan camlı duvardaki kapıyla 7x7x5'lik hücreye (eski hafif birimle aynı). */
    private void unit(WorldGenLevel level, BoundingBox box, int x, int z, int side, int n) {
        int wall = side > 0 ? x + 7 : x - 1;
        boolean ajar = n == 3;
        String name = "H-" + n;
        cellFront(level, box, wall, z, side, 7, false, Component.translatable("sign.scpkorku.cell", name), ajar);
        Direction away = side > 0 ? Direction.EAST : Direction.WEST;
        for (int dz = 3; dz <= 5; dz++) put(level, box, dz == 4 ? Blocks.DAYLIGHT_DETECTOR.defaultBlockState() : top(Blocks.SMOOTH_STONE_SLAB), wall + 2 * side, 1, z + dz);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, away), wall + 3 * side, 1, z + 4);
        put(level, box, Blocks.BARREL, wall + 5 * side, 1, z);
        signText(level, box, wall + 7 * side, 3, z + 1, away, Component.translatable("sign.scpkorku.unit", name));
        int far = side > 0 ? x : x + 6;
        cobweb(level, box, far, 5, z);
        if (ajar) bones(level, box, 1, new int[][]{{far, z + 6}, {far, z + 5}, {far + side, z + 6}});
    }

    /**
     * SCP-575'in birimi, koridorun sonunda (kullanıcı: en zoru). Loş: yalnız kontrol odasında birkaç mum yanar, hücrenin
     * lambası kırık. Hücre kalsiyumdan, içi 7x7x5 (kapanın sınırı). Gedikler (5 boşluk, 5 çatlak; biri lambanın yuvası)
     * kalsiyumla kapatılıp içeri oyuncunun kendi getirdiği güçlü bir ışık konunca yeniden kapan olur.
     */
    private void scp575(WorldGenLevel level, BoundingBox box) {
        int x = 71, z = 40, wall = 39;
        BlockState plaster = ModRegistry.CALCIUM_PLASTER.get().defaultBlockState();
        fill(level, box, plaster, x - 1, 0, wall, x + 7, 6, z + 7);
        air(level, box, x, 1, z, x + 6, 5, z + 6);
        for (int[] h : new int[][]{{x + 5, 1}, {x + 5, 2}, {x + 1, 3}, {x + 1, 4}, {x + 2, 3}}) put(level, box, Blocks.AIR, h[0], h[1], wall);
        for (int[] h : new int[][]{{x + 3, 3, wall}, {x - 1, 2, z + 2}, {x - 1, 3, z + 2}, {x + 3, 6, z + 4}, {x + 3, 2, z + 7}}) {
            put(level, box, chance(h[0], h[1], h[2]) < 0.5F ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE, h[0], h[1], h[2]);
        }
        signText(level, box, x + 4, 3, wall - 1, OUT, Component.translatable("sign.scpkorku.scp575"));
        sign(level, box, x + 6, 2, wall - 1, OUT, "light.1", "light.2");
        signText(level, box, 72, 3, 33, OUT, Component.translatable("sign.scpkorku.unit", "H-5"));
        // Kontrol odası: masa ve kanıt, iki fıçı malzeme (kalsiyum), loş mumlar
        BlockState candle = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true);
        for (int dx = 0; dx <= 2; dx++) put(level, box, top(Blocks.SMOOTH_STONE_SLAB), 69 + dx, 1, 37);
        evidence(level, box, 70, 2, 37, "scp575", "calcium");
        put(level, box, candle.setValue(CandleBlock.CANDLES, 2), 69, 2, 37);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, OUT), 70, 1, 36);
        loot(level, box, 79, 1, 38, Direction.UP, SUPPLIES);
        loot(level, box, 79, 1, 37, Direction.UP, SUPPLIES);
        put(level, box, candle, 79, 2, 37);
        put(level, box, Blocks.GRAVEL, x + 5, 1, wall - 1);
        put(level, box, rubble(0.5F), x + 1, 1, wall - 1);
        bones(level, box, 1, new int[][]{{x + 2, z + 2}, {x + 3, z + 3}, {x + 5, z + 1}, {x + 4, z + 6}, {x + 1, z + 5}, {77, 36}, {78, 35}});
        put(level, box, Blocks.SKELETON_SKULL, x + 5, 1, z + 5);
        cobweb(level, box, 69, 5, 35);
    }

    private void evidence(WorldGenLevel level, BoundingBox box, int x, int y, int z, String scp, String clue) {
        BlockPos pos = getWorldPos(x, y, z);
        if (!box.isInside(pos)) return;
        put(level, box, ModRegistry.EVIDENCE.get().defaultBlockState(), x, y, z);
        if (level.getBlockEntity(pos) instanceof EvidenceBlockEntity e) e.set(scp, clue);
    }

    // ---------------------------------------------------------------- yüzey
    /** Pompa istasyonu (eskisi gibi), batısında üst kata çıkan merdiven; üst katın döşemesi eski çatıdır. */
    private void station(WorldGenLevel level, BoundingBox box) {
        int g = depth;
        for (int x = X0; x <= X1; x++) {
            for (int z = Z0; z <= Z1; z++) {
                boolean edge = x == X0 || x == X1 || z == Z0 || z == Z1;
                int dx = x - FacilityPlan.SHAFT_X, dz = z - FacilityPlan.SHAFT_Z;
                boolean core = dx >= 3 && dx <= 7 && dz >= 3 && dz <= 7, rim = core && (dx == 3 || dx == 7 || dz == 3 || dz == 7);
                boolean stairwell = x >= 64 && x <= 65 && z >= 3 && z <= 7;
                for (int y = g + 1; y <= g + 6; y++) {
                    float c = chance(x, y, z), damp = patch(x, y, z);
                    BlockState s;
                    if (y == g + 6) s = (stairwell ? Blocks.AIR : edge ? Blocks.SMOOTH_STONE : damp < 0.3F ? Blocks.POLISHED_ANDESITE : Blocks.GRAY_CONCRETE).defaultBlockState();
                    else if (edge) s = (y == g + 1 ? damp < 0.45F ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS
                            : damp < 0.25F ? c < 0.5F ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS
                            : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState();
                    else if (rim && y == g + 5) s = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
                    else if (rim) continue; // şaftın parmaklığı
                    else if (dx == 5 && dz == 5) s = (y == g + 5 ? Blocks.IRON_BLOCK : Blocks.CHAIN).defaultBlockState(); // makara
                    else s = Blocks.AIR.defaultBlockState();
                    put(level, box, s, x, y, z);
                }
            }
        }
        // Üst kata çıkan merdiven: altı dolu, son basamak döşemede
        for (int i = 0; i <= 5; i++) {
            for (int x = 64; x <= 65; x++) {
                put(level, box, stairs(Blocks.STONE_BRICK_STAIRS, IN), x, g + 1 + i, 3 + i);
                for (int y = g + 1; y < g + 1 + i; y++) put(level, box, Blocks.DEEPSLATE_BRICKS, x, y, 3 + i);
            }
        }
        // Kapı ve iki yanında düğme
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, IN);
        put(level, box, door, DOOR_X, g + 1, Z0);
        put(level, box, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), DOOR_X, g + 2, Z0);
        BlockState button = Blocks.STONE_BUTTON.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL);
        put(level, box, button.setValue(ButtonBlock.FACING, OUT), DOOR_X + 1, g + 2, Z0 - 1);
        put(level, box, button.setValue(ButtonBlock.FACING, IN), DOOR_X + 1, g + 2, Z0 + 1);
        sign(level, box, DOOR_X + 3, g + 3, Z0 - 1, OUT, "station.1", "station.2", "station.3");
        for (int[] w : new int[][]{{75, Z0}, {77, Z0}, {65, Z0}, {X0, 9}, {X1, 6}, {74, Z1}}) put(level, box, Blocks.IRON_BARS, w[0], g + 3, w[1]);
    }

    /**
     * Üst kattaki araştırma odası, yarı yıkık: çatısı yer yer çökmüş (bir köşesi tümden), camları kırık. Vaka panosu ön
     * duvarda, Tesis Defteri köşedeki fıçıda, olay raporu (575'in ışık kanıtı) masada. Tavandan tek lamba sarkar.
     */
    private void researchRoom(WorldGenLevel level, BoundingBox box) {
        int g = depth, f = g + 7, roof = g + 11;
        for (int x = X0; x <= X1; x++) {
            for (int z = Z0; z <= Z1; z++) {
                boolean edge = x == X0 || x == X1 || z == Z0 || z == Z1;
                boolean fallen = x >= 74 && z >= 8; // çöken köşe
                for (int y = f; y <= roof + 1; y++) {
                    float c = chance(x, y, z), damp = patch(x, y + 40, z);
                    BlockState s;
                    if (y == roof + 1) {
                        if (!edge || fallen || c < 0.3F) continue;
                        s = Blocks.STONE_BRICK_SLAB.defaultBlockState();
                    } else if (y == roof) {
                        if (fallen && !(edge && c < 0.4F) || !edge && patch(x, 77, z) < 0.3F) continue; // delikler
                        s = (edge ? Blocks.SMOOTH_STONE : damp < 0.3F ? Blocks.GRAVEL : Blocks.GRAY_CONCRETE).defaultBlockState();
                    } else if (edge) {
                        if (fallen && y >= f + 2 && c < 0.5F || y == roof - 1 && c < 0.12F) continue; // kopmuş duvar
                        s = (y == f ? Blocks.STONE_BRICKS : damp < 0.3F ? c < 0.5F ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS
                                : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState();
                    } else s = Blocks.AIR.defaultBlockState();
                    put(level, box, s, x, y, z);
                }
            }
        }
        // Pencereler: kimi camı duruyor, kimi kırık
        for (int[] w : new int[][]{{66, Z0}, {67, Z0}, {75, Z0}, {76, Z0}, {X0, 5}, {X0, 7}, {X1, 4}, {X1, 6}, {68, Z1}, {69, Z1}}) {
            for (int y = f + 1; y <= f + 2; y++) put(level, box, chance(w[0], y, w[1]) < 0.55F ? Blocks.GLASS_PANE : Blocks.AIR, w[0], y, w[1]);
        }
        // Merdiven boşluğunun korkuluğu
        for (int z = 3; z <= 7; z++) put(level, box, Blocks.SPRUCE_FENCE, 66, f, z);
        for (int x = 64; x <= 65; x++) put(level, box, Blocks.SPRUCE_FENCE, x, f, 2);
        // Vaka panosu, önünde rafın üstünde mum
        put(level, box, ModRegistry.CASE_BOARD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, IN), 71, f + 1, Z0 + 1);
        for (int x = 70; x <= 72; x++) put(level, box, top(Blocks.SPRUCE_SLAB), x, f, Z0 + 1);
        put(level, box, Blocks.CANDLE, 72, f + 1, Z0 + 1);
        // Ortadaki masa: dağınık kâğıtlar, olay raporu
        for (int x = 69; x <= 73; x++) for (int z = 5; z <= 6; z++) put(level, box, top(Blocks.SPRUCE_SLAB), x, f, z);
        put(level, box, Blocks.WHITE_CARPET, 72, f + 1, 5);
        put(level, box, Blocks.WHITE_CARPET, 69, f + 1, 6);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, 73, f + 1, 6);
        evidence(level, box, 70, f + 1, 5, "scp575", "light");
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, IN), 70, f, 4);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, OUT), 72, f, 7);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST), 74, f, 8); // devrilmiş sandalye molozun içinde
        put(level, box, Blocks.GRAY_CONCRETE, 71, roof, 5);
        put(level, box, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 71, roof - 1, 5);
        // Raflar, Tesis Defteri
        for (int z = 1; z <= 6; z++) {
            for (int y = f; y <= f + 2; y++) {
                if (y > f && chance(X1 - 1, y + 80, z) > 0.7F) break;
                put(level, box, Blocks.BOOKSHELF, X1 - 1, y, z);
            }
        }
        loot(level, box, X1 - 2, f, Z0 + 1, Direction.UP, "chests/facility");
        // Çöken köşenin molozu
        for (int x = 74; x <= X1 - 1; x++) {
            for (int z = 8; z <= Z1 - 1; z++) {
                float c = chance(x, f, z);
                if (c < 0.45F) put(level, box, rubble(chance(x, f + 1, z)), x, f, z);
                if (c < 0.12F) put(level, box, Blocks.GRAVEL, x, f + 1, z);
            }
        }
        cobweb(level, box, X0 + 1, roof - 1, Z1 - 1);
        cobweb(level, box, X1 - 1, roof - 1, Z0 + 1);
        // Çatıda paslı anten
        put(level, box, Blocks.SMOOTH_STONE, X0 + 2, roof, Z0 + 2);
        for (int y = roof + 1; y <= roof + 2; y++) put(level, box, Blocks.IRON_BARS, X0 + 2, y, Z0 + 2);
    }

    /** Tel örgü, kırık kapı, çakıl yol, su deposu, trafo, sönük direk lambası (eskisi gibi; trafo batıya kaydı). */
    private void yard(WorldGenLevel level, BoundingBox box) {
        int g = depth;
        for (int x = YX0; x <= YX1; x++) {
            for (int z = YZ0; z <= YZ1; z++) {
                boolean edge = x == YX0 || x == YX1 || z == YZ0 || z == YZ1;
                if (!edge || z == YZ0 && x >= DOOR_X - 1 && x <= DOOR_X + 1) continue;
                ground(level, box, x, z);
                if ((x + z) % 4 == 0) {
                    for (int y = g + 1; y <= g + 2; y++) put(level, box, chance(x, y, z) < 0.4F ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL, x, y, z);
                } else if (chance(x, 9, z) > 0.1F) {
                    put(level, box, Blocks.IRON_BARS, x, g + 1, z);
                    if (chance(x, 10, z) > 0.25F) put(level, box, Blocks.IRON_BARS, x, g + 2, z);
                }
            }
        }
        for (int x = DOOR_X - 1; x <= DOOR_X + 1; x++) {
            for (int z = YZ0; z < Z0; z++) put(level, box, chance(x, g, z) < 0.5F ? Blocks.GRAVEL : Blocks.COARSE_DIRT, x, g, z);
        }
        put(level, box, Blocks.IRON_BARS, DOOR_X + 2, g + 1, YZ0 + 1); // devrilmiş kapı kanadı
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.hypot(dx, dz) > 2.3) continue;
                ground(level, box, 84 + dx, 4 + dz);
                for (int y = g + 1; y <= g + 4; y++) put(level, box, y == g + 3 ? Blocks.CUT_COPPER : Blocks.LIGHT_GRAY_CONCRETE, 84 + dx, y, 4 + dz);
                put(level, box, Blocks.SMOOTH_STONE_SLAB, 84 + dx, g + 5, 4 + dz);
            }
        }
        put(level, box, Blocks.CUT_COPPER, X1 + 1, g + 2, 4);
        for (int x = 57; x <= 58; x++) for (int z = 1; z <= 2; z++) {
            ground(level, box, x, z);
            put(level, box, Blocks.GRAY_CONCRETE, x, g + 1, z);
            put(level, box, x == 57 ? Blocks.IRON_BLOCK : Blocks.POLISHED_DEEPSLATE, x, g + 2, z);
        }
        ground(level, box, 59, -6);
        for (int y = g + 1; y <= g + 4; y++) put(level, box, Blocks.SPRUCE_FENCE, 59, y, -6);
        put(level, box, Blocks.REDSTONE_LAMP, 59, g + 5, -6);
    }

    /** Tel örgü ve eşya havada kalmasın: altı boşsa toprakla doldurur. */
    private void ground(WorldGenLevel level, BoundingBox box, int x, int z) {
        for (int y = depth; y >= depth - 3; y--) {
            BlockPos pos = getWorldPos(x, y, z);
            if (!box.isInside(pos) || !level.getBlockState(pos).canBeReplaced()) return;
            put(level, box, y == depth ? Blocks.COARSE_DIRT : Blocks.DIRT, x, y, z);
        }
    }
}
