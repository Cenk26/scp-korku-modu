package com.scpkorku.casefile;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Belgenin hangi SCP'nin hangi kanıtı olduğu. Yapı üretilirken {@link #set} ile yazılır. */
public class EvidenceBlockEntity extends BlockEntity {
    @Nullable
    private String scp, clue;

    public EvidenceBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.EVIDENCE_ENTITY.get(), pos, state);
    }

    public void set(String scp, String clue) {
        this.scp = scp;
        this.clue = clue;
        setChanged();
    }

    @Nullable
    public String scp() {
        return scp;
    }

    @Nullable
    public String clue() {
        return clue;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        scp = tag.contains("Scp") ? tag.getString("Scp") : null;
        clue = tag.contains("Clue") ? tag.getString("Clue") : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (scp != null) tag.putString("Scp", scp);
        if (clue != null) tag.putString("Clue", clue);
    }
}
