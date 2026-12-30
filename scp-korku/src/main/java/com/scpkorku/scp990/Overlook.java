package com.scpkorku.scp990;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Rüyanın manzarası (SCP-990 sayfasındaki resim): bir tepedeki parkta, uçurumun kenarında kuzeye bakan bir bank; aşağıda
 * nehir, evler ve şehir. Yerel konumlar kullanılır: bank (0, 0, 0) çevresinde, y = 0 çimenin üstü, -z şehrin yönü.
 * Aynı manzara her {@link #PERIOD} blokta bir yinelenir; aynı anda iki kişi rüya görürse her biri kendi tepesinde olur.
 *
 * <p>Her blok yalnızca konumdan hesaplanır: {@link DreamGenerator} chunk'ları birbirinden bağımsız üretir, istemci de
 * sönecek pencereleri ({@link #litWindows}) sunucuya sormadan bilir.
 */
public final class Overlook {
    public static final int PERIOD = 1024, GROUND = 100;
    /** Manzara değişirse artır: eski dünyalarda yeni bir yere kurulur. */
    private static final int VERSION = 1;
    /** Vadinin tabanı ve manzaranın sınırları. */
    static final int VALLEY = -24, MIN_X = -150, MAX_X = 150, MIN_Z = -172, MAX_Z = 70;
    /** Son füzenin düştüğü yer: kulelerin ortası. */
    public static final Vec3 IMPACT = new Vec3(14.5, VALLEY, -114.5);

    /** Oyuncunun yerleri: önce bankın arkasında ayakta, sonra adamın yanında oturur. */
    public static final Vec3 BEHIND = new Vec3(1.35, 0.0, 3.4), SEAT = new Vec3(1.3, 0.0, 0.42);
    static final Vec3 MAN_SEAT = new Vec3(-0.38, 0.0, 0.42), MAN_EDGE = new Vec3(-0.75, 0.0, -1.45);

    interface Canvas {
        void set(int x, int y, int z, BlockState state);
    }

    private record Piece(int x0, int z0, int x1, int z1, Consumer<Canvas> draw) {}

    /** Yanan bir pencere ve elektriğin gittiği sıra (0 önce). */
    public record Lit(int x, int y, int z, BlockState dark, int wave) {}

    public static final int WAVES = 14;

    private Overlook() {}

    static BlockPos origin(int slot) {
        return new BlockPos(slot * PERIOD, GROUND, VERSION * PERIOD);
    }

    /** Bu konumun ait olduğu tepenin köşesi. */
    public static BlockPos originAt(double x) {
        return new BlockPos(Mth.floor((x + PERIOD / 2.0) / PERIOD) * PERIOD, GROUND, VERSION * PERIOD);
    }

    static int local(int world) {
        return Math.floorMod(world + PERIOD / 2, PERIOD) - PERIOD / 2;
    }

    // ------------------------------------------------------------------ hesap

    /** 0-1 arası, yalnızca konumdan gelen rastgele sayı. */
    static float rnd(int a, int b, int c) {
        int h = a * 0x1F1F1F1F ^ b * 0x5BD1E995 ^ c * 0x27D4EB2D;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        h *= 0xC2B2AE35;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    private static float noise(float x, float z, int seed) {
        int ix = Mth.floor(x), iz = Mth.floor(z);
        float fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        return Mth.lerp(fz, Mth.lerp(fx, rnd(ix, iz, seed), rnd(ix + 1, iz, seed)), Mth.lerp(fx, rnd(ix, iz + 1, seed), rnd(ix + 1, iz + 1, seed)));
    }

    private static float edge(int x) {
        return -2.0F - Math.min(15.0F, Math.max(0, Math.abs(x) - 9) * 0.45F);
    }

    /** Çimenin üstü. */
    static int height(int x, int z) {
        float e = edge(x);
        if (z >= e) {
            float far = Mth.clamp((Math.max(Math.abs(x) - 9, z - 9)) / 14.0F, 0.0F, 1.0F);
            return Math.round(far * (noise(x / 9.0F, z / 9.0F, 1) * 3.0F - 0.8F + Math.max(0, z - 14) * 0.10F));
        }
        float down = (e - z) * 0.92F;
        if (down < -VALLEY) return -Math.round(Math.min(-VALLEY, down + (noise(x / 5.0F, z / 5.0F, 2) - 0.5F) * Math.min(3.0F, down * 0.5F)));
        return VALLEY;
    }

    private static float river(int x) {
        return -43.0F + 5.0F * Mth.sin(x / 26.0F) + 2.0F * Mth.sin(x / 9.0F);
    }

    private static boolean bridge(int x) {
        return x >= 20 && x <= 24;
    }

    // ------------------------------------------------------------------ arazi

    static void terrain(int x, int z, Canvas c) {
        if (x < MIN_X || x > MAX_X || z < MIN_Z || z > MAX_Z) return;
        int h = height(x, z);
        BlockState top = Blocks.GRASS_BLOCK.defaultBlockState(), under = Blocks.DIRT.defaultBlockState();
        float wet = Math.abs(z - river(x));
        if (h == VALLEY && wet < 6.0F) {
            // Nehir: taş kıyı, iki blok derin su
            if (wet < 5.0F) {
                for (int y = VALLEY - 6; y < h - 3; y++) c.set(x, y, z, Blocks.STONE.defaultBlockState());
                c.set(x, h - 3, z, Blocks.GRAVEL.defaultBlockState());
                c.set(x, h - 2, z, Blocks.WATER.defaultBlockState());
                if (bridge(x)) c.set(x, h - 1, z, Blocks.STONE_BRICKS.defaultBlockState());
                return;
            }
            top = under = Blocks.STONE_BRICKS.defaultBlockState();
        } else if (z < -66 && h == VALLEY) {
            int lx = Math.floorMod(x + 5, 14), lz = Math.floorMod(-z - 68, 14);
            if (lx > 10 || lz > 10) top = lx == 12 && lz % 4 < 2 || lz == 12 && lx % 4 < 2 ? Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState() : Blocks.GRAY_CONCRETE.defaultBlockState();
            else if (rnd(x, z, 5) < 0.4F) top = Blocks.COARSE_DIRT.defaultBlockState();
        } else if (path(x, z)) {
            top = ModRegistry.DREAM_PATH.get().defaultBlockState();
        } else if (rnd(x, z, 3) < (h < -2 ? 0.22F : 0.07F)) {
            top = rnd(x, z, 4) < 0.5F ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.PODZOL.defaultBlockState();
        }
        for (int y = VALLEY - 6; y < h - 1; y++) c.set(x, y, z, y < h - 4 ? Blocks.STONE.defaultBlockState() : under);
        c.set(x, h - 1, z, top);

        // Yerdeki otlar ve dökülmüş yapraklar; bankın önü ve yol açık kalır.
        if (h <= VALLEY || path(x, z) || Math.abs(x) <= 2 && z >= -1 && z <= 1) return;
        float g = rnd(x, z, 6);
        if (z > -3 && rnd(x, z, 7) < 0.34F && Mth.square(x + 5) + z * z < 80) c.set(x, h, z, ModRegistry.DREAM_LITTER.get().defaultBlockState());
        else if (g < 0.20F && !(Math.abs(x) < 6 && z < 0)) c.set(x, h, z, Blocks.GRASS.defaultBlockState());
        else if (g < 0.215F && z > 4) c.set(x, h, z, Blocks.DEAD_BUSH.defaultBlockState());
    }

    private static boolean path(int x, int z) {
        int mid = 4 + Math.round(Mth.sin(x / 11.0F) * 1.4F);
        return Math.abs(x) < 34 && z >= mid - 1 && z <= mid + 1 || Math.abs(x + 2 - Math.round(Mth.sin(z / 8.0F) * 1.5F)) <= 1 && z > 4 && z < 44;
    }

    // ------------------------------------------------------------------ nesneler

    /** İlk kullanımda bir kez hazırlanır (üretici iş parçacıkları ortak kullanır). */
    private static final class Holder {
        static final List<Piece> PIECES = pieces();
        static final List<Lit> LIT = lit();
    }

    /** Bu alana (yerel) değen nesneleri çizer. */
    static void objects(int x0, int z0, int x1, int z1, Canvas c) {
        for (Piece p : Holder.PIECES) if (p.x0 <= x1 && p.x1 >= x0 && p.z0 <= z1 && p.z1 >= z0) p.draw.accept(c);
    }

    public static List<Lit> litWindows() {
        return Holder.LIT;
    }

    private static List<Lit> lit() {
        List<Lit> out = new ArrayList<>();
        Canvas eye = (x, y, z, s) -> {
            if (!s.hasProperty(DreamBlock.Facade.LOOK)) return;
            int look = s.getValue(DreamBlock.Facade.LOOK);
            if (look < 1 || look > 3) return;
            // Karanlık ufuktan tepeye doğru, mahalle mahalle ilerler.
            float far = (z - MIN_Z) / (float) (-46 - MIN_Z) + (rnd(Math.floorDiv(x + 5, 14), Math.floorDiv(z, 14), 60) - 0.5F) * 0.22F;
            out.add(new Lit(x, y, z, s.setValue(DreamBlock.Facade.LOOK, 0), Mth.clamp((int) (far * WAVES), 0, WAVES - 1)));
        };
        for (Piece p : Holder.PIECES) p.draw.accept(eye);
        return List.copyOf(out);
    }

    private static List<Piece> pieces() {
        List<Piece> out = new ArrayList<>();
        park(out);
        trees(out);
        village(out);
        city(out);
        return List.copyOf(out);
    }

    private static void park(List<Piece> out) {
        out.add(new Piece(-14, -5, 14, 5, c -> {
            for (int i = 0; i < 3; i++) c.set(i - 1, 0, 0, ModRegistry.DREAM_BENCH.get().defaultBlockState().setValue(DreamBlock.Part.PART, i));
            for (int x = -13; x <= 13; x++) {
                if (x == -6 || x == 10) continue; // iki yerinden kopmuş
                c.set(x, height(x, -4), -4, ModRegistry.DREAM_RAIL.get().defaultBlockState());
            }
            c.set(4, 0, 1, ModRegistry.DREAM_BIN.get().defaultBlockState());
        }));
        // Sokak lambaları: biri bankın yanında, ötekiler arkadaki yolda ormana doğru
        for (int[] at : new int[][]{{-4, 1}, {12, 2}, {-15, 6}, {1, 13}, {-5, 24}, {1, 36}}) {
            int x = at[0], z = at[1], h = height(x, z);
            out.add(new Piece(x, z, x, z, c -> {
                for (int i = 0; i < 3; i++) c.set(x, h + i, z, ModRegistry.DREAM_LAMP.get().defaultBlockState().setValue(DreamBlock.Part.PART, i));
            }));
        }
    }

    // ------------------------------------------------------------------ ağaçlar

    private static void trees(List<Piece> out) {
        // Resmin sol üstünü çerçeveleyen yaşlı ağaç
        out.add(new Piece(-16, -9, 0, 7, c -> {
            BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState();
            for (int y = 0; y < 8; y++) {
                c.set(-8, y, -1, log);
                c.set(-9, y, -1, log);
                if (y < 6) c.set(-8, y, 0, log);
            }
            for (int i = 1; i <= 4; i++) c.set(-8 + i, 6 + i / 2, -1 - i / 3, Blocks.DARK_OAK_WOOD.defaultBlockState());
            for (int i = 1; i <= 3; i++) c.set(-9 - i, 6 + i / 2, i / 2, Blocks.DARK_OAK_WOOD.defaultBlockState());
            blob(c, -9, 10, -1, 4.4F, 2.7F, 11);
            blob(c, -4, 9, -2, 3.3F, 1.9F, 12);
            blob(c, -12, 8, 1, 2.8F, 1.8F, 13);
        }));
        for (int gx = MIN_X / 5; gx <= MAX_X / 5; gx++) {
            for (int gz = -9; gz <= MAX_Z / 5; gz++) {
                int x = gx * 5 + (int) (rnd(gx, gz, 20) * 4), z = gz * 5 + (int) (rnd(gx, gz, 21) * 4), seed = gx * 91 + gz;
                boolean slope = z < edge(x), forest = !slope && (Math.abs(x) > 17 || z > 10);
                if (path(x, z) || path(x - 1, z) || path(x + 1, z) || Math.abs(x) < 4 && z < 16) continue;
                int h = height(x, z);
                if (forest ? rnd(gx, gz, 22) > 0.66F : !slope || h <= VALLEY || rnd(gx, gz, 22) > (Math.abs(x) > 13 ? 0.5F : 0.28F)) continue;
                // Yamaçtakiler alçaktır: manzarayı kapatmasın
                boolean low = slope && Math.abs(x) < 26 || z > -4 && z < 9 && Math.abs(x) < 22;
                boolean bare = rnd(gx, gz, 23) < 0.16F;
                out.add(new Piece(x - 4, z - 4, x + 4, z + 4, c -> tree(c, x, h, z, seed, low, bare)));
            }
        }
    }

    private static void tree(Canvas c, int x, int h, int z, int seed, boolean low, boolean bare) {
        int tall = low ? 2 + (int) (rnd(seed, 1, 30) * 2) : 5 + (int) (rnd(seed, 1, 30) * 5);
        BlockState log = (rnd(seed, 2, 30) < 0.3F ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG).defaultBlockState();
        for (int y = 0; y < tall; y++) c.set(x, h + y, z, log);
        if (bare && !low) {
            for (int i = 0; i < 4; i++) {
                Direction d = Direction.from2DDataValue(i);
                int y = h + tall - 1 - i % 3;
                c.set(x + d.getStepX(), y, z + d.getStepZ(), Blocks.OAK_FENCE.defaultBlockState().setValue(side(d.getOpposite()), true));
            }
            return;
        }
        float r = low ? 1.7F : 2.3F + rnd(seed, 3, 30) * 0.9F;
        blob(c, x, h + tall, z, r, low ? 1.4F : r * 0.8F, seed);
        if (!low) blob(c, x + (rnd(seed, 4, 30) < 0.5F ? 1 : -1), h + tall - 2, z + (rnd(seed, 5, 30) < 0.5F ? 1 : -1), r * 0.8F, 1.3F, seed + 7);
    }

    private static net.minecraft.world.level.block.state.properties.BooleanProperty side(Direction d) {
        return switch (d) {
            case NORTH -> CrossCollisionBlock.NORTH;
            case SOUTH -> CrossCollisionBlock.SOUTH;
            case EAST -> CrossCollisionBlock.EAST;
            default -> CrossCollisionBlock.WEST;
        };
    }

    private static void blob(Canvas c, int cx, int cy, int cz, float r, float ry, int seed) {
        BlockState leaves = (rnd(seed, 9, 31) < 0.25F ? Blocks.DARK_OAK_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int n = Mth.ceil(r), m = Mth.ceil(ry);
        for (int x = -n; x <= n; x++)
            for (int y = -m; y <= m; y++)
                for (int z = -n; z <= n; z++)
                    if ((x * x + z * z) / (r * r) + y * y / (ry * ry) < 1.05F - rnd(cx + x, cy + y, cz + z) * 0.45F) c.set(cx + x, cy + y, cz + z, leaves);
    }

    // ------------------------------------------------------------------ şehir

    private static final BlockState AIRLESS = Blocks.STONE.defaultBlockState();

    /** Nehrin iki kıyısındaki kiremit çatılı evler. */
    private static void village(List<Piece> out) {
        for (int row = 0; row < 2; row++) {
            for (int i = -15; i <= 15; i++) {
                int x = i * 9 + (int) (rnd(i, row, 40) * 3) + row * 4, z = -56 - row * 8 - (int) (rnd(i, row, 41) * 2);
                if (rnd(i, row, 42) < 0.14F || x > 15 && x < 26) continue;
                int seed = i * 31 + row;
                out.add(new Piece(x - 1, z - 6, x + 8, z + 1, c -> house(c, x, z, 5 + (int) (rnd(seed, 0, 43) * 3), 3 + (int) (rnd(seed, 1, 43) * 2), seed)));
            }
        }
        // Kilise: çan kulesi evlerin üstünde yükselir
        out.add(new Piece(-34, -74, -16, -62, c -> {
            BlockState wall = facade(ModRegistry.DREAM_PLASTER.get(), 4);
            for (int x = -30; x <= -20; x++)
                for (int z = -71; z <= -67; z++) for (int y = 0; y < 6; y++) c.set(x, VALLEY + y, z, y == 3 && x % 3 == 0 ? facade(ModRegistry.DREAM_PLASTER.get(), 0) : wall);
            gable(c, -30, -20, -71, -67, VALLEY + 6);
            for (int x = -33; x <= -30; x++)
                for (int z = -71; z <= -68; z++) for (int y = 0; y < 14; y++) c.set(x, VALLEY + y, z, y == 11 ? facade(ModRegistry.DREAM_PLASTER.get(), 0) : wall);
            for (int y = 0; y < 8; y++) {
                int k = y / 3;
                for (int x = -33 + k; x <= -30 - k; x++) for (int z = -71 + k; z <= -68 - k; z++) c.set(x, VALLEY + 14 + y, z, Blocks.OXIDIZED_CUT_COPPER.defaultBlockState());
            }
            c.set(-32, VALLEY + 20, -70, Blocks.OXIDIZED_CUT_COPPER.defaultBlockState());
            c.set(-32, VALLEY + 21, -70, Blocks.LIGHTNING_ROD.defaultBlockState());
        }));
    }

    private static void house(Canvas c, int x, int z, int w, int tall, int seed) {
        Block style = (rnd(seed, 2, 43) < 0.65F ? ModRegistry.DREAM_PLASTER : ModRegistry.DREAM_BRICK).get();
        int d = 4;
        for (int i = 0; i < w; i++)
            for (int k = 0; k <= d; k++)
                for (int y = 0; y < tall; y++) {
                    boolean rim = i == 0 || i == w - 1 || k == 0 || k == d, corner = (i == 0 || i == w - 1) && (k == 0 || k == d);
                    c.set(x + i, VALLEY + y, z - k, !rim ? AIRLESS : facade(style, corner || y == 0 && i % 2 == 0 ? 4 : window(x + i, y, z - k, 0.42F)));
                }
        gable(c, x, x + w - 1, z - d, z, VALLEY + tall);
        c.set(x + 1, VALLEY + tall + 2, z - 1, Blocks.BRICKS.defaultBlockState());
        c.set(x + 1, VALLEY + tall + 3, z - 1, Blocks.BRICK_WALL.defaultBlockState());
    }

    /** Doğu-batı uzanan beşik çatı. */
    private static void gable(Canvas c, int x0, int x1, int z0, int z1, int y) {
        BlockState roof = ModRegistry.DREAM_ROOF.get().defaultBlockState();
        for (int k = 0; z0 - 1 + k <= z1 + 1 - k; k++) {
            int a = z0 - 1 + k, b = z1 + 1 - k;
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                if (a == b) {
                    c.set(x, y + k, a, roof.setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
                    continue;
                }
                c.set(x, y + k, a, roof.setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
                c.set(x, y + k, b, roof.setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
                if (x >= x0 && x <= x1) for (int z = a + 1; z < b; z++) c.set(x, y + k, z, facade(ModRegistry.DREAM_PLASTER.get(), 4));
            }
        }
    }

    private static BlockState facade(Block style, int look) {
        return style.defaultBlockState().setValue(DreamBlock.Facade.LOOK, look);
    }

    private static int window(int x, int y, int z, float lit) {
        return rnd(x, y, z) < lit ? 1 + (int) (rnd(x, y, z + 7777) * 2.999F) : 0;
    }

    private static void city(List<Piece> out) {
        for (int gz = 0; gz < 7; gz++) {
            for (int gx = -10; gx <= 10; gx++) {
                int x = gx * 14 - 5, z = -78 - gz * 14, seed = gx * 57 + gz * 13;
                float r = rnd(gx, gz, 50), size = rnd(gx, gz, 51);
                int fromCentre = Math.abs(gx - 1) + Math.abs(gz - 3);
                if (gx == -2 && gz == 0 || gx == -3 && gz == 0) continue; // kilise meydanı
                Consumer<Canvas> draw;
                if (fromCentre == 0) draw = c -> tower(c, x + 1, z + 1, 9, 9, 37, ModRegistry.DREAM_TOWER.get(), seed, true);
                else if (fromCentre == 1) draw = c -> tower(c, x + 1, z + 2, 8, 7, 22 + (int) (size * 9), ModRegistry.DREAM_TOWER.get(), seed, size > 0.5F);
                else if (gz == 2 && (gx == -6 || gx == -5)) draw = c -> factory(c, x, z, seed);
                else if (gz == 5 && gx == 6) draw = c -> mast(c, x + 5, z + 5);
                else if (r < 0.10F) draw = c -> {
                    for (int i = 0; i < 6; i++) tree(c, x + 1 + (int) (rnd(seed, i, 52) * 9), VALLEY, z + 1 + (int) (rnd(seed, i, 53) * 9), seed + i, false, false);
                };
                else if (r < 0.52F) draw = c -> {
                    // İki sıra uzun beton blok
                    int tall = 8 + (int) (size * 7);
                    tower(c, x, z, 11, 4, tall, ModRegistry.DREAM_PANEL.get(), seed, false);
                    tower(c, x, z + 7, 11, 4, tall - (int) (rnd(seed, 3, 52) * 4), ModRegistry.DREAM_PANEL.get(), seed + 1, false);
                };
                else if (r < 0.70F) draw = c -> tower(c, x + 1, z + 1, 8, 8, 13 + (int) (size * 8), ModRegistry.DREAM_PANEL.get(), seed, size > 0.7F);
                else draw = c -> tower(c, x, z, 10, 9, 5 + (int) (size * 5), (size < 0.6F ? ModRegistry.DREAM_BRICK : ModRegistry.DREAM_PLASTER).get(), seed, false);
                out.add(new Piece(x - 4, z - 4, x + 15, z + 15, draw));
            }
        }
    }

    private static void tower(Canvas c, int x, int z, int w, int d, int tall, Block style, int seed, boolean light) {
        boolean panel = style == ModRegistry.DREAM_PANEL.get();
        for (int i = 0; i < w; i++) {
            for (int k = 0; k < d; k++) {
                boolean rim = i == 0 || i == w - 1 || k == 0 || k == d - 1, corner = (i == 0 || i == w - 1) && (k == 0 || k == d - 1);
                boolean end = panel && (i == 0 || i == w - 1);
                for (int y = 0; y < tall; y++) {
                    int look = corner || y == 0 || y == tall - 1 || end ? 4 : window(x + i, y, z + k, 0.38F);
                    if (look == 0 && panel && i % 3 == 1) look = 5;
                    c.set(x + i, VALLEY + y, z + k, rim ? facade(style, look) : AIRLESS);
                }
            }
        }
        // Çatıdaki makine dairesi, anten
        int bx = x + 2 + (int) (rnd(seed, 0, 54) * (w - 5)), bz = z + d / 2;
        for (int i = 0; i < 2; i++) c.set(bx + i, VALLEY + tall, bz, facade(style, 4));
        if (light) {
            for (int y = 1; y < 4; y++) c.set(bx, VALLEY + tall + y, bz, Blocks.IRON_BARS.defaultBlockState());
            c.set(bx, VALLEY + tall + 4, bz, ModRegistry.DREAM_BEACON.get().defaultBlockState());
        }
    }

    private static void factory(Canvas c, int x, int z, int seed) {
        tower(c, x, z, 11, 8, 6, ModRegistry.DREAM_BRICK.get(), seed, false);
        for (int i = 0; i < 2; i++) {
            int cx = x + 2 + i * 5, cz = z + 9, tall = 24 + (int) (rnd(seed, i, 55) * 5);
            for (int y = 0; y < tall; y++) {
                BlockState s = (y > tall - 9 && (tall - y) / 2 % 2 == 0 ? Blocks.WHITE_CONCRETE : y > tall - 9 ? Blocks.RED_CONCRETE : Blocks.BRICKS).defaultBlockState();
                c.set(cx, VALLEY + y, cz, s);
                c.set(cx + 1, VALLEY + y, cz, s);
                c.set(cx, VALLEY + y, cz + 1, s);
                c.set(cx + 1, VALLEY + y, cz + 1, s);
            }
            c.set(cx, VALLEY + tall, cz, ModRegistry.DREAM_BEACON.get().defaultBlockState());
        }
    }

    /** Radyo kulesi: kırmızı beyaz, tepesinde ağır ağır yanıp sönen ışık. */
    private static void mast(Canvas c, int x, int z) {
        for (int y = 0; y < 46; y++) {
            BlockState s = (y / 4 % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState();
            if (y < 14) {
                int k = (13 - y) / 5;
                for (int[] d : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) c.set(x + d[0] * (k + 1), VALLEY + y, z + d[1] * (k + 1), s);
            } else c.set(x, VALLEY + y, z, s);
        }
        c.set(x, VALLEY + 46, z, ModRegistry.DREAM_BEACON.get().defaultBlockState());
        c.set(x + 1, VALLEY + 28, z, ModRegistry.DREAM_BEACON.get().defaultBlockState());
    }
}
