import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;

/**
 * SCP-1861'in seslerini hesaplayarak üretir; hazır kayıt kullanılmaz. Yapı taşları GenerateSounds'tan gelir.
 * Kullanım (scp-korku klasöründe):
 *   javac -d build/tools tools/OggWriter.java tools/GenerateSounds.java tools/GenerateScp1861Sounds.java
 *   java -cp build/tools GenerateScp1861Sounds src/main/resources/assets/scpkorku/sounds/scp1861
 */
public final class GenerateScp1861Sounds extends Sounds1861Base {
    public static void main(String[] args) throws IOException {
        String dir = args[0];
        java.nio.file.Files.createDirectories(Path.of(dir));
        GenerateSounds.rnd = new Random(1861);
        horn(dir);
        churn(dir);
        GenerateSounds.save(dir, "groan1", GenerateSounds.inRoom(hull(5.5, 96, -0.7), 2.0, 1.5), 0.8);
        GenerateSounds.save(dir, "groan2", GenerateSounds.inRoom(hull(4.2, 137, 0.35), 2.0, 1.5), 0.75);
        hatch(dir);
        for (int i = 1; i <= 3; i++) breath(dir, i);
        for (int i = 1; i <= 5; i++) speak(dir, i);
        for (int i = 1; i <= 3; i++) cry(dir, i);
        for (int i = 1; i <= 2; i++) {
            double k = GenerateSounds.range(0.92, 1.08);
            GenerateSounds.save(dir, "clang" + i, GenerateSounds.inRoom(GenerateSounds.hit(0.9, 212 * k, 0.9, 0.10, 540 * k, 0.9, 0.22,
                    1130 * k, 0.6, 0.16, 1890 * k, 0.45, 0.10, 3120 * k, 0.25, 0.05), 0.6, 0.3), 0.8);
        }
        for (int i = 1; i <= 2; i++) knock(dir, i);
        scratch(dir);
        ambience(dir);
        slam(dir);
        bell(dir);
        spark(dir);
        inside(dir);
        for (int i = 1; i <= 3; i++) whisper(dir, i);
        dissolve(dir);
        depths(dir);
        spill(dir);
        for (int i = 1; i <= 3; i++) tooth(dir, i);
        for (int i = 1; i <= 2; i++) eye(dir, i);
    }
}

/** Seslerin kendisi. */
class Sounds1861Base {
    static final double TAU = GenerateSounds.TAU;
    static final int RATE = GenerateSounds.RATE;

    /** Sisin içinden gelen gemi düdüğü: iki pes ses birbirine sürtünür, sonunda çöker. */
    static void horn(String dir) throws IOException {
        double[] raw = GenerateSounds.buf(6.5);
        double[] freq = {73.4, 77.8, 110.6};
        double[] gain = {1.0, 0.8, 0.45};
        for (int v = 0; v < freq.length; v++) {
            double ph = 0;
            for (int i = 0; i < raw.length; i++) {
                double t = (double) i / RATE;
                double sag = 1 - 0.07 * GenerateSounds.ramp(t, 4.2, 5.6) + 0.004 * Math.sin(TAU * 5.3 * t);
                ph += freq[v] * sag / RATE;
                ph -= Math.floor(ph);
                raw[i] += gain[v] * (2 * ph - 1 + 0.5 * Math.sin(TAU * ph * 2));
            }
        }
        double[] o = GenerateSounds.lowpass(GenerateSounds.lowpass(raw, 620), 1100);
        o = GenerateSounds.shape(o, t -> GenerateSounds.ramp(t, 0, 0.5) * (1 - GenerateSounds.ramp(t, 4.6, 5.8)) * (0.9 + 0.1 * Math.sin(TAU * 11 * t)));
        GenerateSounds.save(dir, "horn", GenerateSounds.inRoom(o, 2.6, 3.0), 0.9);
    }

