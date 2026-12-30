package com.scpkorku.scp3000;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;

/**
 * Anılardaki eşyalar ({@link MemoryScenes}): tek blok, türü {@link Kind}. Modelleri {@code tools/scp3000_props.py}
 * üretir; çoğu bir bloktan taşar. Eşyası yok, yalnız anılarda durur; çarpışması ve seçim kutusu da yok.
 */
public class MemoryPropBlock extends HorizontalDirectionalBlock {
    /** Adlar scp3000_props.py ile aynı; parantezdeki sayı ışığı. */
    public enum Kind implements StringRepresentable {
        DESK, BENCH, TEACHER_DESK, GLOBE, BOARD, MAP, CLOCK, PORTRAIT, RADIATOR, WINDOW_DAY, WINDOW_NIGHT, WINDOW_LIT(6), CURTAIN,
        CURTAIN_ROSE, CURTAIN_STAGE, CURTAIN_CLINIC, VALANCE, CRIB_SIDE, CRIB_CORNER, MATTRESS, QUILT, MOBILE,
        ROCKING_HORSE, TEDDY, DRESSER(9), COFFIN, COFFIN_LID, WREATH, CANDELABRA(12), BOUQUET, PEW, PEW_END, CHAIR,
        TABLE_SET, TABLE_ROAST(9), TABLE_END, PENDANT(14), CABINET, UMBRELLA, TOWEL, BASKET, BOAT, SANDCASTLE,
        HOSPITAL_BED, IV_STAND, MONITOR(5), SURGICAL_LAMP(15), TRAY, TRAIN_SEAT, LUGGAGE_RACK, TRAIN_WINDOW,
        TRAIN_WINDOW_TOP, TRAIN_WINDOW_TOP_R, TRAIN_TABLE(10), TRAIN_DOOR, THEATRE_SEAT, FOOTLIGHT(10), MICROPHONE, CHANDELIER(14),
        STOVE(10), STOVE_PIPE, DIVAN, RADIO(4), TAPESTRY, SHELF_LAMP(12), ARCH, STRING_LIGHTS(12), CAKE, GRAMOPHONE,
        PARTY_TABLE, RUG_RED, RUG_BLUE;

        final int light;

        Kind() {
            this(0);
        }

        Kind(int light) {
            this.light = light;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);

    public MemoryPropBlock() {
        super(BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noCollission().noOcclusion().noLootTable()
                .lightLevel(s -> s.getValue(KIND).light).isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, Kind.DESK));
    }

    BlockState of(Kind kind, Direction front) {
        return defaultBlockState().setValue(KIND, kind).setValue(FACING, front);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, KIND);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
