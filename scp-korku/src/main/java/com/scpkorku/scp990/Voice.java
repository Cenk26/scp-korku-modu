package com.scpkorku.scp990;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * SCP-990'ın kayıtlı sözleri: hangi bölümde kaç satır var, her satır kaç tick sürüyor, ağzı ne zaman açılıyor.
 * Dosyayı tools/make_scp990_voice.py yazar. Satırın adı {@code <bölüm>.<sıra>}, metni {@code dream.scpkorku.<bölüm>.<sıra>}.
 */
public final class Voice {
    private static final JsonObject TIMING = read();

    private Voice() {}

    private static JsonObject read() {
        try (InputStream in = Voice.class.getResourceAsStream("/scp990_timing.json")) {
            if (in == null) throw new IOException("scp990_timing.json yok");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Bu bölümdeki satır sayısı (yoksa 0). */
    public static int lines(String segment) {
        int n = 0;
        while (TIMING.has(segment + "." + (n + 1))) n++;
        return n;
    }

    /** {@code <ad>_1, <ad>_2 ...} diye giden rüyaların sayısı. */
    public static int variants(String prefix) {
        int n = 0;
        while (lines(prefix + (n + 1)) > 0) n++;
        return n;
    }

    private static JsonObject line(String segment, int n) {
        JsonElement e = TIMING.get(segment + "." + n);
        return e == null ? null : e.getAsJsonObject();
    }

    /** Sözün süresi (tick): baştaki kısa sessizlik içinde, sondaki yankı değil. */
    public static int ticks(String segment, int n) {
        JsonObject o = line(segment, n);
        return o == null ? 60 : o.get("ticks").getAsInt();
    }

    /** Bu sözü 990 değil, onun yerine geçen karaltı mı söyler. */
    public static boolean shade(String segment, int n) {
        JsonObject o = line(segment, n);
        return o != null && o.has("shade");
    }

    /** Ağzın o andaki açıklığı (0-1). */
    public static float mouth(String segment, int n, float tick) {
        JsonObject o = line(segment, n);
        if (o == null || tick < 0.0F) return 0.0F;
        String s = o.get("mouth").getAsString();
        float at = tick / 2.0F;
        int i = (int) at;
        return Mth.lerp(at - i, digit(s, i), digit(s, i + 1));
    }

    private static float digit(String s, int i) {
        return i < s.length() ? (s.charAt(i) - '0') / 9.0F : 0.0F;
    }

}