    /** Suyun altından koca bir gövde yükseliyor: kabaran su ve iri kabarcıklar. */
    static void churn(String dir) throws IOException {
        double[] rush = GenerateSounds.lowpass(GenerateSounds.hiss(3.6), 900);
        double[] o = GenerateSounds.shape(rush, t -> 1.6 * Math.sin(Math.PI * t / 3.6) * (0.75 + 0.25 * Math.sin(TAU * 1.7 * t)));
        for (int k = 0; k < 46; k++) {
            double f = GenerateSounds.range(90, 420), len = GenerateSounds.range(0.05, 0.14);
            double[] b = GenerateSounds.buf(len);
            double ph = 0;
            for (int i = 0; i < b.length; i++) {
                double p = (double) i / b.length;
                ph += f * (1 + 0.9 * p) / RATE;
                b[i] = Math.sin(TAU * ph) * Math.sin(Math.PI * p) * (1 - p * 0.4);
            }
            GenerateSounds.mix(o, b, GenerateSounds.range(0.1, 3.2), GenerateSounds.range(0.15, 0.5));
        }
        GenerateSounds.save(dir, "churn", o, 0.8);
    }

    /** Basınç altında inleyen gövde. */
    static double[] hull(double seconds, double freq, double slide) {
        double[] o = GenerateSounds.groan(seconds, freq, slide);
        GenerateSounds.mix(o, GenerateSounds.groan(seconds * 0.6, freq * 1.9, -slide * 0.5), seconds * 0.3, 0.35);
        return o;
    }

    /** Kapağa üç yumruk: kalın demir, içi boş. */
    static void hatch(String dir) throws IOException {
        double[] o = GenerateSounds.buf(2.2);
        for (double t : new double[]{0.02, 0.5, 1.0}) {
            GenerateSounds.mix(o, GenerateSounds.hit(1.1, 64, 1.5, 0.20, 121, 1.1, 0.26, 247, 0.7, 0.30, 493, 0.35, 0.22, 911, 0.2, 0.10),
                    t + GenerateSounds.range(0, 0.03), GenerateSounds.range(0.8, 1));
        }
        GenerateSounds.save(dir, "hatch", GenerateSounds.inRoom(o, 2.2, 1.2), 0.9);
    }

