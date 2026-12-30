import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * SCP-469'un korosunu ve seslerini hesaplayarak üretir; hazır kayıt, hazır ezgi ya da gerçek birinin sesi kullanılmaz.
 * Beste özgündür, koro sözsüzdür.
 * Kullanım (scp-korku klasöründe):
 *   javac -encoding UTF-8 -d build/tools tools/OggWriter.java tools/GenerateSounds.java tools/GenerateScp469Sounds.java
 *   java -cp build/tools GenerateScp469Sounds koro src/main/resources/assets/scpkorku/sounds/scp469
 *   java -cp build/tools GenerateScp469Sounds efekt src/main/resources/assets/scpkorku/sounds/scp469
 *   java -cp build/tools GenerateScp469Sounds secenek ../muzik-secenekleri/scp469
 *
 * <p>Koro katmanları aynı uzunluktadır ve aynı anda başlar; her biri tek kanaldır, oyun onları dinleyenin çevresine
 * dağıtır ({@code client.AngelChoir}). Notaların kuyruğu ve salonun yankısı döngünün başına sarılır, dikiş yoktur.</p>
 */
public final class GenerateScp469Sounds {
    private static final int RATE = GenerateSounds.RATE;
    private static final double TAU = GenerateSounds.TAU;
    /** 12 ölçü, ölçü başına 4 vuruş. */
    private static final double BEAT = 1.125, BAR = 4 * BEAT;
    private static final int BARS = 12;
    /** Döngünün örnek sayısı; OggWriter döngüde blok boyunun yarısının katını ister. */
    private static final int LOOP = (int) (BARS * BAR * RATE) / 1024 * 1024;

    /** Oyundaki katmanlar, girdikleri sırayla. Kurbanların sesleri (lost) ayrıca eklenir. */
    private static final String[] LAYERS = {"solo", "near", "women", "men", "full"};
    private static final int LOST = 4;

    public static void main(String[] args) throws IOException {
        Files.createDirectories(Path.of(args[1]));
        switch (args[0]) {
            case "koro" -> choir(args[1]);
            case "efekt" -> effects(args[1]);
            case "secenek" -> options(args[1]);
            default -> throw new IllegalArgumentException(args[0]);
        }
    }

    // ================================================================== ses: tek bir şarkıcı

    /** Bir ünlünün gırtlak tınıları: frekans, güç (dB), genişlik. */
    private record Vowel(double[] freq, double[] db, double[] width) {
        double gain(double f, double shift) {
            double sum = 0;
            for (int k = 0; k < freq.length; k++) {
                double d = (f - freq[k] * shift) / (width[k] * 0.9);
                sum += Math.pow(10, db[k] / 20) / Math.sqrt(1 + d * d);
            }
            return sum;
        }

        Vowel towards(Vowel o, double t) {
            double[] f = new double[5], d = new double[5], w = new double[5];
            for (int k = 0; k < 5; k++) {
                f[k] = freq[k] + (o.freq[k] - freq[k]) * t;
                d[k] = db[k] + (o.db[k] - db[k]) * t;
                w[k] = width[k] + (o.width[k] - width[k]) * t;
            }
            return new Vowel(f, d, w);
        }
    }

    private static Vowel vowel(double f1, double f2, double f3, double f4, double f5, double d2, double d3, double d4, double d5) {
        return new Vowel(new double[]{f1, f2, f3, f4, f5}, new double[]{0, d2, d3, d4, d5}, new double[]{85, 95, 130, 150, 170});
    }

    /** Ses türleri: "a", "o", "u". */
    private enum Range {
        SOPRANO(vowel(820, 1180, 2900, 3900, 4950, -6, -26, -22, -46), vowel(470, 820, 2830, 3800, 4950, -10, -24, -26, -50),
                vowel(350, 720, 2700, 3800, 4950, -15, -35, -40, -58)),
        ALTO(vowel(780, 1150, 2800, 3500, 4950, -5, -21, -33, -56), vowel(450, 800, 2830, 3500, 4950, -9, -19, -29, -54),
                vowel(335, 700, 2530, 3500, 4950, -13, -31, -40, -62)),
        TENOR(vowel(650, 1080, 2650, 2900, 3250, -6, -10, -11, -22), vowel(410, 800, 2600, 2800, 3000, -10, -14, -15, -26),
                vowel(350, 620, 2700, 2900, 3300, -18, -21, -20, -28)),
        BASS(vowel(600, 1040, 2250, 2450, 2750, -7, -12, -12, -21), vowel(400, 760, 2400, 2600, 2900, -11, -21, -21, -38),
                vowel(350, 610, 2400, 2675, 2950, -19, -31, -30, -37));

        final Vowel a, o, u;

        Range(Vowel a, Vowel o, Vowel u) {
            this.a = a;
            this.o = o;
            this.u = u;
        }
    }

    /** Vuruş cinsinden başlangıç ve uzunluk; legato ise önceki notadan kayarak gelir. */
    private record Note(double at, double length, double midi, boolean legato) {}

    /** Şarkıcının huyu. */
    private static final class Singer {
        final Random rnd;
        final Range range;
        double detune, shift, vibRate, vibDepth, late, breath = 0.03, tilt = 0.55, tremble, sag, open = 1.0, glide = 0.11, attack = 0.32, release = 0.55;

        Singer(Range range, long seed) {
            this.range = range;
            rnd = new Random(seed);
            detune = rnd.nextGaussian() * 0.055;
            shift = 1 + rnd.nextGaussian() * 0.035;
            vibRate = 5.1 + rnd.nextGaussian() * 0.45;
            vibDepth = 0.24 + rnd.nextDouble() * 0.16;
            late = rnd.nextDouble() * 0.11;
        }
    }

    /**
     * Notaları tek kişilik sesle söyler. Ses, gırtlağın tınılarından geçen armoniklerin toplamıdır: titreşim armonikleri
     * tınıların altında gezdirdiği için insan sesi gibi parlar. {@code out} döngüdür, taşan kuyruk başa sarılır.
     *
     * @param dyn vuruşa göre gür söyleme (0-1); hem sesi hem parlaklığı açar
     */
    private static void sing(double[] out, Singer s, List<Note> notes, java.util.function.DoubleUnaryOperator dyn, double gain) {
        List<List<Note>> phrases = new ArrayList<>();
        for (Note n : notes) {
            if (phrases.isEmpty() || !n.legato) phrases.add(new ArrayList<>());
            phrases.get(phrases.size() - 1).add(n);
        }
        for (List<Note> p : phrases) phrase(out, s, p, dyn, gain);
    }

