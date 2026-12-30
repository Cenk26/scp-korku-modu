package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * Hendeği ve yuvayı oyar, gövdenin sudaki kısmına görünmez çarpışma bloğu koyar. Bütün üst dünya biyomlarına
 * eklenir (bkz. {@code forge/biome_modifier/scp3000_trench.json}); hendeğe uzak chunk'larda hemen çıkar.
 * Her çağrı yalnızca kendi chunk'ının sütunlarına dokunur, şekil yalnızca {@link Trench}'ten gelir.
 */
public class TrenchFeature extends Feature<NoneFeatureConfiguration> {
    public TrenchFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        Optional<Trench> plan = Trench.of(level.getLevel());
        if (plan.isEmpty()) return false;
        Trench trench = plan.get();
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        if (!trench.near(x0 + 8, z0 + 8, 16)) return false;

        int sea = ctx.chunkGenerator().getSeaLevel();
        Body body = trench.body;
        int[] nodes = bodyNodesNear(body, x0, z0);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                any |= column(level, trench, nodes, p, x, z, sea);
            }
        }
        return any;
    }

    /** Bu chunk'a yakın gövde düğümlerinin aralığı [ilk, son]; yoksa boş dizi. */
    private static int[] bodyNodesNear(Body body, int x0, int z0) {
        int first = -1, last = -1;
        for (int i = 0; i < body.size(); i++) {
            float m = body.r()[i] + 3.0F;
            if (body.x()[i] > x0 - m && body.x()[i] < x0 + 16 + m && body.z()[i] > z0 - m && body.z()[i] < z0 + 16 + m) {
                if (first < 0) first = i;
                last = i;
            }
        }
        return first < 0 ? new int[0] : new int[]{Math.max(0, first - 1), Math.min(body.size() - 1, last + 1)};
    }

    private static boolean column(WorldGenLevel level, Trench t, int[] nodes, BlockPos.MutableBlockPos p, int x, int z, int sea) {
        // Yola yatay uzaklık ve o noktadaki dip.
        double best = Double.MAX_VALUE, bottom = t.bottom[0];
        for (int i = 0; i < t.nodes() - 1; i++) {
            double ax = t.px[i], az = t.pz[i], bx = t.px[i + 1] - ax, bz = t.pz[i + 1] - az;
            double raw = ((x + 0.5 - ax) * bx + (z + 0.5 - az) * bz) / (bx * bx + bz * bz);
            // Baş tarafta hendek dik bir duvarla biter; yuva o duvarın içine oyulur (tavanı kalsın).
            if (i == 0 && raw < -0.1) continue;
            double k = Mth.clamp(raw, 0.0, 1.0);
            double dx = x + 0.5 - ax - bx * k, dz = z + 0.5 - az - bz * k, d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                bottom = Mth.lerp(k, t.bottom[i], t.bottom[i + 1]);
            }
        }
        double dist = Math.sqrt(best);
        Vec3 den = t.den;
        double denFlat = Math.sqrt((x + 0.5 - den.x) * (x + 0.5 - den.x) + (z + 0.5 - den.z) * (z + 0.5 - den.z));
        boolean inDen = denFlat < Trench.DEN_RADIUS + 4;
        if (dist > 32 && !inDen) return false;

        int yb = (int) Math.floor(bottom);
        int denFloor = (int) Math.floor(den.y - Trench.DEN_HEIGHT + 0.5);
        int y0 = Math.min(inDen ? denFloor : yb, yb) - 1;
        boolean changed = false, below = false;
        for (int y = y0; y < sea; y++) {
            BlockState old = level.getBlockState(p.set(x, y, z));
            if (old.is(Blocks.BEDROCK)) {
                below = false;
                continue;
            }
            boolean trench = y >= yb && dist < halfWidth(t, x, y, z, y - bottom);
            boolean cave = inDen && y >= denFloor && denReach(t, x, y, z) < 1.0;
            boolean open = trench || cave;
            boolean wet = !old.getFluidState().isEmpty() && old.getFluidState().is(FluidTags.WATER);

            if (open && !wet) {
                level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
                changed = true;
            } else if (!open && (y == yb - 1 && dist < halfWidth(t, x, y, z, 0) || cave(t, x, y + 1, z, denFloor, inDen))
                    && isGround(old)) {
                // Dipte çakıl ve kil: kum gibi akıp gitmez.
                level.setBlock(p, ((x * 31 + z * 17) & 7) == 0 ? Blocks.CLAY.defaultBlockState() : Blocks.GRAVEL.defaultBlockState(), 2);
            } else if (below && isLoosePlant(old)) {
                // Altı oyulan yosun ve deniz otu suda asılı kalmasın.
                level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
                changed = true;
            }
            BlockState now = level.getBlockState(p);
            below = now.is(Blocks.WATER) && now.getFluidState().isSource();

            if ((open || wet) && nodes.length > 0 && insideBody(t.body, nodes, x + 0.5, y + 0.5, z + 0.5)) {
                level.setBlock(p, ModRegistry.SCP3000_FLESH.get().defaultBlockState(), 2);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean cave(Trench t, int x, int y, int z, int denFloor, boolean inDen) {
        return inDen && y == denFloor && denReach(t, x, y, z) < 1.0;
    }

    /** Hendeğin o yükseklikteki yarı genişliği: dipte dar, yukarı açılır, duvarlar girintili. */
    private static double halfWidth(Trench t, int x, int y, int z, double above) {
        return Trench.BOTTOM_HALF + Math.max(0.0, above) * Trench.FLARE
                + t.noise.getValue(x * 0.07, y * 0.09, z * 0.07) * 2.2 + t.noise.getValue(x * 0.2, y * 0.2, z * 0.2) * 0.7;
    }

    /** Yuvanın basık küresi; 1'in altı içerisi. */
    private static double denReach(Trench t, int x, int y, int z) {
        double dx = (x + 0.5 - t.den.x) / Trench.DEN_RADIUS, dy = (y + 0.5 - t.den.y) / Trench.DEN_HEIGHT, dz = (z + 0.5 - t.den.z) / Trench.DEN_RADIUS;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) + t.noise.getValue(x * 0.11 + 50, y * 0.11, z * 0.11) * 0.12;
    }

    /** Gövdenin içinde mi (kenarından yarım blok içeride)? */
    private static boolean insideBody(Body b, int[] range, double x, double y, double z) {
        for (int i = range[0]; i < range[1]; i++) {
            double ax = b.x()[i], ay = b.y()[i], az = b.z()[i];
            double dx = b.x()[i + 1] - ax, dy = b.y()[i + 1] - ay, dz = b.z()[i + 1] - az;
            double k = Mth.clamp(((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / (dx * dx + dy * dy + dz * dz), 0.0, 1.0);
            double ex = x - ax - dx * k, ey = y - ay - dy * k, ez = z - az - dz * k;
            double r = Mth.lerp(k, b.r()[i], b.r()[i + 1]) - 0.5;
            if (ex * ex + ey * ey + ez * ez < r * r) return true;
        }
        return false;
    }

    private static boolean isGround(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL)
                || s.is(Blocks.CLAY);
    }

    private static boolean isLoosePlant(BlockState s) {
        return s.is(Blocks.KELP) || s.is(Blocks.KELP_PLANT) || s.is(Blocks.SEAGRASS) || s.is(Blocks.TALL_SEAGRASS)
                || s.is(Blocks.SEA_PICKLE) || s.is(BlockTags.CORALS);
    }
}
