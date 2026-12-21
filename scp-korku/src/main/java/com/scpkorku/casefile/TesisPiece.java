package com.scpkorku.casefile;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraftforge.common.world.PieceBeardifierModifier;

/**
 * Tesisin bir şablonu (kullanıcının Tesis Atölyesi'nde yaptığı, {@code structures/tesis/*.nbt}). Şablonda olmayan blok
 * (dış hava ayıklanmıştır) araziyi olduğu gibi bırakır. Yüzey şablonu bahçeyi düzler; muhafaza araziye dokunmaz.
 */
public class TesisPiece extends TemplateStructurePiece implements PieceBeardifierModifier {
    /** Yüzey şablonunda zeminin (bahçenin) tabandan yüksekliği. */
    static final int GROUND = 8;
    private final boolean surface;

    public TesisPiece(StructureTemplateManager templates, ResourceLocation id, BlockPos pos, Rotation rotation, boolean surface) {
        super(ModRegistry.TESIS.get(), 0, templates, id, id.toString(), settings(rotation), pos);
        this.surface = surface;
    }

    public TesisPiece(StructureTemplateManager templates, CompoundTag tag) {
        super(ModRegistry.TESIS.get(), tag, templates, id -> settings(Rotation.valueOf(tag.getString("Rot"))));
        this.surface = tag.getBoolean("Surface");
    }

    private static StructurePlaceSettings settings(Rotation rotation) {
        return new StructurePlaceSettings().setRotation(rotation).setMirror(Mirror.NONE).addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super.addAdditionalSaveData(ctx, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putBoolean("Surface", surface);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }

    @Override
    public BoundingBox getBeardifierBox() {
        BoundingBox b = getBoundingBox();
        return surface ? new BoundingBox(b.minX(), b.minY() + GROUND, b.minZ(), b.maxX(), b.minY() + GROUND + 8, b.maxZ()) : b;
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return surface ? TerrainAdjustment.BEARD_THIN : TerrainAdjustment.NONE;
    }

    @Override
    public int getGroundLevelDelta() {
        return 0;
    }
}
