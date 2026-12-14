package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Üst dünyanın bir parçasını suya batırıp kopyalar: hava suya döner, ateş söner, çimenin yerini deniz otu alır.
 * Fenerler ve ışıyan taşlar yanmayı sürdürür. Sandıkların içi boş gelir: eşya çoğaltılmaz.
 */
final class Drowning {
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final Map<BlockState, BlockState> KNOWN = new IdentityHashMap<>();

    private Drowning() {}

    private static BlockState drown(BlockState s) {
        if (s.isAir()) return WATER;
        // Kırmızı buz su dünyasına geçmez: değdiği bütün suyu dondururdu.
        if (s.is(ModRegistry.RED_ICE.get())) return Blocks.PACKED_ICE.defaultBlockState();
        if (s.is(ModRegistry.RED_ICE_ICICLE.get())) return WATER;
        if (s.getBlock() instanceof LiquidBlock) return s.is(Blocks.LAVA) ? Blocks.BASALT.defaultBlockState() : WATER;
        if (s.is(Blocks.SPAWNER) || s.is(Blocks.MOVING_PISTON) || s.is(Blocks.END_PORTAL) || s.is(Blocks.END_GATEWAY) || s.is(Blocks.DRAGON_EGG)) return WATER;
        if (s.is(Blocks.SPONGE)) return Blocks.WET_SPONGE.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.LIT)
                && (s.getBlock() instanceof CampfireBlock || s.getBlock() instanceof AbstractFurnaceBlock || s.getBlock() instanceof AbstractCandleBlock)) {
            s = s.setValue(BlockStateProperties.LIT, false);
        }
        if (s.hasProperty(SculkShriekerBlock.CAN_SUMMON)) s = s.setValue(SculkShriekerBlock.CAN_SUMMON, false);
        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) return s.setValue(BlockStateProperties.WATERLOGGED, true);
        if (!s.getFluidState().isEmpty()) return s;
        if (s.getBlock() instanceof SnowyDirtBlock) return s.setValue(SnowyDirtBlock.SNOWY, false);
        if (s.getBlock() instanceof SnowLayerBlock) return WATER;
        if (s.is(Blocks.TALL_GRASS) || s.is(Blocks.LARGE_FERN)) {
            return Blocks.TALL_SEAGRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, s.getValue(DoublePlantBlock.HALF));
        }
        if (s.getBlock() instanceof TallGrassBlock) return Blocks.SEAGRASS.defaultBlockState();
        if (s.getBlock() instanceof DoublePlantBlock && s.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) return WATER;
        return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? WATER : s;
    }

    /** Rastgele tick almaz: suyun altındaki çimen toprağa dönmesin, hiçbir şey büyümesin. */
    private static final class StillSection extends LevelChunkSection {
        StillSection(PalettedContainer<BlockState> states, PalettedContainerRO<Holder<Biome>> biomes) {
            super(states, biomes);
        }

        @Override
        public boolean isRandomlyTicking() {
            return false;
        }
    }

    static void copy(ServerLevel level, LevelChunk from, LevelChunk to) {
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        // Önceki ziyaretten kalan ışıklar silinsin.
        List<BlockPos> lamps = new ArrayList<>();
        to.findBlockLightSources((pos, s) -> lamps.add(pos.immutable()));
        to.clearAllBlockEntities();

        List<BlockPos> holders = new ArrayList<>();
        LevelChunkSection[] sections = to.getSections();
        int x0 = to.getPos().getMinBlockX(), z0 = to.getPos().getMinBlockZ();
        for (int i = 0; i < sections.length; i++) {
            PalettedContainer<BlockState> states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, WATER, PalettedContainer.Strategy.SECTION_STATES);
            int y = to.getSectionYFromSectionIndex(i), source = from.getSectionIndexFromSectionY(y);
            if (source >= 0 && source < from.getSectionsCount() && !from.getSection(source).hasOnlyAir()) {
                LevelChunkSection original = from.getSection(source);
                for (int dy = 0; dy < 16; dy++) {
                    for (int dz = 0; dz < 16; dz++) {
                        for (int dx = 0; dx < 16; dx++) {
                            BlockState s = KNOWN.computeIfAbsent(original.getBlockState(dx, dy, dz), Drowning::drown);
                            if (s == WATER) continue;
                            states.set(dx, dy, dz, s);
                            if (s.hasBlockEntity()) holders.add(new BlockPos(x0 + dx, y * 16 + dy, z0 + dz));
                        }
                    }
                }
            }
            sections[i] = new StillSection(states, sections[i].getBiomes());
        }
        Heightmap.primeHeightmaps(to, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE));
        for (BlockPos pos : holders) {
            BlockState s = to.getBlockState(pos);
            BlockEntity be = s.getBlock() instanceof EntityBlock b ? b.newBlockEntity(pos, s) : null;
            if (be == null) continue;
            // Tabelalardaki yazılar ve kafalar olduğu gibi kalır.
            BlockEntity original = from.getBlockEntity(pos);
            if (original instanceof SignBlockEntity || original instanceof SkullBlockEntity) be.load(original.saveWithoutMetadata());
            to.addAndRegisterBlockEntity(be);
        }
        to.setUnsaved(true);

        for (BlockPos pos : lamps) light.checkBlock(pos);
        light.initializeLight(to, false);
        light.lightChunk(to, false).thenRunAsync(() -> {
            for (ServerPlayer p : level.getChunkSource().chunkMap.getPlayers(to.getPos(), false)) {
                p.connection.send(new ClientboundLevelChunkWithLightPacket(to, light, null, null));
            }
        }, level.getServer());
    }
}