    /** Başlığın içinde nefes: alış tiz ve dar, veriş hırıltılı; arada sıvı fokurdar. */
    static void breath(String dir, int n) throws IOException {
        double in = GenerateSounds.range(0.9, 1.2), out = GenerateSounds.range(1.2, 1.6);
        double[] o = GenerateSounds.buf(in + out + 0.5);
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(in), t -> 900 + 500 * t, 2.2),
                t -> Math.sin(Math.PI * t / in)), 0, 1.6);
        double wet = GenerateSounds.range(13, 19);
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(out), t -> 520 - 120 * t, 1.6),
                t -> Math.sin(Math.PI * Math.pow(t / out, 0.7)) * (0.65 + 0.35 * Math.sin(TAU * wet * t + 2 * Math.sin(TAU * 3 * t)))), in + 0.2, 2.2);
        GenerateSounds.save(dir, "breath" + n, GenerateSounds.inRoom(helmet(o, 1500), 0.8, 0.4), 0.55);
    }

    /** Bakır başlık: üst sesleri keser, kendi tınısını ekler. */
    static double[] helmet(double[] in, double cutoff) {
        double[] o = GenerateSounds.lowpass(GenerateSounds.lowpass(in, cutoff), cutoff * 1.3);
        double[] a = GenerateSounds.band(in, t -> 410, 7), b = GenerateSounds.band(in, t -> 780, 9);
        for (int i = 0; i < o.length; i++) o[i] += a[i] * 0.9 + b[i] * 0.5;
        return o;
    }

    private static final double[][] VOWELS = {{730, 1090}, {530, 1700}, {330, 1950}, {570, 860}, {320, 800}, {480, 1250}};

    /** Ses telleri: freq(t) perdesinde, ağız biçimi verilen sesler arasında kayan ses. */
    static double[] voice(double[] pitch, double[] f1, double[] f2, double[] gain, double rough) {
        int n = pitch.length;
        double[] src = new double[n], o = new double[n];
        double ph = 0, jitter = 0;
        for (int i = 0; i < n; i++) {
            jitter += (GenerateSounds.noise() * rough - jitter) * 0.004;
            ph += pitch[i] * (1 + jitter * 6) / RATE;
            ph -= Math.floor(ph);
            src[i] = (Math.pow(1 - ph, 3) - 0.25 + GenerateSounds.noise() * 0.05) * gain[i];
        }
        GenerateSounds.Svf a = new GenerateSounds.Svf(), b = new GenerateSounds.Svf();
        for (int i = 0; i < n; i++) {
            a.run(src[i], f1[i], 7);
            b.run(src[i], f2[i], 9);
            o[i] = a.band * 0.5 + b.band * 0.25 + src[i] * 0.15;
        }
        return o;
    }

    /** Başlığın içinden boğuk konuşma: sözler seçilmez. */
    static void speak(String dir, int take) throws IOException {
        int syllables = 5 + GenerateSounds.rnd.nextInt(5);
        int n = (int) ((syllables * 0.25 + 0.5) * RATE);
        double[] pitch = new double[n], f1 = new double[n], f2 = new double[n], gain = new double[n];
        double base = GenerateSounds.range(92, 118), p = base, a = 500, b = 1200, g = 0;
        double next = 0.05, end = 0, target = base, power = 1;
        double[] vowel = VOWELS[0];
        int said = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            if (t >= next && said < syllables) {
                said++;
                end = next + GenerateSounds.range(0.11, 0.20);
                next = end + (GenerateSounds.rnd.nextInt(4) == 0 ? GenerateSounds.range(0.12, 0.2) : GenerateSounds.range(0.02, 0.06));
                vowel = VOWELS[GenerateSounds.rnd.nextInt(VOWELS.length)];
                // Cümle sonuna doğru perde düşer.
                target = base * GenerateSounds.range(0.95, 1.28) * (1 - 0.18 * said / syllables);
                power = GenerateSounds.range(0.7, 1);
            }
            p += (target - p) * 0.0006;
            a += (vowel[0] - a) * 0.0010;
            b += (vowel[1] - b) * 0.0010;
            g += ((t < end ? power : 0) - g) * 0.0016;
            pitch[i] = p;
            f1[i] = a;
            f2[i] = b;
            gain[i] = g;
        }
        double[] o = helmet(voice(pitch, f1, f2, gain, 1.0), 1300);
        GenerateSounds.save(dir, "speak" + take, GenerateSounds.inRoom(o, 1.0, 0.45), 0.8);
    }

    /** Yetişkin giysisinin içinden bebek ağlaması. */
    static void cry(String dir, int take) throws IOException {
        int wails = 2 + take % 2;
        double[] o = GenerateSounds.buf(wails * 1.45 + 0.3);
        double at = 0.05;
        for (int w = 0; w < wails; w++) {
            double len = GenerateSounds.range(0.8, 1.1), top = GenerateSounds.range(430, 520);
            int n = (int) (len * RATE);
            double[] pitch = new double[n], f1 = new double[n], f2 = new double[n], gain = new double[n];
            for (int i = 0; i < n; i++) {
                double q = (double) i / n, t = (double) i / RATE;
                pitch[i] = top * (0.78 + 0.3 * Math.sin(Math.PI * Math.pow(q, 0.6)) - 0.12 * q) * (1 + 0.025 * Math.sin(TAU * 6.5 * t));
                f1[i] = 620 + 480 * Math.sin(Math.PI * Math.min(1, q * 1.3));
                f2[i] = 1500 + 400 * Math.sin(Math.PI * q);
                gain[i] = Math.pow(Math.sin(Math.PI * Math.pow(q, 0.55)), 0.7) * (q > 0.75 ? 0.75 + 0.25 * Math.sin(TAU * 15 * t) : 1);
            }
            GenerateSounds.mix(o, voice(pitch, f1, f2, gain, 1.6), at, 1);
            // İç çekiş
            GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(0.28), t -> 1600 + 900 * t, 2),
                    t -> Math.sin(Math.PI * t / 0.28)), at + len + 0.05, 0.5);
            at += len + GenerateSounds.range(0.36, 0.5);
        }
        GenerateSounds.save(dir, "cry" + take, GenerateSounds.inRoom(helmet(o, 2100), 1.0, 0.5), 0.7);
    }

    /** Eldivenli yumruk ahşap kapıda: ağır ağır üç vuruş. */
    static void knock(String dir, int take) throws IOException {
        double[] o = GenerateSounds.buf(2.0);
        double gap = take == 1 ? 0.52 : 0.38, t = 0.02;
        for (int i = 0; i < 3; i++) {
            double k = GenerateSounds.range(0.95, 1.05);
            GenerateSounds.mix(o, GenerateSounds.hit(0.5, 92 * k, 1.3, 0.05, 176 * k, 1.0, 0.045, 318 * k, 0.55, 0.03, 640 * k, 0.25, 0.015), t,
                    GenerateSounds.range(0.75, 1));
            t += gap * GenerateSounds.range(0.95, 1.08);
        }
        GenerateSounds.save(dir, "knock" + take, GenerateSounds.inRoom(o, 0.9, 0.4), 0.9);
    }

    /** Kapıyı tırmalayan eldivenler. */
    static void scratch(String dir) throws IOException {
        double[] o = GenerateSounds.buf(1.9);
        double t = 0.02;
        for (int i = 0; i < 6; i++) {
            double len = GenerateSounds.range(0.16, 0.28), f = GenerateSounds.range(700, 1100), grain = GenerateSounds.range(55, 80);
            GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(len), s -> f + 1400 * s, 1.4),
                    s -> Math.sin(Math.PI * s / len) * (0.5 + 0.5 * Math.abs(Math.sin(TAU * grain * s)))), t, GenerateSounds.range(0.7, 1));
            t += len + GenerateSounds.range(0.01, 0.09);
        }
        GenerateSounds.save(dir, "scratch", o, 0.7);
    }

    /** Yarım ton demir kapak yuvasına oturur, çarkı üç kez döner. */
    static void slam(String dir) throws IOException {
        double[] o = GenerateSounds.buf(3.4);
        GenerateSounds.mix(o, GenerateSounds.groan(0.8, 180, -0.6), 0, 0.5);
        GenerateSounds.mix(o, GenerateSounds.hit(2.2, 41, 1.8, 0.35, 58, 1.6, 0.5, 97, 1.0, 0.45, 211, 0.6, 0.5, 437, 0.35, 0.35, 803, 0.2, 0.2), 0.72, 1.2);
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.lowpass(GenerateSounds.hiss(0.3), 700), t -> Math.exp(-t * 16)), 0.72, 1.4);
        for (int k = 0; k < 3; k++) {
            double at = 1.45 + k * 0.42;
            GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(0.34), t -> 620 + 500 * t, 9),
                    t -> Math.sin(Math.PI * t / 0.34) * (0.6 + 0.4 * Math.sin(TAU * 31 * t))), at, 1.1);
            GenerateSounds.mix(o, GenerateSounds.hit(0.5, 148, 0.5, 0.08, 389, 0.4, 0.09, 911, 0.25, 0.05), at + 0.33, k == 2 ? 0.9 : 0.45);
        }
        GenerateSounds.save(dir, "slam", GenerateSounds.inRoom(o, 2.4, 1.6), 0.95);
    }

    /** Suyun içinden gelen gemi çanı: iki vuruş, tiz tınıları boğulmuş. */
    static void bell(String dir) throws IOException {
        double[] o = GenerateSounds.buf(5.5);
        for (double t : new double[]{0.02, 0.62}) {
            GenerateSounds.mix(o, GenerateSounds.hit(4.6, 196, 0.5, 2.4, 391, 1.0, 1.9, 466, 0.7, 1.5, 587, 0.55, 1.2, 784, 0.4, 0.8, 1046, 0.2, 0.5,
                    393.4, 0.8, 1.9), t, 1);
        }
        GenerateSounds.save(dir, "bell", GenerateSounds.inRoom(GenerateSounds.lowpass(o, 1100), 1.8, 1.5), 0.85);
    }

    /** Suya değen lamba: cızırtı ve pat. */
    static void spark(String dir) throws IOException {
        double[] o = GenerateSounds.buf(0.7);
        GenerateSounds.mix(o, GenerateSounds.zap(0.45, 0.5), 0, 0.8);
        GenerateSounds.mix(o, GenerateSounds.hit(0.3, 1900, 0.5, 0.02, 3300, 0.4, 0.015, 140, 0.8, 0.04), 0.4, 1);
        GenerateSounds.save(dir, "spark", o, 0.7);
    }

    /** Koridorun uğultusu: ağır dönen makine, gövdede gezen inilti, damlayan su. Kusursuz döner. */
    static void inside(String dir) throws IOException {
        int n = 12 * 43 * 1024;
        double[] o = new double[n];
        double base = (double) RATE / n;
        for (double[] tone : new double[][]{{31, 1.0, 3}, {46.5, 0.7, 2}, {62, 0.55, 5}, {93.5, 0.22, 4}, {124, 0.10, 3}}) {
            double cycles = Math.round(tone[0] / base), ph = GenerateSounds.range(0, TAU);
            for (int i = 0; i < n; i++) {
                double t = (double) i / n;
                o[i] += tone[1] * (0.75 + 0.25 * Math.sin(TAU * tone[2] * t + ph)) * Math.sin(TAU * cycles * t + ph);
            }
        }
        // Pistonlar: saniyede yaklaşık bir buçuk vuruş, döngüye tam sığar.
        double beat = (double) n / 18;
        for (int b = 0; b < 18; b++) around(o, GenerateSounds.hit(0.5, 52, 1.0, 0.09, 88, 0.5, 0.07, 170, 0.2, 0.04), (int) (b * beat), b % 2 == 0 ? 0.55 : 0.35);
        // Damlalar, uzaktaki metal sesleri.
        for (int k = 0; k < 9; k++) {
            double f = GenerateSounds.range(900, 1700);
            around(o, GenerateSounds.inRoom(GenerateSounds.hit(0.3, f, 0.5, 0.03, f * 1.6, 0.25, 0.02), 3.0, 0.9), GenerateSounds.rnd.nextInt(n), GenerateSounds.range(0.08, 0.2));
        }
        around(o, GenerateSounds.inRoom(GenerateSounds.groan(4.0, 118, 0.3), 2.0, 2.0), n / 5, 0.35);
        around(o, GenerateSounds.inRoom(GenerateSounds.groan(3.0, 171, -0.5), 2.0, 2.0), n * 2 / 3, 0.25);
        GenerateSounds.level(0.65, o);
        OggWriter.write(Path.of(dir, "inside.ogg"), new double[][]{o}, 2048, 12, true);
        System.out.printf("inside %.2f sn (döngü)%n", (double) n / RATE);
    }

    /** Suyun içinde, ensenin dibinde fısıltı: ağzı olmayan birinin söylemeye çalıştığı sözler. */
    static void whisper(String dir, int take) throws IOException {
        double[] o = GenerateSounds.buf(2.8);
        double t = 0.1;
        for (int k = 0; k < 6 + take; k++) {
            double len = GenerateSounds.range(0.10, 0.26), f1 = GenerateSounds.range(420, 900), f2 = GenerateSounds.range(1300, 2300);
            for (double f : new double[]{f1, f2}) {
                GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(len), u -> f * (1.05 - 0.2 * u), 5),
                        u -> Math.sin(Math.PI * Math.min(1, u / len))), t, f == f1 ? 1.4 : 0.8);
            }
            t += len * GenerateSounds.range(0.7, 1.2) + (k % 3 == 2 ? 0.22 : 0.02);
            if (t > 2.3) break;
        }
        GenerateSounds.save(dir, "whisper" + take, GenerateSounds.inRoom(GenerateSounds.lowpass(o, 2400), 1.6, 0.7), 0.7);
    }

    /** Yükselen bir kabarcık: kısa, perdesi tırmanan ıslak bir "blop". */
    private static double[] bubble(double freq, double len) {
        double[] o = GenerateSounds.buf(len);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE, q = t / len;
            ph += freq * (1 + 0.9 * q * q) / RATE;
            o[i] = Math.sin(TAU * ph) * Math.sin(Math.PI * Math.min(1, q * 8) / 2) * Math.pow(1 - q, 1.7);
        }
        return o;
    }

    /** Beden sıvıya dönerken içeriden duyulan: yoğunlaşan fokurtu, pesleşen bir inilti, seyrelip duran kalp. 8 saniye. */
    static void dissolve(String dir) throws IOException {
        double[] o = GenerateSounds.buf(8.4);
        for (int k = 0; k < 150; k++) {
            double q = Math.pow(GenerateSounds.rnd.nextDouble(), 0.7), big = GenerateSounds.rnd.nextDouble();
            GenerateSounds.mix(o, bubble(GenerateSounds.range(110, 520) * (1.2 - 0.6 * q) * (1.3 - 0.6 * big), GenerateSounds.range(0.05, 0.12) + 0.14 * big * q),
                    q * 7.9, 0.25 + 0.55 * q * big);
        }
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(8.0), t -> 620 - 55 * t, 1.4),
                t -> 0.5 * GenerateSounds.ramp(t, 0.2, 5) * (0.6 + 0.4 * Math.sin(TAU * 7 * t + 3 * Math.sin(TAU * 1.7 * t))) * (1 - GenerateSounds.ramp(t, 7.2, 8.0))), 0, 1.2);
        // Kendi sesin: açılıp kapanamayan bir ağızdan çıkan, aşağı akan inilti.
        int n = (int) (6.6 * RATE);
        double[] pitch = new double[n], f1 = new double[n], f2 = new double[n], gain = new double[n];
        for (int i = 0; i < n; i++) {
            double q = (double) i / n, t = (double) i / RATE;
            pitch[i] = (128 - 76 * q) * (1 + 0.03 * Math.sin(TAU * 4.2 * t));
            f1[i] = 620 - 340 * q;
            f2[i] = 1150 - 420 * q;
            gain[i] = Math.pow(Math.sin(Math.PI * Math.pow(q, 0.6)), 0.8) * (0.45 + 0.55 * Math.abs(Math.sin(TAU * (2.2 + 3.5 * q) * t)));
        }
        GenerateSounds.mix(o, GenerateSounds.lowpass(voice(pitch, f1, f2, gain, 2.2), 1000), 0.5, 0.75);
        double t = 0.2, gap = 0.52;
        while (t < 7.4) {
            GenerateSounds.mix(o, GenerateSounds.hit(0.35, 48, 1.4, 0.09, 72, 0.6, 0.06), t, 1.0);
            GenerateSounds.mix(o, GenerateSounds.hit(0.3, 42, 1.0, 0.08), t + gap * 0.36, 0.8);
            t += gap;
            gap *= 1.17;
        }
        GenerateSounds.save(dir, "dissolve", GenerateSounds.lowpass(o, 2600), 0.9);
    }

    /** Su dünyası: ağır basınç, uzaktan geçen uğultular, tek tük kabarcık ve çok derinde bir çan artığı. Kusursuz döner. */
    static void depths(String dir) throws IOException {
        int n = 20 * 43 * 1024;
        double[] o = new double[n];
        double base = (double) RATE / n;
        for (double[] tone : new double[][]{{27.5, 1.0, 1}, {41.2, 0.75, 2}, {43.6, 0.5, 3}, {61.7, 0.28, 1}, {82.4, 0.14, 2}, {123.5, 0.05, 3}}) {
            double cycles = Math.round(tone[0] / base), ph = GenerateSounds.range(0, TAU);
            for (int i = 0; i < n; i++) {
                double t = (double) i / n;
                o[i] += tone[1] * (0.65 + 0.35 * Math.sin(TAU * tone[2] * t + ph)) * Math.sin(TAU * cycles * t + ph);
            }
        }
        for (double[] far : new double[][]{{5.5, 88, -0.55, 0.06, 0.30}, {6.5, 64, 0.4, 0.38, 0.34}, {5.0, 111, -0.3, 0.71, 0.22}}) {
            around(o, GenerateSounds.inRoom(GenerateSounds.lowpass(GenerateSounds.groan(far[0], far[1], far[2]), 420), 4.0, 3.5), (int) (n * far[3]), far[4]);
        }
        for (int k = 0; k < 10; k++) {
            int at = GenerateSounds.rnd.nextInt(n);
            for (int b = 0; b < 2 + k % 4; b++) {
                around(o, GenerateSounds.inRoom(bubble(GenerateSounds.range(170, 420), GenerateSounds.range(0.06, 0.13)), 1.5, 0.6),
                        at + (int) (b * GenerateSounds.range(0.07, 0.16) * RATE), GenerateSounds.range(0.10, 0.22));
            }
        }
        around(o, GenerateSounds.inRoom(GenerateSounds.lowpass(GenerateSounds.hit(5.0, 98, 0.5, 2.6, 196, 0.5, 2.0, 233, 0.35, 1.6), 380), 5.0, 4.0), n * 11 / 20, 0.16);
        GenerateSounds.level(0.62, o);
        OggWriter.write(Path.of(dir, "depths.ogg"), new double[][]{o}, 2048, 12, true);
        System.out.printf("depths %.2f sn (döngü)%n", (double) n / RATE);
    }

    /** Sonu taşan ses döngünün başına sarar. */
    private static void around(double[] loop, double[] sound, int at, double gain) {
        for (int i = 0; i < sound.length; i++) loop[(at + i) % loop.length] += sound[i] * gain;
    }

    /** Kanlı yağmurun altındaki uğultu: derin, ağır dalgalanan; uzaktan insan sesini andıran bir inilti. Kusursuz döner. */
    static void ambience(String dir) throws IOException {
        int n = 14 * 43 * 1024;
        double[] o = new double[n];
        double base = (double) RATE / n;
        for (double[] tone : new double[][]{{38, 1.0, 1}, {41.5, 0.8, 2}, {57, 0.5, 3}, {61.2, 0.45, 1}, {85.5, 0.2, 2}}) {
            double cycles = Math.round(tone[0] / base), ph = GenerateSounds.range(0, TAU);
            for (int i = 0; i < n; i++) {
                double t = (double) i / n;
                o[i] += tone[1] * (0.7 + 0.3 * Math.sin(TAU * tone[2] * t + ph)) * Math.sin(TAU * cycles * t + ph);
            }
        }
        // Dar bantlarda toplanan yüzlerce ses, uzaktaki bir kalabalığın iniltisi gibi duyulur.
        for (double[] choir : new double[][]{{196, 5, 0.030, 1, 0.1}, {233, 5, 0.026, 1, 0.45}, {311, 7, 0.018, 1, 0.7}, {590, 60, 0.006, 2, 0.3}}) {
            for (int k = 0; k < 40; k++) {
                double cycles = Math.round((choir[0] + GenerateSounds.rnd.nextGaussian() * choir[1]) / base), ph = GenerateSounds.range(0, TAU);
                for (int i = 0; i < n; i++) {
                    double t = (double) i / n, swell = Math.pow(0.5 + 0.5 * Math.cos(TAU * choir[3] * (t - choir[4])), 2.5);
                    o[i] += choir[2] * swell * Math.sin(TAU * cycles * t + ph);
                }
            }
        }
        GenerateSounds.level(0.6, o);
        OggWriter.write(Path.of(dir, "ambience.ogg"), new double[][]{o}, 2048, 12, true);
        System.out.printf("ambience %.2f sn (döngü)%n", (double) n / RATE);
    }

    /** Başlıktan boşanan su: önce tek bir yığın, sonra yere vuran, giderek incelen akıntı. */
    static void spill(String dir) throws IOException {
        double[] o = GenerateSounds.buf(4.2);
        GenerateSounds.mix(o, GenerateSounds.hit(0.5, 58, 1.0, 0.10, 91, 0.6, 0.07), 0.05, 1.1);
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(3.9), t -> 1500 - 260 * t, 0.7),
                t -> GenerateSounds.ramp(t, 0, 0.07) * Math.pow(Math.max(0, 1 - t / 3.9), 1.6) * (0.75 + 0.25 * Math.sin(TAU * 9 * t + 4 * Math.sin(TAU * 2.3 * t)))), 0, 1.3);
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(2.0), t -> 340, 0.9),
                t -> GenerateSounds.ramp(t, 0, 0.05) * Math.pow(Math.max(0, 1 - t / 2.0), 2)), 0, 1.4);
        for (int k = 0; k < 130; k++) {
            double q = Math.pow(GenerateSounds.rnd.nextDouble(), 1.5);
            GenerateSounds.mix(o, bubble(GenerateSounds.range(260, 1100), GenerateSounds.range(0.03, 0.10)), 0.1 + q * 3.9, 0.35 * (1 - 0.6 * q));
        }
        GenerateSounds.save(dir, "spill", GenerateSounds.lowpass(o, 5200), 0.9);
    }

    /** Yere düşüp seken diş. */
    static void tooth(String dir, int take) throws IOException {
        double[] o = GenerateSounds.buf(0.4);
        double f = GenerateSounds.range(2500, 3300), t = 0.0, gain = 1.0;
        for (int k = 0; k < 3; k++) {
            GenerateSounds.mix(o, GenerateSounds.hit(0.10, f, 0.9, 0.010, f * 1.71, 0.5, 0.006, f * 0.43, 0.5, 0.008), t, gain);
            t += 0.11 / (k + 1) + GenerateSounds.range(0.0, 0.02);
            gain *= 0.45;
        }
        GenerateSounds.save(dir, "tooth" + take, o, 0.6);
    }

    /** Yere düşen göz: ıslak, yumuşak, küçük. */
    static void eye(String dir, int take) throws IOException {
        double[] o = GenerateSounds.buf(0.45);
        double k = GenerateSounds.range(0.9, 1.15);
        GenerateSounds.mix(o, GenerateSounds.hit(0.2, 150 * k, 1.0, 0.030, 236 * k, 0.5, 0.018), 0, 1.0);
        GenerateSounds.mix(o, GenerateSounds.shape(GenerateSounds.band(GenerateSounds.hiss(0.16), t -> 1900 * k - 7000 * t, 1.6),
                t -> GenerateSounds.ramp(t, 0, 0.004) * Math.exp(-t / 0.035)), 0.004, 1.4);
        GenerateSounds.mix(o, bubble(520 * k, 0.07), 0.05, 0.5);
        GenerateSounds.mix(o, bubble(760 * k, 0.05), 0.12, 0.3);
        GenerateSounds.save(dir, "eye" + take, o, 0.75);
    }
}
