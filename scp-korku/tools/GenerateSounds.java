import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

/**
 * Ölüm ekranının seslerini ve gerilim müziği seçeneklerini hesaplayarak üretir; hazır kayıt kullanılmaz.
 * Kullanım (scp-korku klasöründe):
 *   javac -d build/tools tools/OggWriter.java tools/GenerateSounds.java
 *   java -cp build/tools GenerateSounds sesler src/main/resources/assets/scpkorku/sounds/dossier
 *   java -cp build/tools GenerateSounds muzik ../muzik-secenekleri
 */
public final class GenerateSounds {
    static final int RATE = 44100;
    static final double TAU = Math.PI * 2;
    static Random rnd = new Random(9);

    // ------------------------------------------------------------ yapı taşları
    static double[] buf(double seconds) {
        return new double[(int) (seconds * RATE)];
    }

    static double noise() {
        return rnd.nextDouble() * 2 - 1;
    }

    static double range(double a, double b) {
        return a + rnd.nextDouble() * (b - a);
    }

    static void mix(double[] to, double[] from, double at, double gain) {
        int o = (int) (at * RATE);
        for (int i = 0; i < from.length && i + o < to.length; i++) if (i + o >= 0) to[i + o] += from[i] * gain;
    }

    /** Kesim frekansı her örnekte değişebilen süzgeç. */
    static final class Svf {
        double a, b, low, band, high;

        void run(double x, double freq, double q) {
            double g = Math.tan(Math.PI * Math.min(freq, RATE * 0.45) / RATE), k = 1 / q;
            high = (x - (g + k) * a - b) / (1 + g * (g + k));
            band = g * high + a;
            low = g * band + b;
            a = g * high + band;
            b = g * band + low;
        }
    }

    static double[] band(double[] in, DoubleUnaryOperator freq, double q) {
        Svf f = new Svf();
        double[] out = new double[in.length];
        for (int i = 0; i < in.length; i++) {
            f.run(in[i], freq.applyAsDouble((double) i / RATE), q);
            out[i] = f.band / q;
        }
        return out;
    }

    static double[] lowpass(double[] in, double freq) {
        Svf f = new Svf();
        double[] out = new double[in.length];
        for (int i = 0; i < in.length; i++) {
            f.run(in[i], freq, 0.707);
            out[i] = f.low;
        }
        return out;
    }

    static double[] highpass(double[] in, double freq) {
        Svf f = new Svf();
        double[] out = new double[in.length];
        for (int i = 0; i < in.length; i++) {
            f.run(in[i], freq, 0.707);
            out[i] = f.high;
        }
        return out;
    }

    static double[] hiss(double seconds) {
        double[] o = buf(seconds);
        for (int i = 0; i < o.length; i++) o[i] = noise();
        return o;
    }

    /** Vurulan bir cismin sönen tınıları: frekans, güç, sönme süresi üçlüleri. */
    static double[] hit(double seconds, double... modes) {
        double[] o = buf(seconds);
        for (int m = 0; m < modes.length; m += 3) {
            double phase = range(0, 0.6);
            for (int i = 0; i < o.length; i++) {
                double t = (double) i / RATE;
                o[i] += modes[m + 1] * Math.sin(TAU * modes[m] * t + phase) * Math.exp(-t / modes[m + 2]) * Math.min(1, t * 3000);
            }
        }
        return o;
    }

    static double[] shape(double[] in, DoubleUnaryOperator env) {
        double[] o = new double[in.length];
        for (int i = 0; i < in.length; i++) o[i] = in[i] * env.applyAsDouble((double) i / RATE);
        return o;
    }

    static double bump(double t, double center, double width) {
        double d = (t - center) / width;
        return Math.exp(-d * d);
    }

    static double ramp(double t, double a, double b) {
        double p = Math.max(0, Math.min(1, (t - a) / (b - a)));
        return p * p * (3 - 2 * p);
    }

