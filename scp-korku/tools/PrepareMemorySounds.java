import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryUtil;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * SCP-3000'in anılarındaki gerçek ses kayıtlarını hazırlar: indirilen .ogg dosyasını açar, tek kanala indirir, istenen
 * yeri keser, sesini dengeler, uçlarını söndürür ve OggWriter ile yazar. Kaynaklar ve lisansları PHOTO_CREDITS.md'de.
 * Kullanım (scp-korku klasöründe; LWJGL, Gradle önbelleğindeki lwjgl-3.3.1 ve lwjgl-stb-3.3.1 jar'ları ile natives-windows'ları):
 *   javac -cp LWJGL -d build/tools tools/OggWriter.java tools/PrepareMemorySounds.java
 *   java -cp build/tools;LWJGL PrepareMemorySounds KAYNAK_KLASORU src/main/resources/assets/scpkorku/sounds/scp3000
 * bigsoundbank.com dosyaları bsb_<numara>.ogg, Commons dosyaları wm_<ad> olarak durur; MP3 önce .wav'a çevrilir.
 * Yalnız KAYNAK_KLASORU verilirse dosyaların saniye saniye ses düzeyini yazar.
 */
public final class PrepareMemorySounds {
    private static final int RATE = 44100;

    public static void main(String[] args) throws IOException {
        Path in = Path.of(args[0]);
        if (args.length < 2) {
            try (var files = Files.list(in)) {
                for (Path f : files.sorted().toList()) if (f.toString().endsWith(".ogg") && Files.size(f) > 0) levels(f);
            }
            return;
        }
        Path out = Path.of(args[1]);
        Files.createDirectories(out);
        // Yataklar: sahne boyunca (en çok 15 sn) altta çalar.
        bed(out, "class", cut(in, "bsb_2720.ogg", 26, 45));
        bed(out, "lullaby", cut(in, "wm_lullaby.ogg", 0.0, 19));
        bed(out, "rain", cut(in, "bsb_1289.ogg", 2, 21));
        bed(out, "toll", lowpass(speed(cut(in, "bsb_0830.ogg", 1.5, 13.5), 0.62), 3200));
        bed(out, "organ", lowpass(cut(in, "wm_organ.wav", 0.0, 19), 4500));
        bed(out, "dinner", cut(in, "bsb_3542.ogg", 6, 25));
        bed(out, "clock", cut(in, "bsb_1567.ogg", 0, 18.4));
        bed(out, "waves", cut(in, "bsb_1446.ogg", 4, 23));
        bed(out, "breath", lowpass(cut(in, "bsb_2195.ogg", 26, 45), 1500));
        bed(out, "doctors", lowpass(speed(cut(in, "bsb_0684.ogg", 40, 57), 0.88), 1100));
        bed(out, "rails", cut(in, "bsb_3020.ogg", 2, 21));
        bed(out, "applause", cut(in, "bsb_0021.ogg", 3, 22));
        bed(out, "fire", cut(in, "bsb_2857.ogg", 4, 23));
        bed(out, "wind", lowpass(cut(in, "bsb_1714.ogg", 0, 19), 2500));
        bed(out, "waltz", cut(in, "wm_bubbles.ogg", 0.4, 19.4));
        bed(out, "guests", cut(in, "bsb_2968.ogg", 10, 29));
        // Tek tek duyulanlar
        shot(out, "giggle", cut(in, "bsb_1660.ogg", 0, 4.3));
        shot(out, "chalk1", cut(in, "bsb_0541.ogg", 8.8, 11.6));
        shot(out, "chalk2", cut(in, "bsb_0541.ogg", 19, 22));
        shot(out, "bell", cut(in, "bsb_1923.ogg", 0, 3.2));
        // Beşikten duyulan devler: aynı konuşma, çok ağır ve boğuk.
        shot(out, "giant1", lowpass(speed(cut(in, "bsb_0684.ogg", 3.5, 5.7), 0.52), 800));
        shot(out, "giant2", lowpass(speed(cut(in, "bsb_0684.ogg", 44.5, 47), 0.5), 800));
        shot(out, "giant3", lowpass(speed(cut(in, "bsb_0684.ogg", 72, 74), 0.55), 800));
        shot(out, "sob1", cut(in, "wm_cry.ogg", 0.4, 4.3));
        shot(out, "sob2", cut(in, "wm_cry.ogg", 4.4, 8.4));
        shot(out, "sob3", cut(in, "wm_cry.ogg", 16.0, 19.0));
        shot(out, "clink1", cut(in, "bsb_1193.ogg", 30.9, 32.3));
        shot(out, "clink2", cut(in, "bsb_1193.ogg", 33.4, 35.0));
        shot(out, "clink3", cut(in, "bsb_1193.ogg", 36.9, 39.2));
        shot(out, "clink4", cut(in, "bsb_1193.ogg", 14.9, 16.3));
        shot(out, "laugh", cut(in, "bsb_0490.ogg", 0, 5.3));
        shot(out, "gull1", cut(in, "bsb_2573.ogg", 0.4, 3.0));
        shot(out, "gull2", cut(in, "bsb_2573.ogg", 5.3, 8.2));
        shot(out, "gull3", cut(in, "bsb_2573.ogg", 29.9, 34.0));
        shot(out, "beep", lowpass(cut(in, "bsb_1310.ogg", 0, 0.45), 5000));
        shot(out, "flatline", lowpass(cut(in, "bsb_1310.ogg", 15.3, 19.5), 5000));
        shot(out, "whistle", lowpass(cut(in, "bsb_0226.ogg", 0, 5), 1800));
        shot(out, "knocks", cut(in, "bsb_1025.ogg", 0, 7.4));
        shot(out, "cough1", cut(in, "bsb_2181.ogg", 0, 0.95));
        shot(out, "cough2", cut(in, "bsb_0488.ogg", 0, 1.3));
        shot(out, "radio", lowpass(cut(in, "bsb_0312.ogg", 0, 4), 3000));
        shot(out, "toast1", cut(in, "bsb_2886.ogg", 0, 2.4));
        shot(out, "toast2", cut(in, "bsb_2888.ogg", 0, 3));
    }