    private static void phrase(double[] out, Singer s, List<Note> notes, java.util.function.DoubleUnaryOperator dyn, double gain) {
        Note first = notes.get(0), last = notes.get(notes.size() - 1);
        double begin = first.at * BEAT + s.late, end = (last.at + last.length) * BEAT + s.late, seconds = end - begin + s.release;
        int total = (int) (seconds * RATE), start = (int) (begin * RATE);
        int block = 128, max = 70;
        double[] amp = new double[max], next = new double[max];
        double phase = s.rnd.nextDouble(), vib = s.rnd.nextDouble() * TAU, drift = 0, jitter = 0, shimmer = 0, slow = 0;
        double shake = s.rnd.nextDouble() * TAU;
        GenerateSounds.Svf n1 = new GenerateSounds.Svf(), n2 = new GenerateSounds.Svf();
        double f = 0, fNext = 0, level = 0, levelNext = 0;
        Vowel v = s.range.a;
        for (int i = 0; i < total; i++) {
            int in = i % block;
            if (in == 0) {
                double t = (double) i / RATE, abs = begin + t;
                // Hangi nota, ne kadar kayarak
                double midi = first.midi, since = t;
                for (int k = 1; k < notes.size(); k++) {
                    double at = notes.get(k).at * BEAT + s.late - begin;
                    if (t > at - s.glide) {
                        midi = notes.get(k - 1).midi + (notes.get(k).midi - notes.get(k - 1).midi) * GenerateSounds.ramp(t, at - s.glide, at + s.glide);
                        since = t - at;
                    }
                }
                drift += (s.rnd.nextGaussian() * 0.05 - drift) * 0.012;
                slow += (s.rnd.nextGaussian() - slow) * 0.02;
                jitter = s.rnd.nextGaussian() * 0.018;
                shimmer += (s.rnd.nextGaussian() * 0.10 - shimmer) * 0.2;
                double vibrato = s.vibDepth * GenerateSounds.ramp(since, 0.25, 1.3) * Math.sin(vib + TAU * s.vibRate * t + slow * 0.5);
                double tremor = s.tremble * Math.sin(shake + TAU * 8.3 * t + 2 * slow);
                double scoop = -0.35 * Math.exp(-t / 0.09); // sese alttan girer
                double hz = GenerateSounds.hz(midi + s.detune + drift + jitter + vibrato + scoop + 0.45 * tremor
                        - s.sag * GenerateSounds.ramp(t, seconds * 0.45, seconds));
                double beat = abs / BEAT % (BARS * 4), effort = Math.max(0, Math.min(1, dyn.applyAsDouble(beat)));
                double env = GenerateSounds.ramp(t, 0, s.attack) * (1 - GenerateSounds.ramp(t, end - begin - 0.08, end - begin + s.release));
                v = s.open < 0.5 ? s.range.u.towards(s.range.o, Math.min(1, s.open * 2 + effort * 0.25))
                        : s.range.o.towards(s.range.a, Math.min(1, (s.open - 0.5) * 2 * (0.55 + 0.45 * effort)));
                f = i == 0 ? hz : fNext;
                fNext = hz;
                level = levelNext;
                levelNext = env * (0.32 + 0.68 * effort) * (1 + shimmer) * (1 + 0.6 * tremor);
                double tilt = s.tilt + 0.55 * (1 - effort);
                System.arraycopy(next, 0, amp, 0, max);
                // Tiz notada ağız açılır: ilk tını temel sesin altına düşmez.
                double shift = s.shift, f1 = v.freq[0] * shift;
                Vowel w = f1 < hz * 1.04 ? new Vowel(new double[]{hz * 1.04 / shift, Math.max(v.freq[1], hz * 1.45 / shift), v.freq[2], v.freq[3], v.freq[4]}, v.db, v.width) : v;
                for (int h = 0; h < max; h++) {
                    double hf = hz * (h + 1);
                    next[h] = hf > 6200 ? 0 : w.gain(hf, shift) * Math.pow(h + 1, -tilt) * (1 - GenerateSounds.ramp(hf, 5000, 6200));
                }
                if (i == 0) System.arraycopy(next, 0, amp, 0, max);
            }
            double k = (double) in / block, hz = f + (fNext - f) * k, e = level + (levelNext - level) * k;
            phase += hz / RATE;
            phase -= Math.floor(phase);
            // sin(n x) ardışık bağıntıyla: her armonik için ayrı sinüs hesaplamaya gerek kalmaz.
            double x = TAU * phase, c2 = 2 * Math.cos(x), s0 = 0, s1 = Math.sin(x), sum = 0;
            for (int h = 0; h < max; h++) {
                double a = amp[h] + (next[h] - amp[h]) * k;
                if (a == 0 && next[h] == 0) break;
                sum += a * s1;
                double s2 = c2 * s1 - s0;
                s0 = s1;
                s1 = s2;
            }
            double air = s.rnd.nextDouble() * 2 - 1;
            n1.run(air, v.freq[1] * s.shift * 1.3, 1.6);
            n2.run(air, 3600, 1.2);
            sum += (n1.band * 1.2 + n2.band * 0.7) * s.breath;
            out[Math.floorMod(start + i, out.length)] += sum * e * gain;
        }
    }

    // ================================================================== salon

    /**
     * Büyük, taştan bir salon: 12 gecikme hattı birbirine karışır; tizler önce söner. Giriş döngüdür: iki tur önceden
     * çalıştırılır, böylece sonundaki yankı başta da duyulur ve döngü kusursuz birleşir.
     */
    private static double[] hall(double[] in, double seconds, double bright, double predelay, boolean loop) {
        int[] size = {1949, 2293, 2719, 3109, 3539, 3967, 4423, 4889, 5347, 5779, 6229, 6733};
        int n = size.length, pre = (int) (predelay * RATE), len = in.length;
        double[][] line = new double[n][];
        double[] damp = new double[n], gain = new double[n], phase = new double[n];
        int[] at = new int[n];
        for (int i = 0; i < n; i++) {
            line[i] = new double[size[i] + 40];
            gain[i] = Math.pow(10, -3.0 * size[i] / RATE / seconds);
            phase[i] = i * 0.7;
        }
        // Girişi dağıtan geçirgen süzgeçler: tek tek yankı duyulmasın
        int[] pass = {341, 557, 907, 1213};
        double[][] diffuse = new double[4][];
        int[] dp = new int[4];
        for (int i = 0; i < 4; i++) diffuse[i] = new double[pass[i]];
        double[] out = new double[len], read = new double[n];
        int turns = loop ? 3 : 1;
        for (long step = 0; step < (long) turns * len; step++) {
            int i = (int) (step % len);
            double x = loop ? in[Math.floorMod(i - pre, len)] : i >= pre ? in[i - pre] : 0;
            for (int k = 0; k < 4; k++) {
                double d = diffuse[k][dp[k]], y = d - 0.62 * x;
                diffuse[k][dp[k]] = x + 0.62 * y;
                if (++dp[k] == diffuse[k].length) dp[k] = 0;
                x = y;
            }
            double sum = 0;
            for (int k = 0; k < n; k++) {
                int l = line[k].length;
                // Hatların boyu ağır ağır oynar: metalik tını oluşmaz. Dalga döngüye tam sığar.
                double wob = 14 + 9 * Math.sin(phase[k] + TAU * (7 + k) * i / len);
                int w = (int) wob;
                double fr = wob - w;
                double a = line[k][Math.floorMod(at[k] - size[k] - w + 2 * l, l)], b = line[k][Math.floorMod(at[k] - size[k] - w - 1 + 2 * l, l)];
                double v = a + (b - a) * fr;
                damp[k] += (v - damp[k]) * bright;
                read[k] = damp[k] * gain[k];
                sum += read[k];
            }
            double mix = sum * 2 / n;
            for (int k = 0; k < n; k++) {
                line[k][at[k]] = x * (k % 2 == 0 ? 0.35 : -0.35) + read[k] - mix;
                if (++at[k] == line[k].length) at[k] = 0;
            }
            if (step >= (long) (turns - 1) * len) {
                double y = 0;
                for (int k = 0; k < n; k++) y += (k % 3 == 1 ? -1 : 1) * read[k];
                out[i] = y * 0.55;
            }
        }
        return out;
    }

