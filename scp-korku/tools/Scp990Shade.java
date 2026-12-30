import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * SCP-990'ın rüyasındaki karaltının sesi. Bilgisayarın okuduğu düz konuşma, 990'ın kaydına benzeyen çatlak bir gırtlak
 * sesine çevrilir: ses tellerinin vuruşları seyrekleşip düzensizleşir, altına göğüs uğultusu, üstüne nefes konur; sonra
 * bütün satırların ortak tınısı kaydınkine yaklaştırılır. {@code GenerateScp990Sounds voice} çağırır.
 */
final class Scp990Shade {
    private static final int RATE = GenerateSounds.RATE;
    private static final double TAU = GenerateSounds.TAU;
    /** Kullanıcının seçtiği 9 numaralı sesin ayarı: vuruş sıklığı (Hz), düzensizlik, nefes payı, ağız boşluğunun oranı. */
    private static final double BEAT = 64, JITTER = 0.22, BREATH = 1.2, MOUTH = 0.98;
    /** Üçte bir oktavlık dilimler, 50 Hz'ten başlar. */
    private static final int BANDS = 25;

    private Scp990Shade() {}

    /** Hepsi birlikte işlenir: tını satır satır değil, sesin bütününe göre ayarlanır. */
    static List<double[]> voice(List<double[]> spoken, double[] tape) {
        double[] goal = bands(List.of(tape));
        // Kayıttaki uğultu bu iki dilimde ölçüyü bozuyor.
        goal[0] = -7;
        goal[2] = -8;
        List<double[]> lines = spoken.parallelStream().map(x -> creak(trim(x))).toList();
        for (int pass = 0; pass < 2; pass++) {
            double[] now = bands(lines), gain = new double[BANDS], tone = new double[BANDS];
            double mid = 0;
            for (int i = 0; i < BANDS; i++) {
                gain[i] = goal[i] - now[i];
                if (i >= 8 && i <= 18) mid += gain[i] / 11;
            }
            for (int i = 0; i < BANDS; i++) {
                double most = i < 5 ? 26 : 14, g = 0.5 * gain[i] + 0.25 * gain[Math.max(0, i - 1)] + 0.25 * gain[Math.min(BANDS - 1, i + 1)];
                tone[i] = Math.max(-most, Math.min(most, g - mid));
            }
            lines = lines.parallelStream().map(x -> filter(x, tone)).toList();
        }
        return lines.stream().map(x -> {
            double unit = 0.15 / rms(x);
            double[] o = new double[x.length];
            for (int i = 0; i < o.length; i++) o[i] = 1.1 * Math.tanh(x[i] * unit * 1.15 / 1.1);
            return o;
        }).toList();
    }

    /** Baştaki ve sondaki sessizliği atar, tepeyi 1 yapar. */
    private static double[] trim(double[] x) {
        double peak = 1e-9;
        for (double v : x) peak = Math.max(peak, Math.abs(v));
        int s = 0, e = x.length;
        while (s < e && Math.abs(x[s]) < peak * 0.02) s++;
        while (e > s && Math.abs(x[e - 1]) < peak * 0.015) e--;
        double[] o = Arrays.copyOfRange(x, Math.max(0, s - RATE / 40), Math.min(x.length, e + RATE / 12));
        for (int i = 0; i < o.length; i++) o[i] /= peak;
        return o;
    }

    // ------------------------------------------------------------------ gırtlak

