import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * SCP-990'ın sesleri. Yapı taşları GenerateSounds'tan gelir.
 * <pre>
 *   javac -encoding UTF-8 -d build/tools tools/OggWriter.java tools/GenerateSounds.java tools/Scp990Shade.java tools/GenerateScp990Sounds.java
 *   java -cp build/tools GenerateScp990Sounds ambience src/main/resources/assets/scpkorku/sounds/scp990
 * </pre>
 * Konuşmayı {@code tools/make_scp990_voice.py} hazırlar: hangi satırın {@code scp990_recording.wav} kaydının hangi
 * parçalarından kurulacağını yazar, burada kesilip birleştirilir ({@code voice <kayıt> <plan> <ogg klasörü> <süre dosyası>}).
 */
public final class GenerateScp990Sounds {
    static final int RATE = GenerateSounds.RATE;
    static final double TAU = GenerateSounds.TAU;
    /** Konuşmadan önceki ve sonraki pay (sn): nefesi duyulur. */
    static final double LEAD = 0.15;
    static final double TAIL = 0.7;
    /** Kayıtta yan yana durmayan iki kelimenin arasındaki soluk (sn); olmazsa biri ötekinin içine giriyor. */
    static final double WORD = 0.14;

    public static void main(String[] args) throws IOException {
        if (args[0].equals("voice")) {
            voices(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]), Path.of(args[4]));
            return;
        }
        String dir = args[1];
        Files.createDirectories(Path.of(dir));
        GenerateSounds.rnd = new Random(990);
        overlook(dir);
        fall(dir);
        blink(dir);
        siren(dir);
        blast(dir);
        alarm(dir);
        swap(dir);
    }

    // ------------------------------------------------------------------ konuşma

    /** Plan satırı: {@code ad<TAB>say<TAB>başı-sonu başı-sonu ...} ya da {@code ad<TAB>shade<TAB>okunmuş .wav} (karaltı söyler). */
    static void voices(Path recording, Path plan, Path out, Path timing) throws IOException {
        double[] tape = resample(read(recording));
        Files.createDirectories(out);
        List<String[]> rows = Files.readAllLines(plan, StandardCharsets.UTF_8).stream().map(row -> row.split("\t")).toList();
        List<double[]> spoken = new ArrayList<>();
        for (String[] at : rows) if (at[1].equals("shade")) spoken.add(resample(read(Path.of(at[2]))));
        Iterator<double[]> shade = Scp990Shade.voice(spoken, tape).iterator();
        List<double[]> lines = rows.stream().map(at -> at[1].equals("say") ? splice(tape, at[2]) : shade.next()).toList();
        // Her satır birbirinden bağımsız: hepsi aynı anda yazılır.
        List<String> times = IntStream.range(0, rows.size()).parallel().mapToObj(i -> {
            String name = rows.get(i)[0];
            boolean say = rows.get(i)[1].equals("say");
            double[] dry = lines.get(i), done = close(dry, say ? 0.05 : 0.06);
            try {
                if (say) GenerateSounds.level(0.95, done);
                else loud(SHADE_LOUD, done);
                OggWriter.write(out.resolve(name.replace('.', '_') + ".ogg"), new double[][]{done}, 1024, 14, false);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            // Süre: yankının kuyruğu sayılmaz; kısa sözün altyazısı da okunacak kadar kalır. Zarf: 2 tick'te bir ağzın açıklığı (0-9).
            int ticks = Math.max(44, (int) Math.ceil((LEAD + (double) dry.length / RATE) * 20));
            return "  \"" + name + "\": {\"ticks\": " + ticks + (say ? "" : ", \"shade\": true") + ", \"mouth\": \"" + mouth(dry) + "\"}";
        }).toList();
        Files.writeString(timing, "{\n" + String.join(",\n", times) + "\n}\n", StandardCharsets.UTF_8);
    }

    /** Karaltının konuşurkenki ortalama yüksekliği: 990'ın kayıttaki sözleriyle aynı duyulsun. */
    private static final double SHADE_LOUD = 0.26;

    /** Konuşulan yerlerdeki yüksekliği verilen değere getirir, tepeleri yumuşakça keser. */
    static void loud(double goal, double[] x) {
        double unit = goal / talking(x);
        for (int i = 0; i < x.length; i++) {
            double v = Math.abs(x[i] * unit);
            x[i] = Math.signum(x[i]) * (v < 0.7 ? v : 0.7 + 0.25 * Math.tanh((v - 0.7) / 0.25));
        }
    }

    /** Sessizlikler sayılmadan ortalama yükseklik. */
    static double talking(double[] x) {
        int win = RATE / 20, used = 0;
        double[] e = new double[x.length / win];
        double top = 0, sum = 0;
        for (int i = 0; i < e.length; i++) {
            for (int k = 0; k < win; k++) e[i] += x[i * win + k] * x[i * win + k];
            top = Math.max(top, e[i]);
        }
        for (double v : e) {
            if (v > top * 0.03) {
                sum += v;
                used += win;
            }
        }
        return Math.sqrt(sum / used + 1e-12);
    }

    /** Kesim yerini yakındaki en sessiz ana kaydırır ki kelime ortasından bölünmesin. */
    private static int hush(double[] x, double at, double reach) {
        int win = RATE / 125, best = (int) (at * RATE);
        double least = Double.MAX_VALUE;
        for (int c = (int) ((at - reach) * RATE); c <= (at + reach) * RATE; c += win / 4) {
            if (c < win || c + win >= x.length) continue;
            double e = 0;
            for (int i = c - win; i < c + win; i++) e += x[i] * x[i];
            if (e < least) {
                least = e;
                best = c;
            }
        }
        return best;
    }

    /** Parçaları aralarında kısa bir solukla sıralar; konuşmanın ortasından kesilen kelimenin sonu yumuşakça söner, bağırarak söylenmiş parça ötekilerin arasında sırıtmasın diye yaklaştırılır. */
    static double[] join(List<double[]> parts, double[] gaps) {
        double mean = 0;
        for (double[] p : parts) mean += Math.log(rms(p)) / parts.size();
        int in = RATE / 90, out = RATE / 18, n = 0;
        for (int i = 0; i < parts.size(); i++) n += parts.get(i).length + (int) (gaps[i] * RATE);
        double[] o = new double[n];
        int at = 0;
        for (int i = 0; i < parts.size(); i++) {
            double[] p = parts.get(i);
            double g = Math.pow(Math.exp(mean) / rms(p), 0.7);
            at += (int) (gaps[i] * RATE);
            for (int k = 0; k < p.length; k++) {
                double w = Math.min(1, Math.min(k / (double) in, (p.length - 1 - k) / (double) out));
                o[at + k] += p[k] * g * Math.sin(Math.PI / 2 * w);
            }
            at += p.length;
        }
        return Arrays.copyOf(o, at);
    }

    /** Kendi sözü ya da kelimelerinden kurulan yeni söz. {@code _0.4} aralarındaki sessizliği belirler, yoksa {@link #WORD}. */
    static double[] splice(double[] tape, String spans) {
        List<double[]> parts = new ArrayList<>();
        List<Double> gaps = new ArrayList<>();
        double gap = 0;
        for (String span : spans.split(" ")) {
            if (span.startsWith("_")) {
                gap = Double.parseDouble(span.substring(1));
                continue;
            }
            String[] at = span.split("-");
            parts.add(Arrays.copyOfRange(tape, hush(tape, Double.parseDouble(at[0]), 0.045), hush(tape, Double.parseDouble(at[1]), 0.045)));
            gaps.add(gap);
            gap = WORD;
        }
        return join(parts, gaps.stream().mapToDouble(d -> d).toArray());
    }

    private static double rms(double[] x) {
        double s = 1e-12;
        for (double v : x) s += v * v;
        return Math.sqrt(s / x.length);
    }

    /** Baştaki ve sondaki pay ile yankı. Ses kulağın dibinde kalsın diye yankı çok ince. */
    static double[] close(double[] v, double echo) {
        int lead = (int) (LEAD * RATE), n = lead + v.length + (int) (TAIL * RATE);
        double[] o = new double[n];
        double unit = 0.17 / rms(v);
        for (int i = 0; i < v.length; i++) o[lead + i] = v[i] *= unit;
        double[] wet = GenerateSounds.reverb(GenerateSounds.highpass(o, 200), 0.78, 0.55, 0.03)[0];
        for (int i = 0; i < n; i++) o[i] += wet[i] * echo;
        int fade = (int) (0.4 * RATE);
        for (int i = 0; i < fade; i++) o[n - 1 - i] *= (double) i / fade;
        return o;
    }

    /** İlk öğesi örnekleme hızı olan kaydı {@link #RATE}'e çevirir. */
    static double[] resample(double[] raw) {
        double step = raw[0] / RATE;
        double[] o = new double[(int) ((raw.length - 4) / step)];
        for (int i = 0; i < o.length; i++) {
            double p = 2 + i * step;
            int k = (int) p;
            double f = p - k, a = raw[k - 1], b = raw[k], c = raw[k + 1], d = raw[Math.min(raw.length - 1, k + 2)];
            o[i] = b + 0.5 * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)));
        }
        return o;
    }

    /** 16 bit tek kanallı .wav, 44100'e çevrilmeden. İlk öğe örnekleme hızıdır. */
    static double[] read(Path wav) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(wav)).order(ByteOrder.LITTLE_ENDIAN);
        int rate = b.getInt(24), at = 12;
        while (b.getInt(at) != 0x61746164) at += 8 + b.getInt(at + 4);
        int n = Math.min(b.getInt(at + 4), b.capacity() - at - 8) / 2;
        double[] x = new double[n + 1];
        x[0] = rate;
        for (int i = 0; i < n; i++) x[i + 1] = b.getShort(at + 8 + i * 2) / 32768.0;
        return x;
    }

    private static String mouth(double[] dry) {
        int hop = RATE / 10;
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < dry.length; i += hop) {
            double sum = 0;
            int m = Math.min(hop, dry.length - i);
            for (int k = 0; k < m; k++) sum += dry[i + k] * dry[i + k];
            s.append((char) ('0' + (int) Math.min(9, Math.sqrt(sum / m) * 34)));
        }
        return s.toString();
    }

    // ------------------------------------------------------------------ tepe

    private static void around(double[] loop, double[] sound, double at, double gain) {
        int from = (int) (at * RATE);
        for (int i = 0; i < sound.length; i++) loop[(from + i) % loop.length] += sound[i] * gain;
    }

    /** Tepedeki akşam: rüzgâr, aşağıda uğuldayan şehir, uzakta bir köpek; altında yanlış duran pes bir ton. Kusursuz döner. */
    static void overlook(String dir) throws IOException {
        int n = 28 * 43 * 1024;
        double len = (double) n / RATE, base = 1 / len;
        double[] o = new double[n];
        for (double[] tone : new double[][]{{41, 0.30, 1}, {43.6, 0.24, 2}, {61.4, 0.13, 3}, {92.3, 0.06, 1}, {184.9, 0.018, 2}, {195.6, 0.016, 3}}) {
            double cycles = Math.round(tone[0] / base), ph = GenerateSounds.range(0, TAU);
            for (int i = 0; i < n; i++) {
                double t = (double) i / n;
                o[i] += tone[1] * (0.6 + 0.4 * Math.sin(TAU * tone[2] * t + ph)) * Math.sin(TAU * cycles * t + ph);
            }
        }
        // Rüzgâr ve şehir: döngü payı kadar fazla üretilip başlangıca karıştırılır.
        double seam = 4;
        double[] wind = GenerateSounds.band(GenerateSounds.hiss(len + seam), t -> 380 + 170 * Math.sin(TAU * 0.071 * t) + 90 * Math.sin(TAU * 0.19 * t + 1), 2.2);
        double[] city = GenerateSounds.lowpass(GenerateSounds.lowpass(GenerateSounds.hiss(len + seam), 150), 220);
        double[] leaves = GenerateSounds.band(GenerateSounds.hiss(len + seam), t -> 3300, 0.9);
        int m = (int) (seam * RATE);
        for (int i = 0; i < n + m; i++) {
            if (i >= wind.length) break;
            double t = (double) i / RATE, gust = 0.5 + 0.5 * Math.sin(TAU * 0.083 * t) * Math.sin(TAU * 0.031 * t + 2);
            double v = wind[i] * (0.16 + 0.30 * gust) + city[i] * 1.1 + leaves[i] * 0.045 * Math.pow(gust, 3);
            if (i < m) v *= Math.sin(Math.PI / 2 * i / m);
            if (i >= n) v *= Math.cos(Math.PI / 2 * (i - n) / m);
            o[i % n] += v;
        }
        for (double[] dog : new double[][]{{5.2, 1}, {5.75, 0.8}, {18.4, 0.7}, {19.1, 0.5}}) {
            double[] b = GenerateSounds.buf(0.16);
            double ph = 0;
            for (int i = 0; i < b.length; i++) {
                double p = (double) i / b.length;
                ph += (420 + 160 * Math.sin(Math.PI * p)) / RATE;
                b[i] = ((ph % 1) * 2 - 1) * Math.pow(Math.sin(Math.PI * p), 0.7);
            }
            around(o, GenerateSounds.inRoom(GenerateSounds.lowpass(GenerateSounds.band(b, t -> 700, 1.2), 1100), 5.0, 2.0), dog[0], 0.05 * dog[1]);
        }
        // Eski sokak lambasının vızıltısı ve ara sıra gıcırdayan salıncak zinciri
        for (double at : new double[]{10.4, 12.3, 23.6}) {
            around(o, GenerateSounds.inRoom(GenerateSounds.lowpass(GenerateSounds.groan(1.3, 640, at > 12 ? -0.25 : 0.25), 1700), 2.6, 2.0), at, 0.035);
        }
        GenerateSounds.level(0.62, o);
        OggWriter.write(Path.of(dir, "overlook.ogg"), new double[][]{o}, 2048, 12, true);
        System.out.printf("overlook %.2f sn (döngü)%n", len);
    }

    /** Uykuya düşüş: içeri çekilen, pesleşen nefes; sonunda her şey bir anda kesilir. */
    static void fall(String dir) throws IOException {
        double len = 2.6;
        double[] o = GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(len), t -> 1500 * Math.exp(-t * 0.95) + 120, 1.6), t -> 1.8 * Math.pow(t / len, 2.2));
        double ph = 0, ph2 = 0;
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE, k = Math.pow(t / len, 2);
            ph += (118 * Math.exp(-t * 0.42)) / RATE;
            ph2 += (123.5 * Math.exp(-t * 0.40)) / RATE;
            o[i] += (Math.sin(TAU * ph) + 0.8 * Math.sin(TAU * ph2)) * 0.8 * k;
        }
        int cut = RATE / 90;
        for (int i = 0; i < cut; i++) o[o.length - 1 - i] *= (double) i / cut;
        GenerateSounds.save(dir, "fall", GenerateSounds.inRoom(o, 1.1, 1.6), 0.8);
    }

    /** Göz kırpması: dünya bir an yok olur, her şey yerinden oynamış olarak geri gelir. */
    static void blink(String dir) throws IOException {
        double[] o = GenerateSounds.buf(0.9);
        double[] suck = GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(0.22), t -> 900 + 5200 * t, 1.2), t -> 1.5 * Math.pow(t / 0.22, 3));
        GenerateSounds.mix(o, suck, 0, 1);
        GenerateSounds.mix(o, GenerateSounds.hit(0.65, 39, 2.6, 0.22, 58, 1.7, 0.16, 97, 0.7, 0.09), 0.215, 1);
        GenerateSounds.save(dir, "blink", GenerateSounds.inRoom(o, 1.4, 1.2), 0.85);
    }

    /** Vadiden yükselen hava saldırısı sirenleri: yakındaki ve uzaktaki, birbirinden biraz akortsuz. */
    static void siren(String dir) throws IOException {
        double len = 24;
        double[] send = GenerateSounds.buf(len);
        for (double[] s : new double[][]{{0, 1.00, 0.0, 9.0}, {1.6, 0.55, 0.055, 9.9}, {3.1, 0.35, -0.045, 8.4}}) {
            double ph = 0;
            double[] one = new double[send.length];
            for (int i = (int) (s[0] * RATE); i < one.length; i++) {
                double t = (double) i / RATE - s[0], c = (t % s[3]) / s[3];
                double up = c < 0.45 ? 1 - Math.pow(1 - c / 0.45, 2.4) : Math.pow(1 - (c - 0.45) / 0.55, 1.5);
                ph += (150 + 300 * up) * (1 + s[2]) / RATE;
                ph -= Math.floor(ph);
                one[i] = ((ph < 0.5 ? 1 : -1) * 0.5 + Math.sin(TAU * ph)) * Math.pow(up, 0.5) * s[1];
            }
            GenerateSounds.mix(send, one, 0, 1);
        }
        send = GenerateSounds.shape(GenerateSounds.lowpass(GenerateSounds.band(send, t -> 560, 0.9), 1000),
                t -> GenerateSounds.ramp(t, 0, 2.5) * (1 - GenerateSounds.ramp(t, len - 4, len - 0.5)));
        double[] wet = GenerateSounds.reverb(send, 0.90, 0.45, 0.09)[0];
        for (int i = 0; i < wet.length; i++) wet[i] = wet[i] * 1.3 + send[i] * 0.35;
        GenerateSounds.save(dir, "siren", wet, 0.6);
    }

    /** Parlama sessizdir: yalnız kulak çınlaması. Ses 4,3 saniye sonra, sarsıntı dalgasıyla gelir. */
    static void blast(String dir) throws IOException {
        double len = 5.6, hit = 4.3;
        double[] o = GenerateSounds.buf(len);
        double[] thump = GenerateSounds.hit(0.8, 31, 1.4, 0.35, 47, 0.8, 0.25);
        GenerateSounds.mix(o, thump, 0, 0.22);
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            double ring = GenerateSounds.ramp(t, 0.02, 0.5) * (1 - GenerateSounds.ramp(t, hit - 0.7, hit));
            o[i] += ring * (0.075 * Math.sin(TAU * 5230 * t) + 0.04 * Math.sin(TAU * 5304 * t));
            o[i] += 0.5 * Math.pow(Math.min(1, t / hit), 5) * Math.sin(TAU * (27 + 7 * t) * t);
        }
        double[] roar = GenerateSounds.lowpass(GenerateSounds.hiss(len - hit), 1500), low = GenerateSounds.lowpass(GenerateSounds.hiss(len - hit), 120);
        for (int i = 0; i < roar.length; i++) {
            double t = (double) i / RATE;
            roar[i] = Math.tanh((roar[i] * 5 + low[i] * 16 + 1.2 * Math.sin(TAU * 34 * t)) * Math.min(1, t * 60)) * (1 - 0.2 * t);
        }
        GenerateSounds.mix(o, roar, hit, 1.0);
        int cut = RATE / 200;
        for (int i = 0; i < cut; i++) o[o.length - 1 - i] *= (double) i / cut;
        GenerateSounds.save(dir, "blast", o, 0.9);
    }

    /** Başucundaki kurmalı çalar saat: iki zil, aralarında tokmak. Üstüne vurulunca susar. */
    static void alarm(String dir) throws IOException {
        double ring = 2.3;
        double[] o = GenerateSounds.buf(ring + 0.7);
        int k = 0;
        for (double t = 0; t < ring; t += 0.0385 + GenerateSounds.range(-0.0015, 0.0015), k++) {
            double f = k % 2 == 0 ? 1 : 1.12;
            GenerateSounds.mix(o, GenerateSounds.hit(0.30, 1890 * f, 0.7, 0.10, 3120 * f, 0.55, 0.07, 4710 * f, 0.4, 0.05, 6350 * f, 0.22, 0.03),
                    t, GenerateSounds.range(0.8, 1.0) * Math.min(1, 0.4 + t * 3));
        }
        GenerateSounds.mix(o, GenerateSounds.hit(0.4, 170, 1.4, 0.03, 410, 0.9, 0.02, 1890, 0.5, 0.05), ring, 2.6);
        GenerateSounds.save(dir, "alarm", GenerateSounds.inRoom(o, 0.25, 0.5), 0.75);
    }

    /** 990 ile karaltı yer değiştirirken: bozuk bir yayın gibi cızırdar, altta içe çekilen pes bir ton. */
    static void swap(String dir) throws IOException {
        double len = 0.95;
        double[] o = GenerateSounds.buf(len + 0.3), hiss = GenerateSounds.hiss(len), hum = GenerateSounds.band(hiss.clone(), t -> 900, 1.4);
        double gate = 0, ph = 0, ph2 = 0;
        int next = 0;
        for (int i = 0; i < hiss.length; i++) {
            double t = (double) i / RATE, k = Math.pow(Math.sin(Math.PI * Math.min(1, t / len)), 0.8);
            if (i >= next) {
                gate = gate > 0.5 ? 0 : GenerateSounds.range(0.55, 1.0);
                next = i + (int) (GenerateSounds.range(0.012, 0.075) * RATE);
            }
            ph += (74 - 38 * t / len) / RATE;
            ph2 += (78.5 - 41 * t / len) / RATE;
            o[i] += (hiss[i] * 0.10 + hum[i] * 0.55) * gate * k + (Math.sin(TAU * ph) + 0.8 * Math.sin(TAU * ph2)) * 0.42 * k;
        }
        GenerateSounds.mix(o, GenerateSounds.hit(0.5, 43, 2.2, 0.16, 71, 1.2, 0.10), 0.62, 0.8);
        GenerateSounds.save(dir, "swap", GenerateSounds.inRoom(GenerateSounds.lowpass(o, 4200), 0.7, 0.8), 0.7);
    }
}