    private static double rms(double[] a) {
        double s = 0;
        for (double v : a) s += v * v;
        return Math.sqrt(s / a.length);
    }

    /** Kuru ses ile salonu karıştırır, istenen ortalama güce getirir. */
    private static double[] finish(double[] dry, double wet, double seconds, double bright, double loud) {
        double[] h = hall(dry, seconds, bright, 0.045, true), o = new double[dry.length];
        double k = rms(dry) / Math.max(1e-9, rms(h));
        for (int i = 0; i < o.length; i++) o[i] = dry[i] * (1 - wet) + h[i] * k * wet;
        // Alçak gümbürtüyü ayıkla (döngü: süzgeç bir tur önceden ısınır)
        GenerateSounds.Svf hp = new GenerateSounds.Svf();
        for (int i = 0; i < 2 * o.length; i++) {
            int j = i % o.length;
            hp.run(o[j], 55, 0.707);
            if (i >= o.length) o[j] = hp.high;
        }
        even(o);
        double g = loud / rms(o);
        for (int i = 0; i < o.length; i++) o[i] = Math.tanh(o[i] * g * 1.05) / 1.05;
        return o;
    }

    /** Salonun tınladığı notalar öne fırlamasın: çeyrek saniyelik ortalamaya bakıp tepeleri yumuşakça bastırır. */
    private static void even(double[] o) {
        double mean = rms(o), follow = mean * mean, a = 1.0 / (0.25 * RATE);
        double[] gain = new double[o.length];
        for (int i = 0; i < 2 * o.length; i++) {
            int j = i % o.length;
            follow += (o[j] * o[j] - follow) * a;
            if (i >= o.length) gain[j] = Math.min(1.3, Math.pow(Math.sqrt(follow) / mean + 0.05, -0.5));
        }
        for (int j = 0; j < o.length; j++) o[j] *= gain[(j + RATE / 8) % o.length];
    }

    // ================================================================== beste

    /** Ölçü başına akor: bas, tenor, alto, soprano 2, soprano 1 (midi). Re majörden başlar, 9. ölçüde ışığı söner. */
    private static final int[][] CHORDS = {
            {50, 57, 62, 66, 69}, // D
            {47, 54, 62, 66, 69}, // Bm7
            {43, 55, 62, 66, 71}, // Gmaj7
            {45, 57, 62, 64, 73}, // Asus4 -> A
            {42, 57, 61, 66, 73}, // F#m
            {43, 55, 62, 66, 69}, // Gmaj9
            {40, 55, 59, 66, 67}, // Em9
            {45, 57, 62, 64, 69}, // Asus4
            {46, 53, 62, 65, 69}, // Bbmaj7
            {48, 55, 60, 64, 74}, // Cadd9
            {43, 55, 58, 62, 70}, // Gm
            {50, 57, 62, 64, 69}, // Dadd9, üçlüsü yok: çözülmez
    };

    /** İlk duyulan tek ses: {vuruş, uzunluk, nota, bağlı mı}. */
    private static final double[][] SOLO = {
            {0, 3, 69, 0}, {3, 1, 71, 1}, {4, 3.4, 66, 1},
            {9, 1, 67, 0}, {10, 1, 69, 1}, {11, 1, 71, 1}, {12, 2, 73, 1}, {14, 1.6, 69, 1},
            {16, 3, 73, 0}, {19, 1, 71, 1}, {20, 2, 69, 1}, {22, 1.7, 66, 1},
            {24, 1, 67, 0}, {25, 1, 66, 1}, {26, 2, 64, 1}, {28, 1, 62, 1}, {29, 2.6, 64, 1},
            {32, 2, 65, 0}, {34, 2, 69, 1}, {36, 3, 74, 1}, {39, 1, 72, 1}, {40, 2, 70, 1}, {42, 1, 69, 1}, {43, 1, 67, 1}, {44, 3.4, 69, 1}};

    private static List<Note> solo(double octave) {
        List<Note> l = new ArrayList<>();
        for (double[] n : SOLO) l.add(new Note(n[0], n[1], n[2] + octave, n[3] == 1));
        return l;
    }

    /** Akorun bir partisi; komşu ölçüde aynı nota tutulur, değişince kayılır. Dört ölçüde bir nefes alınır. */
    private static List<Note> part(int voice, double octave, int breathe) {
        List<Note> l = new ArrayList<>();
        for (int b = 0; b < BARS; b++) {
            boolean fresh = b % breathe == 0;
            int midi = CHORDS[b][voice];
            double at = b * 4.0, len = (b + 1) % breathe == 0 ? 3.5 : 4.0;
            if (b == 3 && voice == 2) { // dörtlü çözülür
                l.add(new Note(at, 2, 62 + octave, !fresh));
                l.add(new Note(at + 2, len - 2, 61 + octave, true));
                continue;
            }
            l.add(new Note(at, len, midi + octave, !fresh));
        }
        return l;
    }

    /** Ölçü ölçü kabarıp inen nefes. */
    private static double swell(double beat, double low, double high) {
        return low + (high - low) * 0.5 * (1 - Math.cos(TAU * beat / 8)) * (0.75 + 0.25 * Math.sin(TAU * beat / (BARS * 4)));
    }

    /** Birkaç kişi aynı partiyi söyler. Paralel hesaplanır, sonuç sıradan bağımsızdır. */
    private static void section(double[] out, Range range, int singers, long seed, List<Note> notes, double open, double low, double high, double gain,
                                java.util.function.Consumer<Singer> trait) {
        double[][] each = IntStream.range(0, singers).parallel().mapToObj(i -> {
            double[] o = new double[LOOP];
            Singer s = new Singer(range, seed * 1000 + i);
            s.open = open;
            if (trait != null) trait.accept(s);
            sing(o, s, notes, b -> swell(b, low, high), gain / Math.sqrt(singers));
            return o;
        }).toArray(double[][]::new);
        for (double[] e : each) for (int i = 0; i < LOOP; i++) out[i] += e[i];
    }

