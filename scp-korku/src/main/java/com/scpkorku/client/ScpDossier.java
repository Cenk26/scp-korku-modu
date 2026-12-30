package com.scpkorku.client;

import com.scpkorku.DeathRecord;
import com.scpkorku.ScpKorku;
import com.scpkorku.casefile.CaseFiles;
import com.scpkorku.casefile.ScpCase;
import com.scpkorku.scp3000.Amnesia;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Ölüm ekranında masaya gelen SCP dosyası. Yeni SCP eklerken:
 * 1) {@link #ALL} listesine bir satır ekle,
 * 2) dil dosyalarına {@code dossier.scpkorku.<id>.*} metinlerini yaz,
 * 3) fotoğrafları {@code tools/prepare_photo.ps1} ile hazırla.
 *
 * <p>SCP dışındaki ölümlerde "Doğal nedenler" dosyası açılır ({@link #natural}); fotoğrafı ve metni ölüm türüne göre değişir.
 *
 * @param id       metin ve fotoğraf adı (ör. scp009)
 * @param number   dosyanın üstündeki numara (ör. SCP-009); doğal nedenlerde null
 * @param deathKey bu SCP'nin ölüm mesajlarının başı (ör. death.attack.scpkorku.red_ice)
 * @param photos   fotoğraf sayısı, 1-3 (photo_scp009.png, photo_scp009_2.png, photo_scp009_3.png)
 */
public record ScpDossier(String id, @Nullable String number, String deathKey, int photos) {
    private static final String ATTACK = "death.attack.";

    public static final List<ScpDossier> ALL = List.of(
            new ScpDossier("scp009", "SCP-009", "death.attack.scpkorku.red_ice", 3),
            new ScpDossier("scp575", "SCP-575", "death.attack.scpkorku.predatory_darkness", 1),
            new ScpDossier("scp1861", "SCP-1861", "death.attack.scpkorku.scp1861", 1),
            new ScpDossier("scp469", "SCP-469", "death.attack.scpkorku.scp469", 1),
            new ScpDossier("scp3000", "SCP-3000", "death.attack.scpkorku.scp3000", 1));

    /**
     * Masaya gelecek dosyalar; ilki açık olarak gelir. SCP öldürdüyse onun dosyası, yoksa "Doğal nedenler".
     * Ardından yalnızca oyuncuyu daha önce öldürmüş SCP'ler gelir.
     */
    public static List<ScpDossier> forDeath(@Nullable Component cause, DeathRecord.Message record) {
        // Ölüm mesajları kapalıysa ya da oyuna ölü girildiyse nedeni sunucunun kaydından al
        String key = cause != null && cause.getContents() instanceof TranslatableContents t ? t.getKey() : ATTACK + record.last();
        List<ScpDossier> files = new ArrayList<>();
        files.add(ALL.stream().filter(d -> d.matches(key)).findFirst().orElseGet(() -> natural(key)));
        for (ScpDossier d : ALL) {
            if (!files.contains(d) && record.scps().stream().anyMatch(id -> d.matches(ATTACK + id))) files.add(d);
        }
        return List.copyOf(files);
    }

    private static ScpDossier natural(String key) {
        return new ScpDossier("natural_" + naturalKind(key), null, key, 1);
    }

    /** Ölüm mesajının anahtarından ölüm türü (ör. death.attack.lava -> fire, death.fell.accident.ladder -> fall). */
    private static String naturalKind(String key) {
        if (key.startsWith("death.fell.")) return "fall";
        String type = key.startsWith(ATTACK) ? key.substring(ATTACK.length()) : "";
        int dot = type.indexOf('.');
        return switch (dot < 0 ? type : type.substring(0, dot)) {
            case "fall", "flyIntoWall", "stalagmite" -> "fall";
            case "inFire", "onFire", "lava", "hotFloor", "fireball" -> "fire";
            case "drown" -> "water";
            case "freeze" -> "cold";
            case "starve" -> "hunger";
            case "mob", "player", "arrow", "trident", "thrown", "sting", "thorns", "sonic_boom" -> "attack";
            case "explosion", "fireworks", "badRespawnPoint" -> "explosion";
            case "inWall", "cramming", "fallingBlock", "anvil", "fallingStalactite" -> "crush";
            case "magic", "indirectMagic", "wither", "witherSkull", "dragonBreath" -> "poison";
            case "lightningBolt" -> "lightning";
            default -> "other";
        };
    }

    public boolean isNatural() {
        return number == null;
    }

    /** Sayfanın başlığı: SCP numarası ya da "DOĞAL NEDENLER". */
    public Component title() {
        return isNatural() ? Component.translatable("dossier.scpkorku.natural.title") : Component.literal(number);
    }

    /** Sekmenin üstündeki kısa ad. */
    public Component tab() {
        return isNatural() ? Component.translatable("dossier.scpkorku.natural.tab") : Component.literal(number);
    }

    /** @param index 1 = üstteki büyük fotoğraf, 2 ve 3 = arkadakiler */
    public ResourceLocation photo(int index) {
        String suffix = index == 1 ? "" : "_" + index;
        return new ResourceLocation(ScpKorku.MODID, "textures/gui/dossier/photo_" + id + suffix + ".png");
    }

    /** Hafıza silici iksirle unutulan satırlar karalanmış görünür. */
    public Component text(String part) {
        Component text = Component.translatable("dossier.scpkorku." + id + "." + part);
        return Amnesia.Client.forgotNote(id, part) ? redacted(text.getString()) : text;
    }

    /** Kelimelerin çoğunun üstü kapatılır; hangileri olduğu metne göre sabittir. */
    private static Component redacted(String text) {
        StringBuilder out = new StringBuilder();
        for (String word : text.split(" ")) {
            if (out.length() > 0) out.append(' ');
            boolean keep = Math.floorMod(word.hashCode() * 31 + out.length(), 5) == 0;
            out.append(keep ? word : "\u2588".repeat(Math.max(1, word.length() * 3 / 4)));
        }
        return Component.literal(out.toString());
    }

    /** Bu bölümün kanıtı daha bulunmadı mı? Bulunmadıysa dosyada karalanmış görünür. */
    public boolean isHidden(String part) {
        ScpCase c = ScpCase.byId(id);
        return c != null && c.clues().stream().anyMatch(
                clue -> clue.reveals().equals(part) && !CaseFiles.known(id).clues().contains(clue.id()));
    }

    private boolean matches(String key) {
        return key.equals(deathKey) || key.startsWith(deathKey + ".");
    }
}