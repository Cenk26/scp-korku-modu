package com.scpkorku.casefile;

import com.mojang.serialization.Codec;
import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Arrays;
import java.util.Optional;

/**
 * Terk edilmiş Vakıf tesisi: yerin altında, bölgelere ayrılmış koca bir tesis (kullanıcının kararı: gizli, keşfedilmesi
 * gereken bir yer; SCP: Containment Breach gibi). Yüzeyde yalnızca küçük bir "pompa istasyonu" ve iki havalandırma bacası
 * görünür. Vaka panosu giriş bölgesindeki vaka odasındadır. Aynı zamanda bir SCP-575 yuvasıdır.
 *
 * <p>Blokları {@link FacilityMainPiece} (yer altı) ve {@link FacilitySurfacePiece} (istasyon, merdiven, bacalar);
 * planı {@link FacilityPlan}; sıklığı {@code worldgen/structure_set/facilities.json}. Denemek için:
 * {@code /locate structure scpkorku:facility} (istasyona götürür).</p>
 */
public class FacilityStructure extends Structure {
    public static final Codec<FacilityStructure> CODEC = simpleCodec(FacilityStructure::new);

    /** Yapının başladığı chunk'ın yerleşkedeki yeri: merdiven. Yapı bu chunk'tan en çok 8 chunk uzağa gidebilir. */
    private static final int AT_X = FacilityPlan.SHAFT_X + 5, AT_Z = FacilityBuilder.FRONT + FacilityPlan.SHAFT_Z + 5;
    /** Tesisin tavanıyla en alçak yüzey arasında en az bu kadar toprak kalsın (en yüksek oda 12 blok). */
    private static final int COVER = 22;
    private static final int STEP = 20;

    public FacilityStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        int cx = ctx.chunkPos().getMinBlockX(), cz = ctx.chunkPos().getMinBlockZ();
        int sea = ctx.chunkGenerator().getSeaLevel();
        // İstasyon kuru ve düzce bir yerde olsun: /locate okyanusta takılmasın diye önce bu
        int[] around = new int[5];
        for (int i = 0; i < 5; i++) {
            around[i] = height(ctx, cx + 8 + (i == 1 ? 12 : i == 2 ? -12 : 0), cz + 8 + (i == 3 ? 12 : i == 4 ? -12 : 0), Heightmap.Types.WORLD_SURFACE_WG) - 1;
            if (around[i] <= sea) return Optional.empty();
        }
        int[] sorted = around.clone();
        Arrays.sort(sorted);
        if (sorted[4] - sorted[0] > 8) return Optional.empty();
        int ground = sorted[2];
        for (Direction facing : Direction.Plane.HORIZONTAL.shuffledCopy(ctx.random())) {
            // Yerel (AT_X, AT_Z) bu chunk'a gelsin; "içeri" facing yönüdür
            int w = FacilityBuilder.W, d = FacilityBuilder.D;
            int along = facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? -AT_Z : AT_Z - (d - 1);
            boolean alongX = facing.getAxis() == Direction.Axis.X;
            int x = cx + (alongX ? along : -AT_X), z = cz + (alongX ? -AT_X : along);
            int low = lowest(ctx, x, z, alongX ? d : w, alongX ? w : d);
            int turns = Math.max(2, Mth.ceil((ground - (low - COVER)) / (float) FacilityBuilder.TURN));
            int depth = turns * FacilityBuilder.TURN, floor = ground - depth;
            if (turns > 7 || floor < ctx.heightAccessor().getMinBuildHeight() + 10) continue;
            long seed = ctx.random().nextLong();
            return Optional.of(new GenerationStub(new BlockPos(cx, ground, cz), builder -> {
                builder.addPiece(new FacilityMainPiece(seed, x, floor, z, facing, depth));
                builder.addPiece(new FacilitySurfacePiece(seed, x, floor, z, facing, depth));
            }));
        }
        return Optional.empty();
    }

    /** Tesisin üstündeki en alçak yer (göl ve denizin dibi dahil). */
    private static int lowest(GenerationContext ctx, int x, int z, int sizeX, int sizeZ) {
        int low = Integer.MAX_VALUE;
        for (int px = x; px < x + sizeX + STEP; px += STEP) {
            for (int pz = z; pz < z + sizeZ + STEP; pz += STEP) {
                low = Math.min(low, height(ctx, Math.min(px, x + sizeX - 1), Math.min(pz, z + sizeZ - 1), Heightmap.Types.OCEAN_FLOOR_WG) - 1);
            }
        }
        return low;
    }

    private static int height(GenerationContext ctx, int x, int z, Heightmap.Types type) {
        return ctx.chunkGenerator().getFirstFreeHeight(x, z, type, ctx.heightAccessor(), ctx.randomState());
    }

    @Override
    public StructureType<?> type() {
        return ModRegistry.FACILITY.get();
    }
}
