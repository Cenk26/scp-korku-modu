package com.scpkorku.scp990;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Rüya boyutunun üreticisi: her chunk'a {@link Overlook} manzarasının o parçasını yazar. */
public class DreamGenerator extends ChunkGenerator {
    public static final Codec<DreamGenerator> CODEC =
            BiomeSource.CODEC.fieldOf("biome_source").xmap(DreamGenerator::new, g -> g.biomeSource).codec();

    public DreamGenerator(BiomeSource biomes) {
        super(biomes);
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        int x0 = Overlook.local(chunk.getPos().getMinBlockX()), z0 = Overlook.local(chunk.getPos().getMinBlockZ());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Overlook.Canvas canvas = (x, y, z, state) -> {
            int cx = x - x0, cz = z - z0;
            if (cx < 0 || cx > 15 || cz < 0 || cz > 15) return;
            chunk.setBlockState(pos.set(chunk.getPos().getBlockX(cx), Overlook.GROUND + y, chunk.getPos().getBlockZ(cz)), state, false);
            floor.update(cx, Overlook.GROUND + y, cz, state);
            surface.update(cx, Overlook.GROUND + y, cz, state);
        };
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) Overlook.terrain(x0 + x, z0 + z, canvas);
        Overlook.objects(x0, z0, x0 + 15, z0 + 15, canvas);
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return Overlook.GROUND + Overlook.height(Overlook.local(x), Overlook.local(z));
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        return new NoiseColumn(level.getMinBuildHeight(), new BlockState[0]);
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {}

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {}

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {}

    @Override
    public int getGenDepth() {
        return 192;
    }

    @Override
    public int getSeaLevel() {
        return Overlook.GROUND + Overlook.VALLEY - 1;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {}
}
