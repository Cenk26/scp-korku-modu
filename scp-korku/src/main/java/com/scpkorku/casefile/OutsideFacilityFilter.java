package com.scpkorku.casefile;

import com.mojang.serialization.Codec;
import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Lav gölleri ve zindanlar tesisin içine oluşmasın. Komşu chunk'ın gölü bina yapıldıktan sonra da üretilebildiği için
 * yapının sırasıyla önlenemez; vanilla'nın {@code placed_feature} dosyalarına bu süzgeç eklenir
 * ({@code generate_assets.py}).
 */
public class OutsideFacilityFilter extends PlacementFilter {
    public static final OutsideFacilityFilter INSTANCE = new OutsideFacilityFilter();
    public static final Codec<OutsideFacilityFilter> CODEC = Codec.unit(() -> INSTANCE);
    /** Göl ve zindan, konumundan en çok bu kadar taşar. */
    private static final int REACH = 16;

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        if (!(context.getLevel() instanceof WorldGenRegion region)) return true;
        StructureManager structures = region.getLevel().structureManager().forWorldGenRegion(region);
        // Yalnızca üretilen chunk'a sorulur: komşusunun gösterdiği yapı bu bölgenin dışında başlıyor olabilir ve oyun çöker
        for (StructureStart start : structures.startsForStructure(region.getCenter(), s -> s instanceof FacilityStructure)) {
            BoundingBox box = start.getBoundingBox();
            if (box.intersects(pos.getX() - REACH, pos.getZ() - REACH, pos.getX() + REACH, pos.getZ() + REACH) && pos.getY() > box.minY() - REACH) return false;
        }
        return true;
    }

    @Override
    public PlacementModifierType<?> type() {
        return ModRegistry.OUTSIDE_FACILITY.get();
    }
}
