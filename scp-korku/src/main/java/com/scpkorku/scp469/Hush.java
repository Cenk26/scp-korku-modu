package com.scpkorku.scp469;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.SoundType;

/** Yankısız Panel'in kendi sesi: neredeyse hiç. */
public final class Hush {
    @SuppressWarnings("deprecation")
    public static final SoundType PANEL = new SoundType(0.18F, 0.7F, SoundEvents.WOOL_BREAK, SoundEvents.WOOL_STEP,
            SoundEvents.WOOL_PLACE, SoundEvents.WOOL_HIT, SoundEvents.WOOL_FALL);

    private Hush() {}
}
