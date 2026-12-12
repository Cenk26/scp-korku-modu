package com.scpkorku.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Ölüm ekranı boyunca dönen ses (ışığın uğultusu ve müzik). Sessiz başlar, gücünü ekran ayarlar. */
class DossierLoop extends AbstractTickableSoundInstance {
    DossierLoop(SoundEvent sound, SoundSource source) {
        super(sound, source, RandomSource.create());
        looping = true;
        delay = 0;
        volume = 0.0F;
        relative = true;
        attenuation = SoundInstance.Attenuation.NONE;
    }

    void set(float volume, float pitch) {
        this.volume = volume;
        this.pitch = pitch;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
    }
}