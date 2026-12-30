package com.scpkorku.casefile;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Vaka panosundaki bir dal: bir SCP'nin bulunabilecek kanıtları. Metinleri dil dosyalarında
 * {@code case.scpkorku.<id>.*}; fotoğrafı ve tanıtımı ölüm ekranındaki dosyayla ortaktır (client.ScpDossier).
 *
 * <p>Yeni dal eklerken: {@link #ALL} listesine kanıtları yaz, bulundukları yerde {@link CaseFiles#clue} çağır,
 * muhafaza edilince {@link CaseFiles#contain}, kaçınca {@link CaseFiles#breach}.</p>
 *
 * @param id      dosya adı (ör. scp575), ScpDossier'deki ile aynı
 * @param deathId bu SCP'nin hasar adının başı; ondan ölmek dosyayı açar
 * @param clues   kanıtlar (en çok üç); boşsa dalın araştırması henüz yapılmamıştır ve dosyası karartılmaz
 */
public record ScpCase(String id, String deathId, List<Clue> clues) {
    /**
     * @param id      kanıtın adı (ör. bones)
     * @param reveals bulununca ölüm ekranındaki dosyada açılan bölüm (description, containment, effect)
     */
    public record Clue(String id, String reveals) {}

    public static final List<ScpCase> ALL = List.of(
            new ScpCase("scp575", "scpkorku.predatory_darkness", List.of(
                    new Clue("bones", "effect"), new Clue("light", "description"), new Clue("calcium", "containment"))),
            new ScpCase("scp469", "scpkorku.scp469", List.of(
                    new Clue("feather", "effect"), new Clue("bell", "description"), new Clue("room", "containment"))),
            new ScpCase("scp009", "scpkorku.red_ice", List.of()),
            new ScpCase("scp1861", "scpkorku.scp1861", List.of()));

    @Nullable
    public static ScpCase byId(String id) {
        for (ScpCase c : ALL) if (c.id.equals(id)) return c;
        return null;
    }

    @Nullable
    public static ScpCase byDeath(String deathId) {
        for (ScpCase c : ALL) if (deathId.equals(c.deathId) || deathId.startsWith(c.deathId + ".")) return c;
        return null;
    }

    /** Görünen numara (ör. SCP-575). */
    public String number() {
        return "SCP-" + id.substring(3);
    }
}
