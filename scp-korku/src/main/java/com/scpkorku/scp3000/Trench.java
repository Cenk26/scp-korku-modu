package com.scpkorku.scp3000;

import com.mojang.datafixers.util.Pair;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * SCP-3000'in yattığı hendek. Dünyada tek bir tane vardır: yeri ve şekli yalnızca dünyanın tohumundan hesaplanır,
 * bu yüzden chunk'lar hangi sırayla üretilirse üretilsin aynı çıkar. Hendeği {@link TrenchFeature} oyar,
 * gövdeyi istemci çizer ({@link Body}).
 *
 * <p>Yol düğümleri {@link #STEP} blokta birdir; 0. düğüm yuvanın ağzıdır, baş oradan hendeğe bakar.
 */
public final class Trench {
    private static final Logger LOG = LogUtils.getLogger();

    /** Gövdenin hendek boyunca uzunluğu (kullanıcının kararı: 300-500 blok). */
    public static final int LENGTH = 420;
    public static final int STEP = 4;
    /** Gövdenin yarıçapı: 9 blok kalınlık. */
    public static final float RADIUS = 4.5F;
    /** Hendeğin dibi, kenarındaki deniz tabanından bu kadar aşağıda. */
    private static final int DEPTH = 26;
    /** Dipteki yarı genişlik; yukarı çıktıkça açılır. */
    static final double BOTTOM_HALF = 8.5;
    static final double FLARE = 0.42;
    /** Yuvanın (mağaranın) yarıçapları. */
    static final double DEN_RADIUS = 13.0, DEN_HEIGHT = 6.5;

    private static final Map<ServerLevel, Optional<Trench>> PLANS = new WeakHashMap<>();

    final long seed;
    /** Yol düğümleri ve her düğümde hendeğin dibi (ilk boş blok). */
    final double[] px, pz;
    final int[] bottom;
    /** Yuvanın ortası; hendeğin başından geriye, kayanın içine oyulmuş. */
    final Vec3 den;
    final SimplexNoise noise;
    public final Body body;

    private Trench(long seed, double[] px, double[] pz, int[] bottom) {
        this.seed = seed;
        this.px = px;
        this.pz = pz;
        this.bottom = bottom;
        this.noise = new SimplexNoise(new LegacyRandomSource(seed));
        Vec3 t = tangent(0);
        this.den = new Vec3(px[0] - t.x * 6.0, bottom[0] + 2.0, pz[0] - t.z * 6.0);
        this.body = shapeBody(t);
    }

    // ------------------------------------------------------------------ bulma

    /** Bu dünyanın hendeği; üst dünya değilse ya da derin okyanus yoksa boş. İlk çağrı hesaplar (biraz sürer). */
    public static Optional<Trench> of(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return Optional.empty();
        synchronized (PLANS) {
            return PLANS.computeIfAbsent(level, Trench::plan);
        }
    }

    private static Optional<Trench> plan(ServerLevel level) {
        long seed = level.getSeed();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState state = level.getChunkSource().randomState();
        Climate.Sampler sampler = state.sampler();
        BiomeSource biomes = generator.getBiomeSource();
        int sea = generator.getSeaLevel();
        Predicate<Holder<Biome>> deep = h -> h.is(BiomeTags.IS_DEEP_OCEAN);
        RandomSource random = RandomSource.create(seed ^ 0x3000A11A5E5L);

        for (int attempt = 0; attempt < 20; attempt++) {
            double a = random.nextDouble() * Math.PI * 2.0;
            int far = 900 + attempt * 300 + random.nextInt(400);
            Pair<BlockPos, Holder<Biome>> found = biomes.findBiomeHorizontal((int) (Math.cos(a) * far), sea, (int) (Math.sin(a) * far),
                    640, 32, deep, random, true, sampler);
            if (found == null) continue;
            BlockPos start = found.getFirst();

            // Derin okyanusta en uzun kalan yönü seç.
            double heading = 0.0;
            int best = -1;
            for (int i = 0; i < 12; i++) {
                double h = i * Math.PI / 6.0;
                int inside = 0;
                for (int d = 0; d <= LENGTH; d += 30) {
                    int x = start.getX() + (int) (Math.cos(h) * d), z = start.getZ() + (int) (Math.sin(h) * d);
                    if (deep.test(biomes.getNoiseBiome(x >> 2, sea >> 2, z >> 2, sampler))) inside++;
                }
                if (inside > best) {
                    best = inside;
                    heading = h;
                }
            }
            if (best < LENGTH / 30 - 1) continue;

            int n = LENGTH / STEP + 4;
            double[] px = new double[n], pz = new double[n];
            int[] floor = new int[n];
            double phase = random.nextDouble() * Math.PI * 2.0, phase2 = random.nextDouble() * Math.PI * 2.0;
            double x = start.getX() + 0.5, z = start.getZ() + 0.5;
            int shallow = 0;
            for (int i = 0; i < n; i++) {
                double s = i * STEP;
                double h = heading + 0.38 * Math.sin(s / 85.0 + phase) + 0.16 * Math.sin(s / 33.0 + phase2);
                px[i] = x;
                pz[i] = z;
                floor[i] = generator.getBaseHeight((int) Math.floor(x), (int) Math.floor(z), Heightmap.Types.OCEAN_FLOOR_WG, level, state);
                if (floor[i] > sea - 18) shallow++;
                x += Math.cos(h) * STEP;
                z += Math.sin(h) * STEP;
            }
            if (shallow > n / 8) continue;

            int[] bottom = bottoms(floor, level.getMinBuildHeight());
            Trench trench = new Trench(seed, px, pz, bottom);
            LOG.info("[{}] SCP-3000 hendeği: {} {} {} (deneme {})", ScpKorku.MODID,
                    (int) px[0], bottom[0], (int) pz[0], attempt + 1);
            return Optional.of(trench);
        }
        LOG.info("[{}] SCP-3000 hendeği için derin okyanus bulunamadı", ScpKorku.MODID);
        return Optional.empty();
    }

    /** Kenardaki en alçak tabandan {@link #DEPTH} aşağısı, yumuşatılmış. */
    private static int[] bottoms(int[] floor, int minY) {
        int n = floor.length;
        double[] low = new double[n];
        for (int i = 0; i < n; i++) {
            int m = Integer.MAX_VALUE;
            for (int j = Math.max(0, i - 4); j <= Math.min(n - 1, i + 4); j++) m = Math.min(m, floor[j]);
            low[i] = m;
        }
        int[] bottom = new int[n];
        for (int i = 0; i < n; i++) {
            double sum = 0;
            int count = 0;
            for (int j = Math.max(0, i - 5); j <= Math.min(n - 1, i + 5); j++, count++) sum += low[j];
            bottom[i] = Math.max(minY + 14, (int) Math.round(sum / count) - DEPTH);
        }
        return bottom;
    }

    // ------------------------------------------------------------------ yol

    int nodes() {
        return px.length;
    }

    /** Yolun i. düğümündeki yatay yönü (birim). */
    Vec3 tangent(int i) {
        int a = Mth.clamp(i - 1, 0, px.length - 2), b = Math.min(px.length - 1, a + 2);
        double dx = px[b] - px[a], dz = pz[b] - pz[a], len = Math.sqrt(dx * dx + dz * dz);
        return new Vec3(dx / len, 0.0, dz / len);
    }

    /** Yol boyunca s blok ötedeki nokta; y = hendeğin dibi. */
    Vec3 at(double s) {
        double f = Mth.clamp(s / STEP, 0.0, px.length - 1.0001);
        int i = (int) f;
        double t = f - i;
        return new Vec3(Mth.lerp(t, px[i], px[i + 1]), Mth.lerp(t, bottom[i], bottom[i + 1]), Mth.lerp(t, pz[i], pz[i + 1]));
    }

    /** Hendeğin kaplayabileceği en geniş alan (yuva dahil). */
    public boolean near(double x, double z, double margin) {
        double m = margin + 40.0;
        for (int i = 0; i < px.length; i += 4) {
            if (Math.abs(px[i] - x) < m && Math.abs(pz[i] - z) < m) return true;
        }
        return Math.abs(den.x - x) < m && Math.abs(den.z - z) < m;
    }

    /** Yuvanın ortası (komutlar için). */
    public Vec3 den() {
        return den;
    }

    /** Hendeğin içinde, yuvaya 45 blok uzakta, gövdenin üstünde suda bir nokta (komutlar için). */
    public Vec3 lookout() {
        return at(45.0).add(0.0, 13.0, 0.0);
    }

    // ------------------------------------------------------------------ gövde

    private Body shapeBody(Vec3 t) {
        double denFloor = den.y - DEN_HEIGHT + 0.5;
        // Baş yuvanın ağzında, hendeğe bakar; boyun arkasındaki zeminden çıkar.
        Vec3 home = new Vec3(den.x + t.x * 3.0, denFloor + 1.2, den.z + t.z * 3.0);
        Vec3 root = new Vec3(den.x - t.x * 3.5, denFloor - 0.6, den.z - t.z * 3.5);
        float yaw = (float) (Mth.atan2(t.z, t.x) * Mth.RAD_TO_DEG) - 90.0F;

        int count = 0;
        float[] bx = new float[LENGTH], by = new float[LENGTH], bz = new float[LENGTH], br = new float[LENGTH];
        // Boyun zeminin altından kıvrılıp hendeğin altına iner.
        Vec3 under = new Vec3(den.x, denFloor - 9.0, den.z);
        Vec3 join = at(16.0).add(0.0, -7.0, 0.0);
        for (int i = 0; i <= 12; i++) {
            double k = i / 12.0;
            Vec3 a = root.lerp(under, k), b = under.lerp(join, k), p = a.lerp(b, k);
            bx[count] = (float) p.x;
            by[count] = (float) p.y;
            bz[count] = (float) p.z;
            br[count] = (float) Mth.lerp(k, 2.1, 4.0);
            count++;
        }
        double phase = (seed & 1023) / 163.0;
        for (double s = 18.0; s < LENGTH - 2 && count < LENGTH; s += 2.0) {
            Vec3 p = at(s);
            Vec3 side = tangent((int) (s / STEP));
            // Yer yer dibe gömülür, yer yer çıkar: hiçbir yerden bütünü görünmez.
            double rise = Math.sin(s / 52.0 + phase) + 0.45 * Math.sin(s / 21.0 + phase * 2.0) + 0.15;
            double out = Mth.clamp(rise * 1.6 + 0.5, 0.0, 1.0);
            out = out * out * (3.0 - 2.0 * out);
            if (s < 40.0) out *= (s - 18.0) / 22.0;
            double lateral = 2.4 * Math.sin(s / 31.0 + phase * 3.0);
            float r = RADIUS * (float) Mth.clamp((LENGTH - s) / 60.0, 0.2, 1.0);
            bx[count] = (float) (p.x - side.z * lateral);
            bz[count] = (float) (p.z + side.x * lateral);
            by[count] = (float) (p.y + Mth.lerp(out, -r - 2.5, r * 0.45));
            br[count] = r;
            count++;
        }
        return new Body(java.util.Arrays.copyOf(bx, count), java.util.Arrays.copyOf(by, count), java.util.Arrays.copyOf(bz, count),
                java.util.Arrays.copyOf(br, count), home, yaw, root);
    }
}
