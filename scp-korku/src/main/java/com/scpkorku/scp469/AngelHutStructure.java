package com.scpkorku.scp469;

import com.mojang.serialization.Codec;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * SCP-469'un beklediği yer: uzun ağaçların altında, gündüz bile karanlık bir köşede tek göz bir kulübe. Kapısı yok,
 * sundurmasında bezlere sarılı bir çan. Yeri burada seçilir; blokları {@link AngelHutPiece} koyar.
 */
public class AngelHutStructure extends Structure {
    public static final ResourceKey<Structure> KEY =
            ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(ScpKorku.MODID, "fallen_angel"));
    public static final Codec<AngelHutStructure> CODEC = simpleCodec(AngelHutStructure::new);

    public AngelHutStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        RandomSource r = ctx.random();
        int side = r.nextInt(4);
        for (int i = 0; i < 10; i++) { // chunk'ın çevresinde düzce bir yer
            int x = ctx.chunkPos().getMiddleBlockX() + (i == 0 ? 0 : r.nextInt(33) - 16), z = ctx.chunkPos().getMiddleBlockZ() + (i == 0 ? 0 : r.nextInt(33) - 16);
            // Önce ucuz soru: biyom uygun mu? Yükseklik hesabı pahalıdır, /locate binlerce yere bakar.
            if (!ctx.validBiome().test(ctx.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(72), QuartPos.fromBlock(z), ctx.randomState().sampler()))) {
                if (i == 0) return Optional.empty();
                continue;
            }
            int y = floor(ctx, x, z);
            if (y == Integer.MIN_VALUE) continue;
            BlockPos center = new BlockPos(x, y, z);
            return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new AngelHutPiece(r.nextLong(), center, side))));
        }
        return Optional.empty();
    }

    /** Kulübenin döşemesinin yüksekliği; yer su altında ya da eğriyse {@link Integer#MIN_VALUE}. */
    private static int floor(GenerationContext ctx, int x, int z) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0;
        for (int i = 0; i < 9; i++) {
            int px = x + (i % 3 - 1) * 5, pz = z + (i / 3 - 1) * 5, h = height(ctx, px, pz);
            if (h < ctx.chunkGenerator().getSeaLevel() || water(ctx, px, pz)) return Integer.MIN_VALUE;
            low = Math.min(low, h);
            high = Math.max(high, h);
            sum += h;
        }
        return high - low > 4 ? Integer.MIN_VALUE : Math.round(sum / 9.0F);
    }

    private static boolean water(GenerationContext ctx, int x, int z) {
        return ctx.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState()) > height(ctx, x, z);
    }

    private static int height(GenerationContext ctx, int x, int z) {
        return ctx.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, ctx.heightAccessor(), ctx.randomState());
    }

    @Override
    public StructureType<?> type() {
        return ModRegistry.FALLEN_ANGEL.get();
    }
}
