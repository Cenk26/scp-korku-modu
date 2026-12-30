package com.scpkorku.scp990;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Rüyanın blokları: yalnızca SCP-990'ın tepesinde bulunur, kırılmaz, eşyası yoktur. Modelleri tools/scp990_assets.py üretir. */
public class DreamBlock extends Block {
    public DreamBlock(Properties properties) {
        super(properties);
    }

    /** Dolu küp (taş yol, cephe). */
    public static Properties solid() {
        return BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable().sound(SoundType.STONE);
    }

    /** Bank, lamba, korkuluk gibi ince şeyler: gölge düşürmez, çarpmaz (rüyada zaten yürünmez). */
    public static Properties prop() {
        return solid().noOcclusion().noCollission();
    }

    /** Üç parçalı eşya: bankın batı ucu, ortası, doğu ucu; lambanın ayağı, direği, başı. */
    public static class Part extends DreamBlock {
        public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);

        public Part(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(PART, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PART);
        }
    }

    /** Şehrin cephesi: 0 karanlık pencereler, 1-3 yananlar, 4 sağır duvar, 5 balkon. */
    public static class Facade extends DreamBlock {
        public static final IntegerProperty LOOK = IntegerProperty.create("look", 0, 5);

        public Facade() {
            super(solid());
            registerDefaultState(stateDefinition.any().setValue(LOOK, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LOOK);
        }
    }

    /** Kiremit çatı basamağı. */
    public static class Roof extends HorizontalDirectionalBlock {
        public Roof() {
            super(solid().noOcclusion());
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }
    }
}