    private static double[] layer(String name) {
        double[] o = new double[LOOP];
        switch (name) {
            // Uzakta tek bir ses: neredeyse yalnız yankısı gelir.
            case "solo" -> {
                section(o, Range.SOPRANO, 1, 4691, solo(0), 0.42, 0.25, 0.75, 1.0, s -> {
                    s.detune = 0;
                    s.vibDepth = 0.30;
                    s.breath = 0.05;
                    s.attack = 0.45;
                    s.glide = 0.16;
                });
                return finish(o, 0.72, 5.8, 0.50, 0.085);
            }
            // Ona katılan üç kişi: ağızları kapalı.
            case "near" -> {
                section(o, Range.ALTO, 3, 4692, part(2, 0, 4), 0.12, 0.2, 0.6, 1.0, s -> s.attack = 0.8);
                section(o, Range.ALTO, 2, 4693, part(1, 0, 3), 0.10, 0.2, 0.6, 0.8, s -> s.attack = 0.8);
                return finish(o, 0.60, 5.4, 0.45, 0.075);
            }
            case "women" -> {
                section(o, Range.SOPRANO, 6, 4694, part(4, 0, 4), 0.80, 0.25, 0.85, 1.0, null);
                section(o, Range.SOPRANO, 5, 4695, part(3, 0, 3), 0.80, 0.25, 0.85, 0.95, null);
                section(o, Range.ALTO, 6, 4696, part(2, 0, 4), 0.85, 0.25, 0.85, 1.0, null);
                return finish(o, 0.52, 5.0, 0.55, 0.105);
            }
            case "men" -> {
                section(o, Range.TENOR, 6, 4697, part(1, 0, 4), 0.80, 0.25, 0.85, 1.0, null);
                section(o, Range.BASS, 6, 4698, part(0, 0, 3), 0.75, 0.3, 0.9, 1.15, null);
                section(o, Range.TENOR, 4, 4699, part(2, 0, 3), 0.80, 0.25, 0.85, 0.7, null);
                return finish(o, 0.50, 5.0, 0.55, 0.115);
            }
            // Doruk: soprano bir oktav yukarıda, basların altında bir kat daha; herkes ağzını sonuna kadar açar.
            case "full" -> {
                List<Note> high = new ArrayList<>();
                int[] top = {81, 81, 83, 85, 85, 81, 79, 81, 81, 86, 82, 81};
                for (int b = 0; b < BARS; b++) high.add(new Note(b * 4.0, b % 2 == 1 ? 3.7 : 4, top[b], b % 2 == 1));
                section(o, Range.SOPRANO, 7, 4700, high, 1.0, 0.7, 1.0, 0.85, s -> s.vibDepth *= 1.25);
                section(o, Range.SOPRANO, 5, 4701, part(4, 0, 2), 1.0, 0.7, 1.0, 0.9, null);
                section(o, Range.ALTO, 5, 4702, part(3, 0, 2), 1.0, 0.7, 1.0, 0.9, null);
                section(o, Range.TENOR, 6, 4703, part(2, 0, 2), 1.0, 0.7, 1.0, 1.1, s -> s.tilt = 0.35);
                section(o, Range.BASS, 6, 4704, part(0, 0, 2), 1.0, 0.8, 1.0, 1.3, s -> s.tilt = 0.4);
                List<Note> deep = new ArrayList<>();
                for (int b = 0; b < BARS; b++) deep.add(new Note(b * 4.0, 3.8, CHORDS[b][0] > 45 ? CHORDS[b][0] - 12 : CHORDS[b][0], false));
                section(o, Range.BASS, 4, 4705, deep, 0.7, 0.8, 1.0, 1.1, s -> s.tilt = 0.4);
                return finish(o, 0.48, 5.6, 0.62, 0.150);
            }
            // Seçenek 2: kilisede çalınan bir şey değil, akorları tutan eski borular.
            case "organ" -> {
                double[][] ranks = {{1, 1.0}, {2, 0.55}, {3, 0.22}, {4, 0.30}, {6, 0.10}, {8, 0.12}};
                for (int b = 0; b < BARS; b++) for (int v = 0; v < 5; v++) {
                    for (double[] r : ranks) {
                        double f = GenerateSounds.hz(CHORDS[b][v] - (v == 0 ? 12 : 0)) * r[0] * (1 + 0.0009 * (v - 2)), ph = (v * 0.37 + r[0] * 0.19) % 1;
                        int from = (int) (b * BAR * RATE), len = (int) ((BAR + 0.25) * RATE);
                        for (int i = 0; i < len; i++) {
                            double t = (double) i / RATE, e = GenerateSounds.ramp(t, 0, 0.12) * (1 - GenerateSounds.ramp(t, BAR - 0.02, BAR + 0.22));
                            double chiff = Math.exp(-t / 0.04) * 0.3;
                            o[(from + i) % LOOP] += Math.sin(TAU * (f * t + ph)) * r[1] * e * (1 + chiff) * (1 + 0.03 * Math.sin(TAU * 2.1 * t + v)) * 0.2;
                        }
                    }
                }
                return finish(o, 0.45, 5.0, 0.6, 0.085);
            }
            // Seçenek 3: çok uzakta ağır ağır vuran çanlar.
            case "bells" -> {
                GenerateSounds.rnd = new Random(469);
                double[][] strokes = {{0, 50}, {6, 57}, {8, 47}, {16, 54}, {22, 61}, {24, 52}, {32, 46}, {36, 48}, {38, 55}, {44, 50}};
                for (double[] b : strokes) {
                    double f = GenerateSounds.hz(b[1]);
                    double[] hit = GenerateSounds.hit(9, f * 0.5, 0.7, 5.5, f, 1.0, 3.6, f * 1.19, 0.55, 2.8, f * 1.5, 0.35, 2.0, f * 2.0, 0.6, 1.8,
                            f * 2.52, 0.25, 1.1, f * 2.66, 0.2, 1.0, f * 3.0, 0.2, 0.8, f * 4.1, 0.15, 0.4, f * 5.4, 0.1, 0.25);
                    int from = (int) (b[0] * BEAT * RATE);
                    for (int i = 0; i < hit.length; i++) o[(from + i) % LOOP] += hit[i] * 0.3;
                }
                double[] far = GenerateSounds.lowpass(o, 1500);
                return finish(far, 0.75, 6.5, 0.4, 0.070);
            }
            default -> {
                return lost(o, Integer.parseInt(name.substring(4)));
            }
        }
    }

