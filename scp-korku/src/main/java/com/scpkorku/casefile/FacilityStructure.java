package com.scpkorku.casefile;

import com.mojang.serialization.Codec;
import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import com.scpkorku.ScpKorku;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.Arrays;
import java.util.Optional;

/**
 * Terk edilmiş Vakıf tesisi: yerin altında, bölgelere ayrılmış koca bir tesis (kullanıcının kararı: gizli, keşfedilmesi
 * gereken bir yer; SCP: Containment Breach gibi). Yüzeyde yalnızca küçük bir "pompa istasyonu" ve iki havalandırma bacası
 * görünür. Vaka panosu giriş bölgesindeki vaka odasındadır. Aynı zamanda bir SCP-575 yuvasıdır.
 *
 * <p>2026-12-21'den beri tesis kullanıcının Tesis Atölyesi'nde yaptığı iki şablondan kurulur ({@link TesisPiece}:
 * {@code structures/tesis/muhafaza.nbt} ve {@code yuzey.nbt}); ilk taslağı {@link TesisTaslak} üretti. Eski dev tesisin
 * kodu ({@link FacilityMainPiece}, {@link FacilitySurfacePiece}, {@link FacilityPlan}) eski dünyalardaki tesisler
 * yüklenebilsin diye duruyor. Sıklığı {@code worldgen/structure_set/facilities.json}. Denemek için:
 * {@code /locate structure scpkorku:facility} (istasyona götürür).</p>
 */
public class FacilityStructure extends Structure {
    public static final Codec<FacilityStructure> CODEC = simpleCodec(FacilityStructure::new);

    private static final int STEP = 20;

    public FacilityStructure(StructureSettings settings) {
        super(settings);
    }

    /** Kullanıcının şablonları: muhafaza yerin {@link #DEPTH} blok altında, yüzey onun üstünde. */
    static final ResourceLocation MUHAFAZA = new ResourceLocation(ScpKorku.MODID, "tesis/muhafaza"),
            YUZEY = new ResourceLocation(ScpKorku.MODID, "tesis/yuzey");
    /**
     * Muhafaza şablonunun köşesine göre: yüzey şablonunun köşesi ve merdivenin ortası (Tesis Atölyesi'ndeki structure
     * block'ların yerinden; kullanıcı onları taşırsa bunlar da değişir).
     */
    private static final BlockPos YUZEY_AT = new BlockPos(-2, 24, 28), SHAFT = new BlockPos(17, 0, 41);
    /** Muhafazanın tabanından yüzeye; şablonlar bu derinliğe göre yapıldı. */
    private static final int DEPTH = 32;
    /** Muhafazanın tavanı (en yüksek oda) tabandan bu kadar yukarıda; üstünde en az {@link #COVER_MIN} blok toprak kalsın. */
    private static final int CEILING = 8, COVER_MIN = 5;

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
        // Merdivenin ortası bu chunk'ın ortasına gelsin
        Rotation rotation = Rotation.getRandom(ctx.random());
        BlockPos shaft = SHAFT.rotate(rotation);
        BlockPos at = new BlockPos(cx + 8 - shaft.getX(), ground - DEPTH, cz + 8 - shaft.getZ());
        if (at.getY() < ctx.heightAccessor().getMinBuildHeight() + 10) return Optional.empty();
        StructureTemplateManager templates = ctx.structureTemplateManager();
        BoundingBox below = templates.getOrCreate(MUHAFAZA).getBoundingBox(new StructurePlaceSettings().setRotation(rotation), at);
        if (lowest(ctx, below.minX(), below.minZ(), below.getXSpan(), below.getZSpan()) < at.getY() + CEILING + COVER_MIN) return Optional.empty();
        BlockPos top = at.offset(YUZEY_AT.rotate(rotation));
        return Optional.of(new GenerationStub(new BlockPos(cx + 8, ground, cz + 8), builder -> {
            builder.addPiece(new TesisPiece(templates, MUHAFAZA, at, rotation, false));
            builder.addPiece(new TesisPiece(templates, YUZEY, top, rotation, true));
        }));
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
