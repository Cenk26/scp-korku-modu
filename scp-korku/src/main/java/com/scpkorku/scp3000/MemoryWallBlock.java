package com.scpkorku.scp3000;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import java.util.Locale;

/** Anılardaki odaların duvar kâğıdı, fayansı, parkesi. Dokuları {@code tools/scp3000_props.py} çizer. */
public class MemoryWallBlock extends Block {
    public enum Kind implements StringRepresentable {
        BOOKCASE, WALLPAPER_GREEN, WALLPAPER_ROSE, WALLPAPER_BLUE, WALLPAPER_OCHRE, WAINSCOT, WAINSCOT_DARK, PLASTER,
        PLASTER_WHITE, SCHOOL_PAINT, CLINIC_TILE, CLINIC_FLOOR, CHECK_FLOOR, PARQUET, FLOOR_DARK, FLOOR_LIGHT,
        STAGE_FLOOR, STONE, TRAIN_PANEL, CEILING, BEAMS, SCHOOL_BASE, RED_CARPET, NIGHT, VELVET;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);

    public MemoryWallBlock() {
        super(BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable());
        registerDefaultState(stateDefinition.any().setValue(KIND, Kind.PLASTER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(KIND);
    }
}