    private static double[] cut(Path dir, String name, double from, double to) throws IOException {
        double[] x = read(dir.resolve(name));
        return Arrays.copyOfRange(x, (int) (from * RATE), Math.min(x.length, (int) (to * RATE)));
    }

    /** Ortalama düzeyi eşitlenir: hangi anıya düşersen düş ses aynı yükseklikte gelir. */
    private static void bed(Path out, String name, double[] x) throws IOException {
        double sum = 0;
        for (double v : x) sum += v * v;
        double k = 0.075 / Math.sqrt(sum / x.length);
        for (int i = 0; i < x.length; i++) x[i] = soft(x[i] * k);
        save(out, name, x, 0.35, 1.2);
    }

    private static void shot(Path out, String name, double[] x) throws IOException {
        double peak = 0;
        for (double v : x) peak = Math.max(peak, Math.abs(v));
        for (int i = 0; i < x.length; i++) x[i] *= 0.75 / peak;
        save(out, name, x, 0.012, 0.25);
    }

    private static void save(Path out, String name, double[] x, double fadeIn, double fadeOut) throws IOException {
        int a = (int) (fadeIn * RATE), b = (int) (fadeOut * RATE);
        for (int i = 0; i < a && i < x.length; i++) x[i] *= (double) i / a;
        for (int i = 0; i < b && i < x.length; i++) x[x.length - 1 - i] *= (double) i / b;
        OggWriter.write(out.resolve(name + ".ogg"), new double[][]{x}, 512, 12, false);
        System.out.printf("%s %.2f sn%n", name, (double) x.length / RATE);
    }

    /** Tepeleri kırpmadan yumuşakça bastırır. */
    private static double soft(double v) {
        double a = Math.abs(v);
        return a < 0.5 ? v : Math.signum(v) * (0.5 + 0.4 * Math.tanh((a - 0.5) / 0.4));
    }

    private static double[] lowpass(double[] x, double hz) {
        double k = 1 - Math.exp(-2 * Math.PI * hz / RATE), a = 0, b = 0;
        for (int i = 0; i < x.length; i++) {
            a += (x[i] - a) * k;
            b += (a - b) * k;
            x[i] = b;
        }
        return x;
    }