    /** Her vuruş, sözün o anki dalgasından kesilen tek bir parçadır; parçalar daha seyrek ve düzensiz dizilir. */
    private static double[] creak(double[] x) {
        Random r = new Random(990 + x.length);
        int n = x.length, down = 7, hop = RATE / 200, frames = n / hop + 1;
        double[] low = lowpass(x, 700), slow = new double[n / down];
        for (int i = 0; i < slow.length; i++) for (int k = 0; k < down; k++) slow[i] += low[i * down + k] / down;
        double slowRate = (double) RATE / down, loudest = 0;
        double[] energy = new double[frames], raw = new double[frames], pitch = new double[frames];
        for (int i = 0; i < frames; i++) {
            for (int k = Math.max(0, i * hop - RATE / 100); k < Math.min(n, i * hop + RATE / 100); k++) energy[i] += x[k] * x[k];
            loudest = Math.max(loudest, energy[i]);
        }
        List<Double> voiced = new ArrayList<>();
        for (int i = 0; i < frames; i++) {
            int o = Math.max(0, (int) (i * hop / down - slowRate * 0.03));
            if (energy[i] > loudest * 0.002 && o + slowRate * 0.09 < slow.length) raw[i] = pitch(slow, o, slowRate);
        }
        for (int i = 0; i < frames; i++) {
            pitch[i] = raw[i];
            if (i >= 2 && i < frames - 2) {
                double[] five = Arrays.copyOfRange(raw, i - 2, i + 3);
                Arrays.sort(five);
                pitch[i] = five[2];
            }
            if (pitch[i] > 0) voiced.add(pitch[i]);
        }
        if (voiced.isEmpty()) return x;
        Collections.sort(voiced);
        double usual = voiced.get(voiced.size() / 2), ease = 1 - Math.exp(-1 / (RATE * 0.006)), m = 0;
        double[] throat = new double[n];
        for (int i = 0; i < n; i++) throat[i] = m += ease * ((pitch[Math.min(frames - 1, i / hop)] > 0 ? 1 : 0) - m);

        // Özgün vuruşların yeri: her periyodun en yüksek noktası.
        List<int[]> beats = new ArrayList<>();
        for (int at = 0; at < n; ) {
            double f = pitch[Math.min(frames - 1, at / hop)];
            if (f <= 0) {
                at += hop;
                continue;
            }
            int period = (int) (RATE / f), last = beats.isEmpty() ? -1 : beats.get(beats.size() - 1)[0];
            boolean fresh = last < 0 || at - last > 2 * period;
            int from = fresh ? at : (int) (last + 0.75 * period), to = from + (from == at ? period : period / 2), best = from;
            for (int k = from; k < Math.min(n, to); k++) if (low[k] > low[best]) best = k;
            if (best >= n) break;
            beats.add(new int[]{best, period});
            at = best + period / 2 + 1;
        }

        double[] o = new double[n + RATE / 4], chest = new double[n + RATE / 4], breath = whisper(x);
        double t = 0, drift = 0;
        int j = 0;
        while (t < n && !beats.isEmpty()) {
            double f = pitch[Math.min(frames - 1, (int) t / hop)];
            if (f <= 0) {
                t += hop / 2.0;
                continue;
            }
            while (j + 1 < beats.size() && Math.abs(beats.get(j + 1)[0] - t) <= Math.abs(beats.get(j)[0] - t)) j++;
            int center = beats.get(j)[0], period = beats.get(j)[1];
            drift = 0.8 * drift + 0.6 * r.nextGaussian();
            double hz = BEAT * Math.pow(f / usual, 0.6) * Math.exp(JITTER * (0.7 * drift + 0.6 * r.nextGaussian()));
            double step = RATE / Math.max(24, Math.min(120, hz)), left = period * 0.9, right = period * 1.25, sum = 0;
            double loud = Math.exp(0.25 * r.nextGaussian()) * Math.pow(step / period, 0.35);
            for (int k = (int) (-left / MOUTH); k < right / MOUTH; k++) {
                double q = center + k * MOUTH;
                int u = (int) q, w = (int) t + k;
                if (u < 0 || u + 1 >= n || w < 0 || w >= o.length) continue;
                double v = (x[u] + (x[u + 1] - x[u]) * (q - u)) * (0.5 + 0.5 * Math.cos(Math.PI * k * MOUTH / (k < 0 ? left : right))) * loud;
                o[w] += v;
                sum += v * v;
            }
            double force = 1.6 * Math.sqrt(sum / (2 * period)), rumble = 48 + 3 * r.nextGaussian();
            for (int k = 0; k < RATE / 12 && (int) t + k < chest.length; k++) {
                double s = (double) k / RATE;
                chest[(int) t + k] += force * Math.sin(TAU * rumble * s) * Math.exp(-s * 38);
            }
            t += step;
        }
        double voice = 0, air = 1e-9;
        for (int i = 0; i < n; i++) {
            voice += o[i] * o[i] * throat[i];
            air += breath[i] * breath[i] * throat[i];
        }
        double gain = BREATH * Math.sqrt(voice / air);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = o[i] + chest[i] + breath[i] * gain * throat[i] + x[i] * (1 - throat[i]) * 0.8;
        return out;
    }

