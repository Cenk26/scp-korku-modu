package com.scpkorku.client;

import com.scpkorku.ScpKorku;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Ölüm ekranında masaya gelen SCP dosyası. Yeni SCP eklerken:
 * 1) {@link #ALL} listesine bir satır ekle,
 * 2) dil dosyalarına {@code dossier.scpkorku.<id>.*} metinlerini yaz,
 * 3) fotoğrafı {@code tools/prepare_photo.ps1} ile hazırla.
 *
 * @param id       metin ve fotoğraf adı (ör. scp009)
 * @param number   dosyanın üstündeki numara (ör. SCP-009)
 * @param deathKey bu SCP'nin ölüm mesajlarının başı (ör. death.attack.scpkorku.red_ice)
 */
public record ScpDossier(String id, String number, String deathKey) {
    public static final List<ScpDossier> ALL = List.of(
            new ScpDossier("scp009", "SCP-009", "death.attack.scpkorku.red_ice"));

    public ResourceLocation photo() {
        return new ResourceLocation(ScpKorku.MODID, "textures/gui/dossier/photo_" + id + ".png");
    }

    public Component text(String part) {
        return Component.translatable("dossier.scpkorku." + id + "." + part);
    }

    public boolean killed(@Nullable Component causeOfDeath) {
        if (causeOfDeath == null || !(causeOfDeath.getContents() instanceof TranslatableContents t)) return false;
        return t.getKey().equals(deathKey) || t.getKey().startsWith(deathKey + ".");
    }
}
