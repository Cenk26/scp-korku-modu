package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Kararmış ışığın asıl bloğunu (asılı fener, likenin yüzleri dahil) saklar; istemciye de gönderir ki çizilebilsin. */
public class DarkenedLightBlockEntity extends BlockEntity {
    private BlockState original = Blocks.AIR.defaultBlockState();

    public DarkenedLightBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.DARKENED_LIGHT_ENTITY.get(), pos, state);
    }

    @Nullable
    public BlockState original() {
        return original.isAir() ? null : original;
    }

    public void setOriginal(BlockState state) {
        original = state;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    public ItemStack toItem() {
        return DarkenedLightItem.of(original.getBlock(), getBlockState().getValue(DarkenedLightBlock.GLOW));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Original", NbtUtils.writeBlockState(original));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        original = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("Original"));
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