    /** Ogg'a eklenmiş "skeleton" akışını atar (stb_vorbis yalnız Vorbis akışını açar). */
    private static byte[] vorbisOnly(byte[] ogg) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(ogg.length);
        int skeleton = 0;
        boolean found = false;
        for (int p = 0; p + 27 < ogg.length && ogg[p] == 'O' && ogg[p + 1] == 'g'; ) {
            int segments = ogg[p + 26] & 255, size = 27 + segments;
            for (int i = 0; i < segments; i++) size += ogg[p + 27 + i] & 255;
            int serial = ByteBuffer.wrap(ogg, p + 14, 4).getInt(), body = p + 27 + segments;
            if (!found && ogg[body] == 'f' && ogg[body + 1] == 'i' && ogg[body + 2] == 's') {
                found = true;
                skeleton = serial;
            }
            if (!found || serial != skeleton) out.write(ogg, p, Math.min(size, ogg.length - p));
            p += size;
        }
        return out.toByteArray();
    }

    private static double[] wav(Path file) throws IOException {
        try (AudioInputStream raw = AudioSystem.getAudioInputStream(file.toFile())) {
            AudioFormat from = raw.getFormat(), to = new AudioFormat(from.getSampleRate(), 16, from.getChannels(), true, false);
            ByteBuffer pcm = ByteBuffer.wrap(AudioSystem.getAudioInputStream(to, raw).readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            int ch = to.getChannels();
            double[] mono = new double[pcm.capacity() / 2 / ch];
            for (int i = 0; i < mono.length; i++) for (int c = 0; c < ch; c++) mono[i] += pcm.getShort() / 32768.0 / ch;
            return to.getSampleRate() == RATE ? mono : speed(mono, to.getSampleRate() / RATE);
        } catch (UnsupportedAudioFileException e) {
            throw new IOException(e);
        }
    }

    /** Tek kanal, 44100 Hz. */
    private static double[] read(Path file) throws IOException {
        if (file.toString().endsWith(".wav")) return wav(file);
        byte[] bytes = vorbisOnly(Files.readAllBytes(file));
        ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
        data.put(bytes).flip();
        IntBuffer error = MemoryUtil.memAllocInt(1);
        long handle = STBVorbis.stb_vorbis_open_memory(data, error, null);
        if (handle == 0L) throw new IOException(file + " açılamadı: " + error.get(0));
        try (STBVorbisInfo info = STBVorbisInfo.malloc()) {
            STBVorbis.stb_vorbis_get_info(handle, info);
            int ch = info.channels(), rate = info.sample_rate(), n = STBVorbis.stb_vorbis_stream_length_in_samples(handle);
            ShortBuffer pcm = MemoryUtil.memAllocShort(n * ch);
            int got = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, ch, pcm);
            double[] mono = new double[got];
            for (int i = 0; i < got; i++) {
                for (int c = 0; c < ch; c++) mono[i] += pcm.get(i * ch + c) / 32768.0 / ch;
            }
            MemoryUtil.memFree(pcm);
            return rate == RATE ? mono : speed(mono, (double) rate / RATE);
        } finally {
            STBVorbis.stb_vorbis_close(handle);
            MemoryUtil.memFree(data);
            MemoryUtil.memFree(error);
        }
    }

    /** k kat hızlı (ve tiz) çalar. */
    private static double[] speed(double[] x, double k) {
        double[] out = new double[(int) ((x.length - 1) / k)];
        for (int i = 0; i < out.length; i++) {
            double p = i * k;
            int a = (int) p;
            out[i] = x[a] + (x[Math.min(x.length - 1, a + 1)] - x[a]) * (p - a);
        }
        return out;
    }

    private static void levels(Path file) throws IOException {
        double[] x = read(file);
        StringBuilder s = new StringBuilder(file.getFileName() + " " + x.length / RATE + " sn (yarım saniyede bir, -dB):");
        for (int i = 0, step = RATE / 2; i + step <= x.length && i < step * 160; i += step) {
            double sum = 0;
            for (int k = i; k < i + step; k++) sum += x[k] * x[k];
            if (i % (step * 20) == 0) s.append("\n  ").append(i / RATE).append("s:");
            s.append(' ').append(Math.round(-10 * Math.log10(sum / step + 1e-12)));
        }
        System.out.println(s);
    }
}