    /** İçine çektiklerinin sesleri: akora uyar ama tam değil. Kimi titrer, kimi yarım ses yukarıda kalır, kimi hiç susmaz. */
    private static double[] lost(double[] o, int n) {
        switch (n) {
            case 1 -> { // ağlayarak söyleyen bir erkek, hep biraz pes
                section(o, Range.TENOR, 1, 4711, part(2, 0, 2), 0.75, 0.3, 0.8, 1.0, s -> {
                    s.detune = -0.32;
                    s.tremble = 0.32;
                    s.breath = 0.12;
                    s.sag = 0.7;
                });
                return finish(o, 0.45, 4.5, 0.55, 0.055);
            }
            case 2 -> { // akora yarım ses yukarıdan sürtünen bir kadın
                List<Note> l = new ArrayList<>();
                int[] at = {70, 70, 72, 70, 74, 70, 68, 70, 70, 75, 71, 70};
                for (int b = 0; b < BARS; b++) if (b % 3 != 2) l.add(new Note(b * 4 + 1, 2.8, at[b], false));
                section(o, Range.SOPRANO, 2, 4712, l, 0.55, 0.2, 0.7, 1.0, s -> {
                    s.breath = 0.14;
                    s.attack = 1.1;
                    s.tremble = 0.12;
                });
                return finish(o, 0.6, 5.0, 0.5, 0.045);
            }
            case 3 -> { // notayı bulamayıp kayan sesler
                Random r = new Random(4713);
                for (int k = 0; k < 5; k++) {
                    List<Note> l = new ArrayList<>();
                    double at = r.nextDouble() * 3;
                    while (at < BARS * 4 - 6) {
                        int chord = CHORDS[(int) (at / 4) % BARS][1 + r.nextInt(3)];
                        double len = 2.5 + r.nextDouble() * 2.5;
                        l.add(new Note(at, len * 0.45, chord + 2.0 + r.nextDouble() * 2, false));
                        l.add(new Note(at + len * 0.45, len * 0.55, chord - 0.25, true));
                        at += len + 1.5 + r.nextDouble() * 4;
                    }
                    section(o, k % 2 == 0 ? Range.TENOR : Range.ALTO, 1, 4720 + k, l, 0.65, 0.3, 0.7, 0.5, s -> {
                        s.glide = 0.7;
                        s.breath = 0.10;
                        s.tremble = 0.08;
                    });
                }
                return finish(o, 0.62, 5.0, 0.5, 0.050);
            }
            default -> { // artık kalabalık: hiç nefes almadan uğuldayanlar
                Random r = new Random(4714);
                for (int k = 0; k < 14; k++) {
                    List<Note> l = new ArrayList<>();
                    double base = 45 + r.nextInt(5) * 5 + r.nextDouble() * 0.8;
                    for (int b = 0; b < BARS; b++) l.add(new Note(b * 4, 4, base + Math.round(Math.sin(b * 1.7 + k)) * 1.0, b != 0));
                    section(o, k % 3 == 0 ? Range.ALTO : k % 3 == 1 ? Range.TENOR : Range.BASS, 1, 4740 + k, l, 0.2 + 0.4 * r.nextDouble(), 0.2, 0.6, 0.35, s -> {
                        s.glide = 0.6;
                        s.breath = 0.08;
                    });
                }
                return finish(o, 0.55, 4.5, 0.45, 0.060);
            }
        }
    }

    private static void saveLoop(String dir, String name, double[] sound) throws IOException {
        double peak = 0;
        for (double v : sound) peak = Math.max(peak, Math.abs(v));
        OggWriter.write(Path.of(dir, name + ".ogg"), new double[][]{sound}, 2048, 9, true);
        System.out.printf(java.util.Locale.ROOT, "%s %.2f sn, tepe %.2f, ortalama %.3f%n", name, (double) sound.length / RATE, peak, rms(sound));
    }

    private static void choir(String dir) throws IOException {
        for (String l : LAYERS) saveLoop(dir, "choir_" + l, layer(l));
        for (int i = 1; i <= LOST; i++) saveLoop(dir, "choir_lost" + i, layer("lost" + i));
    }

    // ================================================================== kullanıcının dinleyeceği seçenekler

    /**
     * Üç aday: yalnız koro; koro ve org; koro ve uzak çanlar. Oyundaki gibi tek sesle başlar, doruğa çıkar ve tüyün
     * saplandığı anda kesilir. Dosyada katmanlar çevreye oyundaki gibi dağıtılır.
     */
    private static void options(String dir) throws IOException {
        List<double[]> base = new ArrayList<>();
        for (String l : LAYERS) base.add(layer(l));
        String[] files = {"1-yalniz-koro", "2-koro-ve-org", "3-koro-ve-uzak-canlar"}, extra = {null, "organ", "bells"};
        for (int k = 0; k < files.length; k++) {
            List<double[]> all = new ArrayList<>(base);
            if (extra[k] != null) all.add(layer(extra[k]));
            // Katman başına: hangi anda girer, tam sesine ne zaman ulaşır, çevredeki yeri
            double[][] rise = {{0, 5}, {10, 18}, {18, 30}, {26, 38}, {38, 50}, {8, 34}};
            double[] pan = {0.0, -0.35, 0.5, -0.55, 0.0, 0.25};
            int cut = (int) (62.0 * RATE), end = cut + (int) (3.0 * RATE);
            double[][] out = new double[2][end];
            for (int l = 0; l < all.size(); l++) {
                double[] a = all.get(l);
                double left = Math.cos((pan[l] + 1) * Math.PI / 4) * 1.35, right = Math.sin((pan[l] + 1) * Math.PI / 4) * 1.35;
                for (int i = 0; i < cut; i++) {
                    double t = (double) i / RATE, g = GenerateSounds.ramp(t, rise[l][0], rise[l][1]);
                    if (l == 0) g *= 0.9;
                    double v = a[i % LOOP] * g;
                    out[0][i] += v * left;
                    out[1][i] += v * right;
                }
            }
            double peak = 0;
            for (double[] c : out) for (double v : c) peak = Math.max(peak, Math.abs(v));
            double g = Math.min(1.6, 0.92 / peak);
            for (double[] c : out) for (int i = 0; i < c.length; i++) c[i] *= g;
            OggWriter.write(Path.of(dir, files[k] + ".ogg"), out, 2048, 10, false);
            System.out.printf("%s %.1f sn%n", files[k], (double) end / RATE);
        }
        // Seçenek değişirse oyuna bağlanacak döngüler
        saveLoop(dir, "choir_organ", layer("organ"));
        saveLoop(dir, "choir_bells", layer("bells"));
    }

    // ================================================================== öteki sesler

    private static void effects(String dir) throws IOException {
        GenerateSounds.rnd = new Random(469);
        for (int i = 1; i <= 4; i++) weep(dir, i);
        for (int i = 1; i <= 2; i++) scream(dir, i);
        joined(dir);
        for (int i = 1; i <= 3; i++) rustle(dir, i);
        for (int i = 1; i <= 2; i++) flap(dir, i);
        unfold(dir);
        strike(dir);
        for (int i = 1; i <= 2; i++) pierce(dir, i);
        wrap(dir);
        crash(dir);
        for (int i = 1; i <= 2; i++) tear(dir, i);
        surge(dir);
        for (int i = 1; i <= 2; i++) muffledBell(dir, i);
        for (int i = 1; i <= 3; i++) quill(dir, i);
    }

