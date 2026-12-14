package com.scpkorku.scp009;

import com.mojang.serialization.Codec;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Kırmızı buz mağarası: SCP-009'un doğal olarak bulunduğu tek yer. Karlı biyomların altında, altı odadan oluşan
 * kocaman bir boşluk; bir tünelle yüzeye açılır. Nerede ve ne şekilde olacağını burası, bloklarını
 * {@link RedIceCavePiece} belirler. Sıklığı {@code worldgen/structure_set/red_ice_caves.json} içinde.
 */
public class RedIceCaveStructure extends Structure {
    public static final ResourceKey<Structure> KEY =
            ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(ScpKorku.MODID, "red_ice_cave"));
    public static final Codec<RedIceCaveStructure> CODEC = simpleCodec(RedIceCaveStructure::new);

    /** Tavanın üstünde en az bu kadar toprak kalır. */
    private static final int ROOF = 8;
    private static final int HALL_HEIGHT = 10;
    /** Yol, salonun ortasından bu kadar uzaklaşana dek düz gider, sonra yükselir. */
    private static final int FLAT = 20;

    public RedIceCaveStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        int cx = ctx.chunkPos().getMiddleBlockX(), cz = ctx.chunkPos().getMiddleBlockZ();
        int surface = height(ctx, cx, cz), lowest = surface;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            lowest = Math.min(lowest, height(ctx, cx + (int) (Math.cos(a) * 24), cz + (int) (Math.sin(a) * 24)));
        }
        int cy = lowest - ROOF - HALL_HEIGHT - ctx.random().nextInt(8);
        if (cy - 16 < ctx.heightAccessor().getMinBuildHeight()) return Optional.empty();
        // Biyom yüzeyde denetlenir: karlı bir yerin altındaki damlataş mağarası da sayılsın.
        return Optional.of(new GenerationStub(new BlockPos(cx, surface, cz),
                builder -> builder.addPiece(design(ctx, new BlockPos(cx, cy, cz)))));
    }

    /** Burası su mu (nehir, göl, deniz)? */
    private static boolean isWater(GenerationContext ctx, int x, int z) {
        return ctx.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState()) > height(ctx, x, z);
    }

    private static int height(GenerationContext ctx, int x, int z) {
        return ctx.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, ctx.heightAccessor(), ctx.randomState());
    }

    private static RedIceCavePiece design(GenerationContext ctx, BlockPos center) {
        RandomSource random = ctx.random();
        List<RedIceCavePiece.Room> rooms = new ArrayList<>();
        double turn = random.nextDouble() * Math.PI * 2.0;
        // Üst üste binen üç boşluk büyük salonu, dışarı taşan üçü yan odaları oluşturur.
        for (int i = 0; i < 6; i++) {
            boolean hall = i < 3;
            double a = turn + i * Math.PI * 2.0 / 3.0 + (hall ? 0.0 : Math.PI / 3.0) + (random.nextDouble() - 0.5) * 0.5;
            double far = hall ? 7.0 + random.nextInt(3) : 19.0 + random.nextInt(4);
            int r = hall ? 12 + random.nextInt(3) : 8 + random.nextInt(3);
            int h = hall ? 8 + random.nextInt(HALL_HEIGHT - 7) : 6 + random.nextInt(2);
            rooms.add(new RedIceCavePiece.Room(center.getX() + (int) (Math.cos(a) * far), center.getY() - (hall ? 0 : 1),
                    center.getZ() + (int) (Math.sin(a) * far), r, h));
        }
        return new RedIceCavePiece(random.nextLong(), center, rooms, tunnel(ctx, center, turn));
    }

    /** Salondan yüzeye çıkan yol: suya çıkmayan en alçak yamacı seçer, hafifçe kıvrılır. Noktaların y'si ayak basılan boşluktur. */
    private static List<BlockPos> tunnel(GenerationContext ctx, BlockPos center, double turn) {
        int floor = center.getY() - RedIceCavePiece.FLOOR_DEPTH;
        double angle = turn;
        int reach = 48, best = Integer.MAX_VALUE;
        for (int i = 0; i < 12; i++) {
            double a = turn + i * Math.PI / 6.0;
            for (int far = 48; far <= 84; far += 12) {
                int x = center.getX() + (int) (Math.cos(a) * far), z = center.getZ() + (int) (Math.sin(a) * far);
                int rise = height(ctx, x, z) - floor;
                int cost = rise + Math.max(0, rise - (int) ((far - FLAT) * 0.8)) * 10 + (far - 48) / 4;
                for (int near = 0; near <= 12; near += 6) {
                    if (isWater(ctx, x - (int) (Math.cos(a) * near), z - (int) (Math.sin(a) * near))) cost += 1000;
                }
                if (cost < best) {
                    best = cost;
                    angle = a;
                    reach = far;
                }
            }
        }
        int top = height(ctx, center.getX() + (int) (Math.cos(angle) * reach), center.getZ() + (int) (Math.sin(angle) * reach));
        double slope = Mth.clamp((top + 1 - floor) / (double) (reach - FLAT), 0.25, 1.0);
        double wave = ctx.random().nextDouble() * Math.PI * 2.0;
        List<BlockPos> path = new ArrayList<>();
        for (int d = 10; d < 100; d++) {
            double bend = Math.sin(wave + d * 0.16) * 2.5 * Math.min(1.0, (d - 10) / 12.0);
            int x = center.getX() + (int) Math.round(Math.cos(angle) * d - Math.sin(angle) * bend);
            int z = center.getZ() + (int) Math.round(Math.sin(angle) * d + Math.cos(angle) * bend);
            int y = floor + (int) Math.floor(Math.max(0, d - FLAT) * slope);
            path.add(new BlockPos(x, y, z));
            if (d > 30 && d % 2 == 0 && y >= height(ctx, x, z) && !isWater(ctx, x, z)) break;
        }
        return path;
    }

    @Override
    public StructureType<?> type() {
        return ModRegistry.RED_ICE_CAVE.get();
    }
}
