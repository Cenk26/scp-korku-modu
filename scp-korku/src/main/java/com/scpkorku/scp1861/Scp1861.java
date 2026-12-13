package com.scpkorku.scp1861;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.tags.FluidTags;

import javax.annotation.Nullable;

/**
 * SCP-1861 (HMS Wintersheimer'ın Mürettebatı) ortak kuralları.
 *
 * <p>Nadiren yağmur kırmızıya döner ve sis çöker ({@link BloodRain}). Yakındaki büyük bir suda denizaltı belirir
 * ({@link SubmarineEntity}); içinden çıkan dalgıçlar ({@link DiverEntity}) oyuncuyu kendileriyle gelmeye
 * çağırır. Yağmur dinince hepsi yok olur.</p>
 *
 * <p>Kapaktan giren ya da sürüklenen, sonu gelmeyen bir koridora iner ({@link SubmarineInterior}, {@link Voyage}).
 * Dış kapağın ardında kendi dünyasının batık kopyası vardır ({@link Depths}). Giysisini çıkaran sıvıya dönüşür
 * ({@link Melting}). Çana yetişen, yeni bir kanlı yağmurla kendi dünyasına dalgıç olarak döner ({@link Returned}).</p>
 */
public final class Scp1861 {
    /** Kanlı yağmurun yarıçapı (blok). Dışına çıkan kurtulur; dalgıçlar yağmursuz yerde yığılıp kalır. */
    public static final int RADIUS = 220;

    /** Yağmurun akışı (tick). */
    public static final int SURFACE_AT = 20 * 20;
    public static final int DIVERS_AT = 38 * 20;
    public static final int DURATION = 8 * 60 * 20;
    /** Bitmesine bu kadar kala düdük çalar: dalgıçların kimi döner, kiminin sabrı taşar. */
    public static final int LAST_CALL = 70 * 20;
    /** Bitmesine bu kadar kala denizaltı dalar. */
    public static final int DIVE = 12 * 20;

    /** Kanlı yağmur 7 Minecraft gününde bir gelir. */
    public static final int DAY = 24000;
    public static final int WAIT = 7 * DAY;

    /** Denizaltının içi (biniş anından başlayarak, tick). */
    public static final int BOARDING = 12 * 20;
    public static final int CAST_OFF = 5 * 20;
    /** Giysiyi getiren dalgıç yola çıkar. */
    public static final int GIVER_AT = 8 * 20;
    /** Su girmeye başlar; her adımda sekizde bir blok yükselir, 24 adımda tavana varır. */
    public static final int FLOOD_AT = 32 * 20;
    public static final int FLOOD_STEP = 50;
    /** Giysi hâlâ alınmadıysa su bu kadar yükseldikten sonra yere bırakılır. */
    public static final int LEAVE_SUIT = 12 * 20;
    /** Her yer suyla dolduktan sonra denizaltının varması. */
    public static final int TRAVEL = 12 * 20;
    /** Kapağa yürümeyeni su kendisi dışarı çeker. */
    public static final int PULL = 25 * 20;

    /** Su dünyası: çan bu kadar sonra çalar, denizaltı bu kadar bekler. */
    public static final int STAY = 10 * 60 * 20;
    public static final int BELL = 2 * 60 * 20;

    /** Dönüş yağmuru: denizaltı çoktan yüzeydedir, dönen az sonra kıyıya çıkar. */
    public static final int RETURN_AGE = SURFACE_AT + 3 * 20;
    /** Dönen, denizaltına birini götürünce yağmur bu kadar daha sürer. */
    public static final int EXTENSION = 45 * 20;
    /** Götürülen köylü bu kadar sonra dalgıç olarak çıkar. */
    public static final int RECRUIT = 30 * 20;

    /** Bir oyuncunun çevresinde iki söz arasındaki süre. */
    public static final int TALK_EVERY = 6 * 20 + 10;

    /** Bir oyuncunun çevresindeki en çok dalgıç. */
    public static final int MAX_DIVERS = 4;

    /** Denizaltının yarı boyu ve yarı eni; bu kadar açık su gerekir. */
    private static final int HALF_LENGTH = 15;
    private static final int HALF_WIDTH = 3;

    private Scp1861() {}

    /** Denizaltının içi ya da su dünyası. */
    public static boolean isBeyond(Level level) {
        return SubmarineInterior.isInside(level) || Depths.isDepths(level);
    }

    /** @param alongX denizaltı doğu-batı doğrultusunda mı durur (değilse kuzey-güney) */
    public record Berth(BlockPos pos, boolean alongX) {}

    /** Oyuncunun çevresinde denizaltının sığacağı en uygun suyu arar. Yalnızca yüklü alanlara bakar. */
    @Nullable
    public static Berth findWater(ServerLevel level, BlockPos near) {
        Berth best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -112; dx <= 112; dx += 4) {
            for (int dz = -112; dz <= 112; dz += 4) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist < 24 || dist > 112) continue;
                int x = near.getX() + dx, z = near.getZ() + dz;
                int y = waterLevel(level, x, z);
                if (y == Integer.MIN_VALUE) continue;
                int depth = y + 1 - level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                double score = Math.abs(dist - 50) - Math.min(depth, 5) * 6 + level.random.nextInt(16);
                if (score >= bestScore) continue;
                boolean first = level.random.nextBoolean();
                for (int i = 0; i < 2; i++) {
                    boolean alongX = (i == 0) == first;
                    if (fits(level, x, y, z, alongX)) {
                        best = new Berth(new BlockPos(x, y, z), alongX);
                        bestScore = score;
                        break;
                    }
                }
            }
        }
        return best;
    }

    private static boolean fits(ServerLevel level, int x, int y, int z, boolean alongX) {
        for (int a = -HALF_LENGTH; a <= HALF_LENGTH; a += 3) {
            for (int b = -HALF_WIDTH; b <= HALF_WIDTH; b += HALF_WIDTH) {
                if (waterLevel(level, x + (alongX ? a : b), z + (alongX ? b : a)) != y) return false;
            }
        }
        return true;
    }

    /** Gökyüzüne açık suyun en üst bloğunun yüksekliği; su yoksa ya da alan yüklü değilse MIN_VALUE. */
    private static int waterLevel(ServerLevel level, int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) return Integer.MIN_VALUE;
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        return level.getFluidState(new BlockPos(x, y, z)).is(FluidTags.WATER) ? y : Integer.MIN_VALUE;
    }
}
