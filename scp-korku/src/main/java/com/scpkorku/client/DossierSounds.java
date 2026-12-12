package com.scpkorku.client;

import com.scpkorku.ScpKorku;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/**
 * Ölüm ekranının sesleri. Yalnızca istemcide çalındıkları için kayıt gerekmez, sounds.json yeterli.
 * Ses dosyalarını {@code tools/GenerateSounds.java} üretir.
 */
final class DossierSounds {
    static final SoundEvent MUSIC = sound("music");
    static final SoundEvent LIGHT_HUM = sound("light_hum");
    static final SoundEvent LIGHT_ON = sound("light_on");
    static final SoundEvent LIGHT_OFF = sound("light_off");
    static final SoundEvent FLICKER = sound("light_flicker");
    static final SoundEvent THROW = sound("folder_throw");
    static final SoundEvent LAND = sound("folder_land");
    static final SoundEvent COVER = sound("folder_cover");
    static final SoundEvent PAGE = sound("page_turn");
    static final SoundEvent STAMP = sound("stamp");
    static final SoundEvent KEY = sound("typewriter_key");

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(ScpKorku.MODID, "dossier." + name));
    }

    private DossierSounds() {
    }
}