    /** O andaki perde (Hz), sessiz ünsüzlerde 0. */
    private static double pitch(double[] y, int from, double rate) {
        int len = (int) (rate * 0.055), least = (int) (rate / 260), most = (int) Math.ceil(rate / 65), span = Math.min(y.length - from, len + most + 1);
        double mean = 0, best = 0;
        for (int k = 0; k < span; k++) mean += y[from + k] / span;
        double[] same = new double[most + 2];
        for (int g = least - 1; g <= most + 1; g++) {
            double a = 0, p = 0, q = 0;
            for (int k = 0; k < len && from + k + g < y.length; k++) {
                double u = y[from + k] - mean, v = y[from + k + g] - mean;
                a += u * v;
                p += u * u;
                q += v * v;
            }
            same[g] = a / Math.sqrt(p * q + 1e-15);
            if (g >= least && g <= most) best = Math.max(best, same[g]);
        }
        for (int g = least; g <= most; g++) {
            if (same[g] > best * 0.87 && same[g] >= same[g - 1] && same[g] >= same[g + 1]) return same[g] > 0.55 ? rate / g : 0;
        }
        return 0;
    }

    /** Fısıltı: ağzın biçimi (yumuşatılmış tayf) kalır, ses tellerinin yerine nefes geçer. */
    private static double[] whisper(double[] dry) {
        int win = 1024, hop = win / 4, cut = (int) (0.0021 * RATE);
        Random breath = new Random(990 + dry.length);
        double[] in = GenerateSounds.highpass(dry, 55), out = new double[dry.length + win], power = new double[in.length / hop + 1];
        double loudest = 1e-9;
        for (int f = 0; f < power.length; f++) {
            for (int i = 0; i < win && f * hop + i < in.length; i++) power[f] += in[f * hop + i] * in[f * hop + i];
            loudest = Math.max(loudest, power[f] = Math.sqrt(power[f] / win));
        }
        for (int f = 0; f < power.length; f++) {
            double[] re = new double[win], im = new double[win], log = new double[win], none = new double[win], nr = new double[win], ni = new double[win];
            for (int i = 0; i < win && f * hop + i < in.length; i++) re[i] = in[f * hop + i] * hann(i, win);
            fft(re, im);
            for (int k = 0; k < win; k++) log[k] = 0.5 * Math.log(re[k] * re[k] + im[k] * im[k] + 1e-9) / win;
            // Kepstrum: hızlı dalgalanma (perde) atılır, yavaş olan (ağız) kalır. Tayf simetrik olduğu için ileri dönüşüm yeter.
            fft(log, none);
            for (int q = 0; q < win; q++) {
                int d = Math.min(q, win - q);
                double w = d <= cut ? 1 : d < cut * 1.5 ? 0.5 + 0.5 * Math.cos(Math.PI * (d - cut) / (cut * 0.5)) : 0;
                log[q] *= w;
                none[q] *= w;
            }
            fft(log, none);
            for (int i = 0; i < win; i++) nr[i] = breath.nextGaussian() * hann(i, win);
            fft(nr, ni);
            double even = Math.pow(Math.max(power[f], loudest * 0.02) / loudest, -0.35);
            for (int k = 0; k <= win / 2; k++) {
                double g = (double) k * RATE / win < 40 || k == win / 2 ? 0 : Math.exp(log[k]) * even;
                scale(nr, ni, k, g);
            }
            back(nr, ni);
            for (int i = 0; i < win && f * hop + i < out.length; i++) out[f * hop + i] += nr[i] * hann(i, win);
        }
        return Arrays.copyOf(out, dry.length);
    }