    /** Gırtlaktan geçen tek ses: frekansı, gücü ve ünlüsü zamanla verilen serbest bir sesleniş. */
    private static double[] voice(double seconds, Range range, java.util.function.DoubleUnaryOperator hz, java.util.function.DoubleUnaryOperator loud,
                                  java.util.function.DoubleUnaryOperator open, double tilt, double breath, double rough) {
        double[] o = GenerateSounds.buf(seconds);
        double phase = 0, sub = 0;
        double[] amp = new double[60];
        GenerateSounds.Svf n = new GenerateSounds.Svf();
        double jitter = 0;
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            if (i % 64 == 0) {
                jitter += (GenerateSounds.rnd.nextGaussian() * rough * 0.10 - jitter) * 0.4;
                double f = hz.applyAsDouble(t), w = open.applyAsDouble(t);
                Vowel v = w < 0.5 ? range.u.towards(range.o, w * 2) : range.o.towards(range.a, (w - 0.5) * 2);
                double shift = Math.max(1.05, f * 1.02 / v.freq[0]);
                for (int h = 0; h < amp.length; h++) {
                    double hf = f * (h + 1);
                    amp[h] = hf > 7500 ? 0 : v.gain(hf, hf < f * 1.5 ? shift : 1.05) * Math.pow(h + 1, -tilt);
                }
            }
            double f = hz.applyAsDouble(t) * (1 + jitter);
            phase += f / RATE;
            sub += f * 0.5 / RATE;
            double x = TAU * (phase - Math.floor(phase)), c2 = 2 * Math.cos(x), s0 = 0, s1 = Math.sin(x), sum = 0;
            for (double a : amp) {
                sum += a * s1;
                double s2 = c2 * s1 - s0;
                s0 = s1;
                s1 = s2;
            }
            double air = GenerateSounds.noise();
            n.run(air, 1600 + 900 * open.applyAsDouble(t), 1.1);
            o[i] = (sum * (1 + rough * 0.8 * Math.sin(TAU * sub)) + n.band * breath * 2.2) * loud.applyAsDouble(t);
        }
        return o;
    }

    /** Kanatların içinden gelen ağlama: kesik kesik alınan nefesler, ardından titreyerek inen bir inilti. */
    private static void weep(String dir, int n) throws IOException {
        double len = GenerateSounds.range(5.5, 7.5);
        double[] o = GenerateSounds.buf(len + 1.5);
        double at = 0.1;
        double pitch = 236 + 22 * (n % 3);
        while (at < len - 1.6) {
            int gasps = 2 + GenerateSounds.rnd.nextInt(4);
            for (int g = 0; g < gasps; g++) {
                double d = GenerateSounds.range(0.09, 0.15);
                double[] in = GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(d), t -> 900 + 2200 * t / d, 1.4), t -> Math.sin(Math.PI * t / d));
                GenerateSounds.mix(o, in, at, 0.55 + 0.12 * g);
                double[] catching = voice(d * 0.8, Range.ALTO, t -> pitch * (1.5 + 0.4 * t / d), t -> 0.35 * Math.sin(Math.PI * Math.min(1, t / (d * 0.8))), t -> 0.3, 1.1, 0.4, 0.5);
                GenerateSounds.mix(o, catching, at + d * 0.3, 0.5);
                at += d + GenerateSounds.range(0.05, 0.11);
            }
            double d = GenerateSounds.range(0.9, 1.9), top = pitch * GenerateSounds.range(1.22, 1.55), low = pitch * GenerateSounds.range(0.80, 0.95),
                    rate = GenerateSounds.range(6.0, 8.0);
            double[] moan = voice(d, Range.ALTO,
                    t -> (low + (top - low) * Math.pow(1 - t / d, 1.4) * GenerateSounds.ramp(t, -0.05, 0.10)) * (1 + 0.03 * Math.sin(TAU * rate * t)),
                    t -> GenerateSounds.ramp(t, 0, 0.12) * (1 - GenerateSounds.ramp(t, d * 0.55, d)) * (0.62 + 0.38 * Math.sin(TAU * rate * t + 1)),
                    t -> 0.55 - 0.45 * t / d, 0.95, 0.35, 0.28);
            GenerateSounds.mix(o, moan, at, 0.9);
            at += d + GenerateSounds.range(0.35, 1.1);
        }
        // Tüylerin içinden: yalnız pes tınılar geçer
        double[] m = GenerateSounds.lowpass(GenerateSounds.lowpass(o, 780), 1150);
        GenerateSounds.save(dir, "weep" + n, GenerateSounds.inRoom(m, 1.6, 1.6), 0.72);
    }

    /** Kurbanın çığlığı: yükselir, kırılır, soluğu biter. */
    private static void scream(String dir, int n) throws IOException {
        double len = n == 1 ? 2.3 : 1.9, base = n == 1 ? 640 : 560;
        double[] crack = {0.62 + 0.1 * n, 1.25};
        double[] o = voice(len, Range.ALTO,
                t -> base * (0.55 + 0.55 * GenerateSounds.ramp(t, 0, 0.16) - 0.42 * GenerateSounds.ramp(t, 0.9, len))
                        * (1 + 0.035 * Math.sin(TAU * 7.2 * t)) * (Math.abs(t - crack[0]) < 0.035 ? 1.32 : 1) * (Math.abs(t - crack[1]) < 0.05 ? 0.72 : 1),
                t -> GenerateSounds.ramp(t, 0, 0.05) * (1 - 0.7 * GenerateSounds.ramp(t, 0.9, len * 0.9)) * (1 - GenerateSounds.ramp(t, len - 0.25, len)),
                t -> 1.0 - 0.4 * GenerateSounds.ramp(t, 1.0, len), 0.25, 0.9, 0.85);
        for (int i = 0; i < o.length; i++) o[i] = Math.tanh(o[i] * 1.7);
        double[] gasp = GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(0.6), t -> 1500 + 1300 * t, 1.5), t -> Math.sin(Math.PI * t / 0.6));
        double[] all = GenerateSounds.buf(len + 0.75);
        GenerateSounds.mix(all, o, 0, 1);
        GenerateSounds.mix(all, gasp, len + 0.08, 0.7);
        GenerateSounds.save(dir, "scream" + n, GenerateSounds.inRoom(GenerateSounds.lowpass(all, 5200), 0.5, 0.7), 0.8);
    }

    /** Yutulduktan sonra: çığlık titreyerek notasını bulur ve uzaktaki korodan bir ses ona katılır. */
    private static void joined(String dir) throws IOException {
        double[] o = GenerateSounds.buf(7.5);
        double[] v = voice(5.2, Range.ALTO,
                t -> 440 * Math.pow(2, (2.6 * Math.exp(-t / 0.55) * Math.cos(t * 7) + 0.28 * GenerateSounds.ramp(t, 1.6, 2.6) * Math.sin(TAU * 5.2 * t)
                        + 0.5 * (1 - GenerateSounds.ramp(t, 0.3, 1.7)) * Math.sin(TAU * 8.5 * t)) / 12),
                t -> (0.35 + 0.65 * GenerateSounds.ramp(t, 0.6, 2.4)) * GenerateSounds.ramp(t, 0, 0.25) * (1 - GenerateSounds.ramp(t, 3.9, 5.2)),
                t -> 0.6 - 0.35 * GenerateSounds.ramp(t, 0.5, 2.2), 0.8, 0.30, 0.10);
        GenerateSounds.mix(o, v, 0.1, 1.0);
        int[] chord = {50, 57, 62, 66};
        for (int i = 0; i < chord.length; i++) {
            double f = GenerateSounds.hz(chord[i]), late = 1.9 + i * 0.28;
            int k = i;
            double[] w = voice(3.6, i < 2 ? Range.TENOR : Range.ALTO, t -> f * (1 + 0.012 * Math.sin(TAU * (4.9 + 0.2 * k) * t)),
                    t -> 0.5 * GenerateSounds.ramp(t, 0, 1.1) * (1 - GenerateSounds.ramp(t, 2.0, 3.6)), t -> 0.35, 0.9, 0.12, 0.02);
            GenerateSounds.mix(o, w, late, 0.55);
        }
        double[] h = hall(o, 4.5, 0.5, 0.03, false), out = new double[o.length];
        double k = GenerateScp469Sounds.rms(o) / rms(h);
        for (int i = 0; i < out.length; i++) out[i] = o[i] * 0.4 + h[i] * k * 0.7;
        even(out);
        for (int i = 0; i < RATE; i++) out[out.length - 1 - i] *= (double) i / RATE;
        GenerateSounds.save(dir, "joined", out, 0.6);
    }

    /** Birbirine sürtünen tüyler: binlerce küçük hışırtı. */
    private static double[] feathers(double seconds, double density, java.util.function.DoubleUnaryOperator amount) {
        double[] o = GenerateSounds.buf(seconds);
        int count = (int) (seconds * density);
        for (int k = 0; k < count; k++) {
            double at = GenerateSounds.range(0, seconds), a = amount.applyAsDouble(at);
            if (GenerateSounds.rnd.nextDouble() > a) continue;
            double d = GenerateSounds.range(0.015, 0.09), f = GenerateSounds.range(1400, 5200);
            GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(d), t -> f * (1 + 0.6 * t / d), 1.3), t -> Math.sin(Math.PI * Math.pow(t / d, 0.6))),
                    at, a * GenerateSounds.range(0.2, 1));
        }
        return o;
    }

    /** Birbirine kilitlenen omur zinciri. */
    private static double[] bones(double seconds, int count, double from, double to) {
        double[] o = GenerateSounds.buf(seconds);
        for (int k = 0; k < count; k++) {
            double t = Math.pow((double) k / count, 0.8), f = GenerateSounds.range(620, 1500);
            GenerateSounds.mix(o, GenerateSounds.hit(0.09, f, 1, 0.012, f * 2.3, 0.6, 0.007, f * 0.4, 0.7, 0.02), from + (to - from) * t + GenerateSounds.range(0, 0.02),
                    GenerateSounds.range(0.25, 0.9));
        }
        return o;
    }

    private static void rustle(String dir, int n) throws IOException {
        double len = 1.1 + 0.35 * n;
        double[] o = feathers(len, 260, t -> Math.pow(Math.sin(Math.PI * t / len), 1.5));
        GenerateSounds.mix(o, bones(len, 4 + n, 0.2, len - 0.3), 0, 0.18);
        GenerateSounds.save(dir, "rustle" + n, GenerateSounds.inRoom(o, 0.5, 0.4), 0.5);
    }

    /** Tüyler deriyi deliyor: gerilen deri, ardından art arda küçük, ıslak çıtlamalar. */
    private static void quill(String dir, int n) throws IOException {
        Random r = new Random(4690 + n);
        double[] o = GenerateSounds.buf(0.75);
        int count = 5 + n * 2;
        for (int k = 0; k < count; k++) {
            double at = 0.03 + 0.55 * k / count + r.nextDouble() * 0.05, hz = 620 + r.nextDouble() * 1500, loud = 0.35 + 0.65 * r.nextDouble();
            double[] pop = GenerateSounds.hiss(0.05);
            GenerateSounds.Svf f = new GenerateSounds.Svf();
            for (int i = 0; i < pop.length; i++) {
                double t = (double) i / RATE;
                f.run(pop[i], hz * (1 + 1.4 * Math.exp(-t * 260)), 5);
                pop[i] = f.band * Math.exp(-t * 150) * Math.min(1, t * 4000) * 3.0;
            }
            GenerateSounds.mix(o, pop, at, loud);
        }
        double[] skin = GenerateSounds.hiss(0.6);
        GenerateSounds.Svf f = new GenerateSounds.Svf();
        for (int i = 0; i < skin.length; i++) {
            double t = (double) i / RATE;
            f.run(skin[i], 260 + 240 * t, 7);
            skin[i] = f.band * GenerateSounds.bump(t, 0.26, 0.16) * (0.6 + 0.4 * Math.sin(TAU * 34 * t + 3 * Math.sin(TAU * 5 * t)));
        }
        GenerateSounds.mix(o, skin, 0, 0.45);
        GenerateSounds.save(dir, "quill" + n, GenerateSounds.inRoom(o, 0.25, 0.18), 0.5);
    }

    /** Koca bir kanat çırpışı: havanın göğse vuran ağırlığı. */
    private static void flap(String dir, int n) throws IOException {
        double[] o = GenerateSounds.buf(1.7);
        double[] air = GenerateSounds.hiss(1.3);
        GenerateSounds.Svf f = new GenerateSounds.Svf();
        for (int i = 0; i < air.length; i++) {
            double t = (double) i / RATE;
            f.run(air[i], 140 + 900 * GenerateSounds.bump(t, 0.34, 0.16), 0.9);
            air[i] = f.low * (GenerateSounds.bump(t, 0.34, 0.15) + 0.35 * GenerateSounds.bump(t, 0.75, 0.22));
        }
        GenerateSounds.mix(o, air, 0, 3.0);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            ph += (58 - 20 * GenerateSounds.ramp(t, 0.3, 0.8) + n * 3) / RATE;
            o[i] += Math.sin(TAU * ph) * 1.1 * GenerateSounds.bump(t, 0.40, 0.17);
        }
        GenerateSounds.mix(o, feathers(1.2, 320, t -> GenerateSounds.bump(t, 0.42, 0.25)), 0.05, 0.35);
        GenerateSounds.save(dir, "flap" + n, GenerateSounds.inRoom(o, 0.7, 1.0), 0.95);
    }

    /** Ayağa kalkarken: çözülen kanatlar, kilitlenen omurlar, altta büyüyen bir uğultu. */
    private static void unfold(String dir) throws IOException {
        double len = 5.2;
        double[] o = feathers(len, 420, t -> 0.25 + 0.75 * GenerateSounds.ramp(t, 0, 3.8) * (1 - GenerateSounds.ramp(t, 4.6, 5.2)));
        GenerateSounds.mix(o, bones(len, 46, 0.3, 4.6), 0, 0.55);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            ph += (31 + 14 * t / len) / RATE;
            o[i] += (Math.sin(TAU * ph) + 0.4 * Math.sin(TAU * ph * 2.01)) * 0.7 * GenerateSounds.ramp(t, 0.5, 4.2) * (1 - GenerateSounds.ramp(t, 4.7, 5.2));
        }
        GenerateSounds.save(dir, "unfold", GenerateSounds.inRoom(o, 1.2, 1.4), 0.9);
    }

    /** Havayı yaran tek tüy. */
    private static void strike(String dir) throws IOException {
        double[] o = GenerateSounds.buf(0.6), air = GenerateSounds.hiss(0.5);
        GenerateSounds.Svf f = new GenerateSounds.Svf();
        for (int i = 0; i < air.length; i++) {
            double t = (double) i / RATE;
            f.run(air[i], 5200 - 6800 * t, 5);
            air[i] = f.band * GenerateSounds.ramp(t, 0, 0.05) * Math.exp(-t / 0.16);
        }
        GenerateSounds.mix(o, air, 0, 1);
        GenerateSounds.save(dir, "strike", GenerateSounds.inRoom(o, 0.3, 0.3), 0.7);
    }

    /** Deriyi delen uç: kısa, tok, ıslak. */
    private static void pierce(String dir, int n) throws IOException {
        double[] o = GenerateSounds.buf(0.5);
        GenerateSounds.mix(o, GenerateSounds.hit(0.3, 92 + 12 * n, 1.4, 0.05, 210, 0.7, 0.025, 1900, 0.35, 0.006), 0, 1);
        double[] wet = GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(0.22), t -> 1500 - 4200 * t, 2.2), t -> Math.exp(-t / 0.045));
        GenerateSounds.mix(o, wet, 0.012, 1.3);
        GenerateSounds.save(dir, "pierce" + n, o, 0.85);
    }

    /** Üstüne kapanan kanatlar: hışırtı giderek boğulur ve biter. */
    private static void wrap(String dir) throws IOException {
        double len = 2.6;
        double[] o = feathers(len, 520, t -> GenerateSounds.ramp(t, 0, 0.7) * (1 - GenerateSounds.ramp(t, 1.8, len)));
        GenerateSounds.mix(o, bones(len, 18, 0.5, 2.1), 0, 0.5);
        GenerateSounds.Svf f = new GenerateSounds.Svf();
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            f.run(o[i], 6500 * Math.pow(0.05, GenerateSounds.ramp(t, 0.8, 2.3)), 0.8);
            o[i] = f.low;
        }
        GenerateSounds.save(dir, "wrap", o, 0.8);
    }

    /** Gökten düşen tonlarca ağırlık: yer sarsılır, dallar kırılır, toprak yağar. */
    private static void crash(String dir) throws IOException {
        double[] o = GenerateSounds.buf(4.2);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            ph += (34 + 60 * Math.exp(-t / 0.09)) / RATE;
            o[i] += Math.sin(TAU * ph) * 1.6 * Math.exp(-t / 0.75) * Math.min(1, t * 400);
        }
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.lowpass(GenerateSounds.hiss(2.6), 700), t -> Math.exp(-t / 0.45)), 0, 2.4);
        for (int k = 0; k < 22; k++) {
            double f = GenerateSounds.range(240, 900);
            GenerateSounds.mix(o, GenerateSounds.hit(0.2, f, 1, 0.03, f * 1.7, 0.7, 0.02, f * 3.1, 0.4, 0.01), 0.05 + Math.pow(GenerateSounds.rnd.nextDouble(), 2) * 1.6,
                    GenerateSounds.range(0.15, 0.7));
        }
        for (int k = 0; k < 130; k++) {
            GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(0.03), t -> 1800, 1.0), t -> Math.exp(-t / 0.008)),
                    0.5 + Math.pow(GenerateSounds.rnd.nextDouble(), 1.4) * 2.9, GenerateSounds.range(0.05, 0.3));
        }
        for (int i = 0; i < o.length; i++) o[i] = Math.tanh(o[i] * 1.2);
        GenerateSounds.save(dir, "crash", GenerateSounds.inRoom(o, 1.0, 2.0), 0.97);
    }

    /** Tavanı yırtan kanatlar. */
    private static void tear(String dir, int n) throws IOException {
        double len = 1.5;
        double[] o = GenerateSounds.buf(len);
        for (int k = 0; k < 60; k++) {
            double at = Math.pow(GenerateSounds.rnd.nextDouble(), 1.2) * (len - 0.3), f = GenerateSounds.range(120, 620);
            GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.lowpass(GenerateSounds.hiss(0.16), f * 4), t -> Math.exp(-t / 0.03)), at, GenerateSounds.range(0.3, 1.0));
            GenerateSounds.mix(o, GenerateSounds.hit(0.14, f, 1, 0.03, f * 1.6, 0.5, 0.02), at, GenerateSounds.range(0.2, 0.6));
        }
        GenerateSounds.mix(o, GenerateSounds.groan(1.2, 110 + 20 * n, 0.5), 0.1, 0.5);
        GenerateSounds.save(dir, "tear" + n, GenerateSounds.inRoom(o, 0.9, 0.9), 0.92);
    }

    /** Doruk: ortalık aydınlanırken kanatların arasından boşalan sıcak soluk. */
    private static void surge(String dir) throws IOException {
        double len = 3.4;
        double[] o = GenerateSounds.hiss(len);
        GenerateSounds.Svf f = new GenerateSounds.Svf();
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            f.run(o[i], 300 + 1500 * GenerateSounds.ramp(t, 0, 2.4), 0.8);
            o[i] = f.band * GenerateSounds.ramp(t, 0, 2.2) * (1 - GenerateSounds.ramp(t, 2.5, len));
        }
        GenerateSounds.mix(o, feathers(len, 240, t -> GenerateSounds.ramp(t, 0.4, 2.4) * (1 - GenerateSounds.ramp(t, 2.7, len))), 0, 0.5);
        GenerateSounds.save(dir, "surge", GenerateSounds.inRoom(o, 1.4, 1.4), 0.6);
    }

    /** Dili sökülüp keçeye sarılmış çan: tok bir vuruş, içinde ancak bir gölgesi kalmış tınlama. */
    private static void muffledBell(String dir, int n) throws IOException {
        double[] o = GenerateSounds.buf(0.9);
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.lowpass(GenerateSounds.hiss(0.12), 500), t -> Math.exp(-t / 0.025)), 0, 1.6);
        GenerateSounds.mix(o, GenerateSounds.hit(0.8, 174 + 4 * n, 0.8, 0.10, 349, 0.4, 0.09, 415, 0.25, 0.07, 698, 0.14, 0.05), 0.004, 1);
        GenerateSounds.save(dir, "muffled_bell" + n, GenerateSounds.lowpass(o, 900), 0.7);
    }
}