    /** Oda yankısı. Giriş tek kanal, çıkış iki kanal. */
    static double[][] reverb(double[] in, double room, double damp, double predelay) {
        int[] combs = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617}, passes = {556, 441, 341, 225};
        double[][] out = new double[2][in.length];
        int pre = (int) (predelay * RATE);
        for (int c = 0; c < 2; c++) {
            double[] wet = out[c];
            for (int size : combs) {
                double[] line = new double[size + c * 23];
                double store = 0;
                for (int i = 0, p = 0; i < in.length; i++) {
                    double x = i >= pre ? in[i - pre] : 0, y = line[p];
                    store = y * (1 - damp) + store * damp;
                    line[p] = x * 0.03 + store * room;
                    wet[i] += y;
                    if (++p == line.length) p = 0;
                }
            }
            for (int size : passes) {
                double[] line = new double[size + c * 23];
                for (int i = 0, p = 0; i < in.length; i++) {
                    double y = line[p], x = wet[i];
                    line[p] = x + y * 0.5;
                    wet[i] = y - x;
                    if (++p == line.length) p = 0;
                }
            }
        }
        return out;
    }

    static double[] inRoom(double[] dry, double wetGain, double tail) {
        double[] in = new double[dry.length + (int) (tail * RATE)];
        System.arraycopy(dry, 0, in, 0, dry.length);
        double[] wet = reverb(in, 0.80, 0.45, 0.008)[0];
        for (int i = 0; i < in.length; i++) in[i] += wet[i] * wetGain;
        int fade = Math.min(in.length, (int) (tail * RATE * 0.5));
        for (int i = 0; i < fade; i++) in[in.length - 1 - i] *= (double) i / fade;
        return in;
    }

    static void level(double peak, double[]... channels) {
        double max = 1e-9;
        for (double[] c : channels) for (double v : c) max = Math.max(max, Math.abs(v));
        for (double[] c : channels) for (int i = 0; i < c.length; i++) c[i] *= peak / max;
    }

    static void save(String dir, String name, double[] sound, double peak) throws IOException {
        level(peak, sound);
        OggWriter.write(Path.of(dir, name + ".ogg"), new double[][]{sound}, 512, 12, false);
        System.out.printf("%s %.2f sn%n", name, (double) sound.length / RATE);
    }

    // ------------------------------------------------------------ ölüm ekranı sesleri
    /** Balastı bozuk floresanın sürekli sesi: tiz ıslık, altında şebeke vızıltısı. Kusursuz döner. */
    static void hum(String dir) throws IOException {
        int n = 172 * 1024;
        double[] o = new double[n];
        double base = (double) RATE / n;
        // frekans döngüye tam sığsın diye yuvarlanır
        double[][] tones = {{3140, 0.30}, {3141.5, 0.22}, {6281, 0.11}, {7850, 0.07}, {9421, 0.05}, {4712, 0.035}};
        for (double[] tone : tones) {
            double cycles = Math.round(tone[0] / base), phase = range(0, TAU);
            for (int i = 0; i < n; i++) {
                double t = (double) i / n;
                double tremble = 0.82 + 0.10 * Math.sin(TAU * 3 * t + phase) + 0.08 * Math.sin(TAU * Math.round(100 / base) * t);
                o[i] += tone[1] * tremble * Math.sin(TAU * cycles * t + phase + 0.5 * Math.sin(TAU * 2 * t));
            }
        }
        for (int h = 1; h <= 36; h++) {
            double cycles = Math.round(100 / base) * h, phase = range(0, TAU), gain = 0.10 / Math.pow(h, 0.75) * (h % 2 == 1 ? 1 : 0.6);
            for (int i = 0; i < n; i++) o[i] += gain * Math.sin(TAU * cycles * i / n + phase);
        }
        for (int k = 0; k < 260; k++) {
            double cycles = Math.round(range(2200, 8800) / base), phase = range(0, TAU);
            for (int i = 0; i < n; i++) o[i] += 0.006 * Math.sin(TAU * cycles * i / n + phase);
        }
        level(0.5, o);
        OggWriter.write(Path.of(dir, "light_hum.ogg"), new double[][]{o}, 2048, 12, true);
        System.out.printf("light_hum %.2f sn (döngü)%n", (double) n / RATE);
    }

    /** Elektrik atlaması: saniyede 100 kez çakan kısa çıtırtılar. */
    static double[] zap(double seconds, double density) {
        double[] spikes = buf(seconds), buzz = buf(seconds);
        for (double t = 0.002; t < seconds - 0.01; t += 0.01 * range(0.92, 1.08)) {
            if (rnd.nextDouble() > density) continue;
            double power = range(0.35, 1) * (1 - 0.6 * t / seconds);
            int at = (int) (t * RATE), len = (int) (RATE * range(0.0012, 0.004));
            for (int i = 0; i < len && at + i < spikes.length; i++) spikes[at + i] += noise() * power * Math.exp(-4.0 * i / len);
            for (int i = 0; i < RATE / 110 && at + i < buzz.length; i++) buzz[at + i] += power * (1 - 2.0 * i / (RATE / 110.0));
        }
        double[] o = band(spikes, t -> 3600, 0.6), ring = band(spikes, t -> 5200, 9), body = lowpass(highpass(buzz, 180), 2400);
        for (int i = 0; i < o.length; i++) o[i] = o[i] * 1.4 + ring[i] * 5 + body[i] * 0.16;
        return o;
    }

    static double[] tink(double gain) {
        return hit(0.25, 2130 * range(0.97, 1.03), 0.5 * gain, 0.018, 3710, 0.4 * gain, 0.012, 5940, 0.3 * gain, 0.008, 410, 0.4 * gain, 0.010);
    }

    static void effects(String dir) throws IOException {
        corridor(dir, true); // ölüm ekranının müziği
        hum(dir);

        for (int v = 1; v <= 4; v++) {
            double len = 0.16 + 0.09 * v;
            double[] o = buf(len + 0.1);
            mix(o, zap(len, 0.45 + 0.1 * v), 0, 1);
            if (v % 2 == 0) mix(o, tink(0.5), len * 0.6, 0.5);
            save(dir, "light_flicker" + v, inRoom(o, 1.0, 0.35), 0.7);
        }

        // yanma: iki çakma, sonra tüp tutuşur
        double[] on = buf(0.8);
        mix(on, tink(1), 0.0, 0.7);
        mix(on, zap(0.09, 0.9), 0.005, 0.8);
        mix(on, tink(1), 0.19, 0.9);
        mix(on, shape(zap(0.55, 1), t -> Math.exp(-t * 6)), 0.20, 1);
        mix(on, hit(0.5, 100, 0.5, 0.14, 200, 0.35, 0.10, 300, 0.2, 0.07), 0.20, 0.5);
        save(dir, "light_on", inRoom(on, 1.2, 0.5), 0.75);

        // sönme: röle düşer, ıslık aşağı kayarak ölür
        double[] off = buf(1.3);
        mix(off, hit(0.4, 92, 1, 0.07, 184, 0.7, 0.05, 420, 0.5, 0.025, 960, 0.4, 0.012, 2300, 0.25, 0.006), 0.0, 0.9);
        mix(off, zap(0.06, 1), 0, 0.5);
        double phase = 0;
        for (int i = 0; i < off.length; i++) {
            double t = (double) i / RATE;
            phase += TAU * (260 + 2880 * Math.exp(-t * 4.2)) / RATE;
            off[i] += 0.20 * Math.sin(phase) * Math.exp(-t * 3.4);
        }
        for (double t : new double[]{0.52, 0.71, 1.02}) mix(off, tink(0.3), t, 0.28);
        save(dir, "light_off", inRoom(off, 1.6, 0.7), 0.8);

        // fırlama: kağıt hışırtılı hava sesi; çarpma 0,35. saniyede ayrı çalınır
        double[] air = band(hiss(0.5), t -> 260 + 1700 * bump(t, 0.31, 0.13), 0.9);
        double[] flap = band(hiss(0.5), t -> 3100, 0.8);
        double[] fly = buf(0.5);
        for (int i = 0; i < fly.length; i++) {
            double t = (double) i / RATE, e = bump(t, 0.29, 0.12) * Math.min(1, t * 30) * (1 - ramp(t, 0.36, 0.48));
            fly[i] = e * (air[i] * 2.2 + flap[i] * 0.5 * (0.5 + 0.5 * Math.sin(TAU * 31 * t)));
        }
        save(dir, "folder_throw", inRoom(fly, 0.6, 0.25), 0.55);

        // çarpma: tok masa, mukavva şaplağı, ardından sayfaların oturması
        double[] land = buf(0.9);
        double p = 0;
        for (int i = 0; i < land.length; i++) {
            double t = (double) i / RATE;
            p += TAU * (46 + 62 * Math.exp(-t * 28)) / RATE;
            land[i] += 1.1 * Math.sin(p) * Math.exp(-t * 13);
        }
        mix(land, hit(0.5, 138, 0.5, 0.06, 226, 0.45, 0.045, 371, 0.35, 0.03, 613, 0.25, 0.018), 0, 1);
        mix(land, shape(lowpass(hiss(0.3), 3200), t -> Math.exp(-t * 34)), 0, 1.3);
        mix(land, shape(band(hiss(0.5), t -> 2400, 0.7), t -> bump(t, 0.11, 0.05) * 0.5 + bump(t, 0.24, 0.07) * 0.3), 0.02, 0.8);
        mix(land, hit(0.3, 110, 0.4, 0.04, 240, 0.3, 0.02), 0.17, 0.45);
        save(dir, "folder_land", inRoom(land, 1.5, 0.7), 0.95);

        // kapak: mukavva gıcırtısı, sonunda yere düşüş
        double[] cover = buf(0.9), creak = buf(0.9);
        for (double t = 0.04; t < 0.42; t += 1 / (34 + 60 * bump(t, 0.25, 0.12)) * range(0.8, 1.2)) {
            mix(creak, hit(0.04, 640 * range(0.95, 1.05), 1, 0.006, 1350, 0.6, 0.004), t, bump(t, 0.24, 0.13) * range(0.5, 1));
        }
        mix(cover, creak, 0, 0.30);
        mix(cover, shape(band(hiss(0.6), t -> 900 + 1500 * t, 0.7), t -> bump(t, 0.26, 0.16)), 0, 0.7);
        mix(cover, shape(lowpass(hiss(0.25), 2200), t -> Math.exp(-t * 38)), 0.53, 1.0);
        mix(cover, hit(0.3, 88, 0.9, 0.05, 190, 0.5, 0.03, 340, 0.3, 0.02), 0.53, 0.8);
        save(dir, "folder_cover", inRoom(cover, 1.0, 0.45), 0.75);

        // sayfa: yumuşak hışırtı, üstünde ince kırışma çıtırtıları
        for (int v = 1; v <= 4; v++) {
            double len = range(0.40, 0.50), mid = len * 0.45;
            double[] soft = band(hiss(len), t -> 1500 + 2600 * ramp(t, 0, len), 0.6), grains = buf(len);
            for (int k = 0; k < 190; k++) {
                int at = (int) (range(0.02, len - 0.02) * RATE);
                double g = Math.pow(rnd.nextDouble(), 3) * bump((double) at / RATE, mid, len * 0.30);
                for (int i = 0; i < 60 && at + i < grains.length; i++) grains[at + i] += noise() * g * Math.exp(-i / 14.0);
            }
            double[] crisp = highpass(grains, 1800), page = buf(len + 0.05);
            for (int i = 0; i < soft.length; i++) {
                double t = (double) i / RATE;
                double e = 0.6 * bump(t, mid, len * 0.22) + 0.5 * bump(t, len * 0.84, 0.025);
                page[i] = soft[i] * e * Math.min(1, t * 60) + crisp[i] * 0.9;
            }
            save(dir, "page_turn" + v, inRoom(page, 0.5, 0.2), 0.6);
        }

        double[] stamp = buf(0.5);
        mix(stamp, hit(0.5, 74, 1.2, 0.07, 148, 0.8, 0.05, 305, 0.5, 0.028, 720, 0.35, 0.012, 1480, 0.2, 0.006), 0, 1);
        mix(stamp, shape(lowpass(hiss(0.2), 2600), t -> Math.exp(-t * 55)), 0, 0.9);
        mix(stamp, shape(band(hiss(0.2), t -> 1500, 1), t -> bump(t, 0.10, 0.03)), 0.05, 0.25);
        save(dir, "stamp", inRoom(stamp, 1.4, 0.6), 0.9);

        double[] key = buf(0.2);
        mix(key, hit(0.2, 310, 0.5, 0.012, 1240, 0.6, 0.008, 2870, 0.6, 0.006, 4600, 0.35, 0.004), 0, 1);
        mix(key, shape(highpass(hiss(0.05), 1500), t -> Math.exp(-t * 260)), 0, 0.8);
        mix(key, hit(0.1, 820, 0.3, 0.008, 2100, 0.2, 0.005), 0.062, 0.6);
        save(dir, "typewriter_key", inRoom(key, 1.0, 0.35), 0.8);
    }

    // ------------------------------------------------------------ müzik seçenekleri
    static double hz(double midi) {
        return 440 * Math.pow(2, (midi - 69) / 12);
    }

    /** Yavaş açılıp kapanan, hafif akortsuz pes ses. */
    static void drone(double[] to, double freq, double gain, double cutoff, double from, double until, double fade) {
        double[] raw = new double[to.length];
        for (double detune : new double[]{-0.11, 0.0, 0.13}) {
            double ph = rnd.nextDouble();
            for (int i = 0; i < raw.length; i++) {
                ph += (freq + detune + 0.05 * Math.sin(TAU * 0.07 * i / RATE + detune * 40)) / RATE;
                ph -= Math.floor(ph);
                raw[i] += 2 * ph - 1 + 0.8 * Math.sin(TAU * ph);
            }
        }
        Svf f = new Svf();
        double slow = range(0.03, 0.07), ph = range(0, TAU);
        for (int i = 0; i < raw.length; i++) {
            double t = (double) i / RATE, e = ramp(t, from, from + fade) * (1 - ramp(t, until - fade, until));
            f.run(raw[i], cutoff * (1 + 0.45 * Math.sin(TAU * slow * t + ph)), 1.1);
            to[i] += f.low * gain * e;
        }
    }

    /** Uzaktan gelen, kayarak inleyen metal. */
    static double[] groan(double seconds, double freq, double slide) {
        double[] o = buf(seconds), in = hiss(seconds);
        double[] ratio = {1, 1.51, 2.27, 2.93, 4.11};
        for (int m = 0; m < ratio.length; m++) {
            double r = ratio[m], g = 1 / (1 + m * 0.8);
            double[] tone = band(in, t -> freq * r * Math.pow(2, slide * t / seconds + 0.012 * Math.sin(TAU * 4.3 * t)), 70);
            for (int i = 0; i < o.length; i++) o[i] += tone[i] * g * 22;
        }
        return shape(o, t -> Math.sin(Math.PI * Math.min(1, t / seconds)) * (0.7 + 0.3 * Math.sin(TAU * 5.1 * t)));
    }

    static void music(String dir, String name, double[] dry, double[] send, double room, double damp, double wet) throws IOException {
        double[][] out = reverb(send, room, damp, 0.03);
        for (double[] c : out) {
            int n = c.length;
            for (int i = 0; i < n; i++) {
                double t = (double) i / RATE, left = (double) (n - i) / RATE;
                c[i] = (c[i] * wet + dry[i]) * Math.min(1, t / 1.5) * Math.min(1, left / 4);
            }
        }
        level(1.6, out);
        for (double[] c : out) for (int i = 0; i < c.length; i++) c[i] = Math.tanh(c[i]);
        level(0.82, out);
        OggWriter.write(Path.of(dir, name + ".ogg"), out, 2048, 8, false);
        System.out.printf("%s %.1f sn%n", name, (double) out[0].length / RATE);
    }

    /** 1: Melodi yok. Çok pes bir uğultu, uzaktan inleyen metal, boş koridor rüzgarı. */
    static void corridor(String dir, boolean loop) throws IOException {
        rnd = new Random(9);
        double len = loop ? 64 + SEAM : 64;
        double[] dry = buf(len), send = buf(len);
        drone(dry, hz(26), 0.16, 210, 0, len + 9, 8);
        drone(dry, hz(33), 0.07, 260, 8, len + 9, 10);
        drone(send, hz(39) + 0.4, 0.10, 420, 20, 50, 12);
        drone(send, hz(50.35), 0.05, 700, 32, len + 4, 12);
        double[] wind = band(hiss(len), t -> 420 + 260 * Math.sin(TAU * 0.043 * t) + 120 * Math.sin(TAU * 0.11 * t + 1), 5);
        for (int i = 0; i < wind.length; i++) send[i] += wind[i] * 1.3 * (0.6 + 0.4 * Math.sin(TAU * 0.06 * i / RATE));
        double[][] calls = {{7, 5, 210, -0.5}, {17.5, 6, 156, 0.35}, {28, 4.5, 311, -0.9}, {38, 7, 139, -0.4}, {47.5, 5, 233, 0.5}, {54, 6, 147, -1.0}};
        for (double[] c : calls) mix(send, groan(c[1], c[2], c[3]), c[0], 0.55);
        for (double at : new double[]{13, 34.5, 45, 58.5}) {
            mix(send, hit(3, 61, 1.2, 0.5, 97, 0.8, 0.4, 173, 0.5, 0.7, 412, 0.25, 0.9, 689, 0.15, 0.6), at, 0.9);
        }
        if (loop) endless(dir, "music", dry, send, 0.955, 0.35, 1.6);
        else music(dir, "1-bos-koridor", dry, send, 0.955, 0.35, 1.6);
    }

    static final double SEAM = 8;

    /** Kesintisiz dönen müzik: fazladan çalınan son kısım başlangıcın altına karışır. */
    static void endless(String dir, String name, double[] dry, double[] send, double room, double damp, double wet) throws IOException {
        double[][] full = reverb(send, room, damp, 0.03);
        int seam = (int) (SEAM * RATE), n = (dry.length - seam) / 1024 * 1024;
        double[][] out = new double[2][n];
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < n; i++) {
                out[c][i] = full[c][i] * wet + dry[i];
                if (i < seam) {
                    double a = Math.PI / 2 * i / seam;
                    out[c][i] = out[c][i] * Math.sin(a) + (full[c][n + i] * wet + dry[n + i]) * Math.cos(a);
                }
            }
        }
        level(1.6, out);
        for (double[] c : out) for (int i = 0; i < n; i++) c[i] = Math.tanh(c[i]);
        level(0.82, out);
        OggWriter.write(Path.of(dir, name + ".ogg"), out, 2048, 8, true);
        System.out.printf("%s %.1f sn (döngü)%n", name, (double) n / RATE);
    }

    /** 2: Akordu bozuk müzik kutusu. Ezgi giderek yavaşlar, notalar yanlış düşer. */
    static void musicBox(String dir) throws IOException {
        double len = 66;
        double[] dry = buf(len), send = buf(len);
        int[] tune = {76, 72, 69, 71, 72, 69, 64, -1, 74, 71, 68, 69, 71, 68, 64, -1, 76, 72, 69, 71, 72, 77, 76, -1, 74, 72, 71, 68, 69, -1, 57, -1};
        double at = 2.5, beat = 0.46;
        for (int round = 0; round < 4 && at < len - 8; round++) {
            for (int k = 0; k < tune.length && at < len - 7; k++) {
                double wear = at / len;
                int note = tune[k];
                if (note > 0 && rnd.nextDouble() > wear * 0.22) {
                    double wrong = rnd.nextDouble() < wear * 0.30 ? (rnd.nextBoolean() ? 1 : -1) : 0;
                    double f = hz(note + wrong + range(-0.10, 0.10) - wear * 0.9 + 0.12 * Math.sin(at * 0.9));
                    double[] tine = hit(3.2, f, 0.7, 0.75, f * 1.003, 0.35, 0.7, f * 2.76, 0.22, 0.22, f * 5.42, 0.10, 0.08, f * 8.9, 0.04, 0.03);
                    double g = range(0.6, 1);
                    mix(dry, tine, at + range(-0.02, 0.02), 0.10 * g);
                    mix(send, tine, at, 0.42 * g);
                    if (k % 8 == 0) mix(send, hit(3.5, f / 2, 0.5, 1.0, f * 1.38, 0.1, 0.2), at, 0.35);
                }
                // zemberek boşaldıkça yavaşlar
                beat = 0.46 + 0.40 * Math.pow(wear, 2.2);
                at += beat;
            }
        }
        drone(dry, hz(33), 0.075, 230, 14, len + 9, 16);
        drone(send, hz(45.5), 0.05, 480, 36, len + 5, 14);
        for (int k = 0; k < 320; k++) mix(dry, hit(0.01, range(1800, 6000), 1, 0.0006), range(0, len - 1), 0.07 * Math.pow(rnd.nextDouble(), 3));
        double[] floor = lowpass(hiss(len), 900);
        for (int i = 0; i < floor.length; i++) dry[i] += floor[i] * 0.010;
        music(dir, "2-bozuk-muzik-kutusu", dry, send, 0.93, 0.30, 1.5);
    }

    /** 3: Kalp atışı hızlanır, tiz yaylılar yükselir, sonunda her şey bir vuruşla kesilir. */
    static void pulse(String dir) throws IOException {
        double len = 62, end = 54;
        double[] dry = buf(len), send = buf(len);
        for (double t = 1.5; t < end; ) {
            double power = 0.65 + 0.35 * t / end;
            double[] beat = buf(0.45);
            double ph = 0;
            for (int i = 0; i < beat.length; i++) {
                double s = (double) i / RATE;
                ph += TAU * (42 + 46 * Math.exp(-s * 30)) / RATE;
                beat[i] = Math.sin(ph) * Math.exp(-s * 13) * Math.min(1, s * 400);
            }
            double gap = 60 / (54 + 50 * Math.pow(t / end, 1.6));
            mix(dry, beat, t, 0.95 * power);
            mix(dry, beat, t + Math.min(0.30, gap * 0.34), 0.62 * power);
            mix(send, beat, t, 0.4);
            t += gap;
        }
        for (double t = 10; t < end; t += 0.5) mix(send, hit(0.1, 2900, 0.5, 0.006, 4700, 0.3, 0.004), t, 0.10 + 0.10 * t / end);
        // birbirine yarım ses yakın yaylılar, yavaşça tizleşir
        double[] notes = {57, 58, 63.5, 69, 70, 75.5};
        for (int v = 0; v < notes.length; v++) {
            double ph = rnd.nextDouble(), start = 6 + v * 6.5, trem = range(6.5, 8.5);
            Svf f = new Svf();
            for (int i = (int) (start * RATE); i < end * RATE; i++) {
                double t = (double) i / RATE;
                double bend = 7 * Math.pow(Math.max(0, (t - 22) / (end - 22)), 2.2);
                ph += hz(notes[v] + bend + 0.10 * Math.sin(TAU * 5.3 * t + v)) / RATE;
                ph -= Math.floor(ph);
                f.run(2 * ph - 1 + noise() * 0.12, 900 + 2600 * Math.pow(t / end, 2), 0.8);
                double e = ramp(t, start, start + 9) * (0.72 + 0.28 * Math.sin(TAU * trem * t)) * (0.35 + 0.65 * Math.pow(t / end, 1.8));
                send[i] += f.low * e * 0.15;
                dry[i] += f.low * e * 0.018;
            }
        }
        drone(dry, hz(28), 0.10, 190, 2, end + 3, 10);
        double[] slam = hit(6, 38, 2.2, 0.9, 55, 1.4, 0.7, 83, 1.0, 0.5, 147, 0.6, 0.4, 311, 0.3, 0.5);
        mix(dry, slam, end, 0.36);
        mix(send, slam, end, 0.9);
        mix(send, shape(lowpass(hiss(0.5), 1800), t -> Math.exp(-t * 14)), end, 1.5);
        music(dir, "3-nabiz", dry, send, 0.94, 0.30, 1.3);
    }

    /** 4: Vakfın derinlerinden gelen alarm, havalandırma, kapıya vurmalar ve çok yakında bir nefes. */
    static void alarm(String dir) throws IOException {
        double len = 64;
        double[] dry = buf(len), send = buf(len);
        double[] vent = lowpass(hiss(len), 170), vent2 = band(hiss(len), t -> 310, 3);
        for (int i = 0; i < vent.length; i++) {
            double t = (double) i / RATE;
            dry[i] += vent[i] * 0.9 * (0.8 + 0.2 * Math.sin(TAU * 0.8 * t)) + vent2[i] * 0.12;
        }
        drone(dry, hz(29), 0.08, 200, 0, len + 9, 8);
        double[] siren = buf(len);
        double ph = 0;
        for (int i = 0; i < siren.length; i++) {
            double t = (double) i / RATE, cycle = (t % 8) / 8, up = Math.sin(Math.PI * Math.min(1, cycle / 0.72));
            double dying = 1 - 0.32 * ramp(t, 34, 58);
            ph += (175 + 235 * Math.pow(Math.max(0, up), 0.7)) * dying / RATE;
            ph -= Math.floor(ph);
            double e = cycle < 0.72 ? Math.pow(up, 0.6) : 0;
            siren[i] = (ph < 0.5 ? 1 : -1) * e * ramp(t, 3, 14) * (1 - ramp(t, 50, 60));
        }
        siren = band(lowpass(siren, 900), t -> 520, 1.2);
        mix(send, siren, 0, 0.42);
        double[] knocks = {19, 19.5, 20, 35, 35.4, 35.8, 36.2, 49, 49.25, 49.5, 49.75, 50};
        for (double t : knocks) mix(send, hit(1.5, 71, 1.5, 0.16, 118, 1.1, 0.12, 263, 0.6, 0.2, 541, 0.35, 0.25), t + range(-0.03, 0.03), 0.8 + t / 80);
        for (double t = 37; t < 60; t += 3.6) { // nefes: alış ve veriş
            double g = 0.10 + 0.16 * (t - 37) / 23;
            mix(dry, shape(band(hiss(1.4), s -> 1500 + 500 * s, 1.6), s -> bump(s, 0.85, 0.32)), t, g * 2.2);
            mix(dry, shape(band(hiss(1.9), s -> 950 - 200 * s, 1.4), s -> bump(s, 0.5, 0.36)), t + 1.5, g * 2.8);
        }
        mix(send, groan(6, 118, -0.6), 26, 0.6);
        mix(send, groan(7, 92, -0.9), 43, 0.7);
        music(dir, "4-uzak-alarm", dry, send, 0.95, 0.42, 1.7);
    }

    public static void main(String[] args) throws IOException {
        if (args[0].equals("sesler")) effects(args[1]);
        else {
            corridor(args[1], false);
            musicBox(args[1]);
            pulse(args[1]);
            alarm(args[1]);
        }
    }
}