    // ------------------------------------------------------------------ tını

    /** Dilimlerin payı (dB). */
    private static double[] bands(List<double[]> lines) {
        int win = 4096;
        double[] b = new double[BANDS];
        for (double[] x : lines) {
            for (int at = 0; at + win <= x.length; at += win / 2) {
                double[] re = new double[win], im = new double[win];
                for (int i = 0; i < win; i++) re[i] = x[at + i] * hann(i, win);
                fft(re, im);
                for (int k = 3; k < win / 2; k++) {
                    b[(int) Math.max(0, Math.min(BANDS - 1, Math.round(3 * Math.log((double) k * RATE / win / 50) / Math.log(2))))] += re[k] * re[k] + im[k] * im[k];
                }
            }
        }
        double total = Arrays.stream(b).sum();
        for (int i = 0; i < BANDS; i++) b[i] = 10 * Math.log10(b[i] / total + 1e-9);
        return b;
    }

    private static double[] filter(double[] x, double[] tone) {
        int win = 4096;
        double[] o = new double[x.length + win];
        for (int at = -win / 2; at < x.length; at += win / 4) {
            double[] re = new double[win], im = new double[win];
            for (int i = Math.max(0, -at); i < win && at + i < x.length; i++) re[i] = x[at + i] * hann(i, win);
            fft(re, im);
            for (int k = 0; k <= win / 2; k++) {
                double hz = Math.max(10, (double) k * RATE / win), p = Math.max(0, Math.min(BANDS - 1.01, 3 * Math.log(hz / 50) / Math.log(2)));
                int b = (int) p;
                double g = Math.pow(10, (tone[b] + (tone[b + 1] - tone[b]) * (p - b)) / 20);
                scale(re, im, k, hz < 30 ? g * hz / 30 * hz / 30 : g);
            }
            back(re, im);
            for (int i = Math.max(0, -at); i < win && at + i < o.length; i++) o[at + i] += re[i] * hann(i, win) / 1.5;
        }
        return Arrays.copyOf(o, x.length);
    }

    // ------------------------------------------------------------------ yardımcılar

    private static double hann(int i, int win) {
        return 0.5 - 0.5 * Math.cos(TAU * i / win);
    }

    private static double[] lowpass(double[] x, double hz) {
        double[] y = x.clone();
        double a = 1 - Math.exp(-TAU * hz / RATE);
        for (int pass = 0; pass < 2; pass++) {
            double s = 0;
            for (int i = 0; i < y.length; i++) y[i] = s += a * (y[i] - s);
        }
        return y;
    }

    private static double rms(double[] x) {
        double s = 1e-12;
        for (double v : x) s += v * v;
        return Math.sqrt(s / x.length);
    }

    /** Dilimi ve aynadaki eşini çarpar. */
    private static void scale(double[] re, double[] im, int k, double g) {
        int n = re.length;
        re[k] *= g;
        im[k] *= g;
        if (k > 0 && k < n / 2) {
            re[n - k] = re[k];
            im[n - k] = -im[k];
        }
    }

    /** Ters dönüşüm; yalnız gerçek kısım kullanılır. */
    private static void back(double[] re, double[] im) {
        for (int i = 0; i < im.length; i++) im[i] = -im[i];
        fft(re, im);
        for (int i = 0; i < re.length; i++) re[i] /= re.length;
    }

    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int b = n >> 1;
            for (; (j & b) != 0; b >>= 1) j ^= b;
            j ^= b;
            if (i < j) {
                double t = re[i];
                re[i] = re[j];
                re[j] = t;
                t = im[i];
                im[i] = im[j];
                im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            for (int k = 0; k < len / 2; k++) {
                double c = Math.cos(-TAU * k / len), s = Math.sin(-TAU * k / len);
                for (int i = k; i < n; i += len) {
                    int v = i + len / 2;
                    double p = re[v] * c - im[v] * s, q = re[v] * s + im[v] * c;
                    re[v] = re[i] - p;
                    im[v] = im[i] - q;
                    re[i] += p;
                    im[i] += q;
                }
            }
        }
    }
}
