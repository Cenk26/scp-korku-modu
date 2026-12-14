import java.io.IOException;
import java.util.Random;

/**
 * SCP-1861 için kanlı yağmur müziği; hesaplanarak üretilir, hazır kayıt kullanılmaz. Ezgi özgündür.
 * Seçilmeyen üç parça (koro, sonar, yaylılar) muzik-secenekleri/scp1861 klasöründe.
 * Kullanım (scp-korku klasöründe):
 *   javac -d build/tools tools/OggWriter.java tools/GenerateSounds.java tools/GenerateScp1861Sounds.java tools/GenerateScp1861Music.java
 *   java -cp build/tools GenerateScp1861Music src/main/resources/assets/scpkorku/sounds/scp1861
 *
 * <p>Parçanın sonuna baştaki 8 sn yeniden çalınır; GenerateSounds.endless ikisini
 * birbirine karıştırıp kesintisiz döndürür.</p>
 */
public final class GenerateScp1861Music extends Sounds1861Base {
    private static final double SEAM = GenerateSounds.SEAM;
    /** Döngünün boyu (dikiş hariç). */
    private static final double LOOP = 64;

    public static void main(String[] args) throws IOException {
        gramophone(args[0]);
    }

    private static double[] track() {
        return GenerateSounds.buf(LOOP + SEAM);
    }

    /** Olayı hem yerinde hem, dikişe düşüyorsa, döngünün sonunda çalar. */
    private static void place(double[] to, double[] sound, double at, double gain) {
        GenerateSounds.mix(to, sound, at, gain);
        GenerateSounds.mix(to, sound, at + LOOP, gain);
    }

    /** Döngüyle uyumlu yavaş dalga: LOOP içinde tam sayı kadar döner. */
    private static double wave(double t, int cycles, double phase) {
        return Math.sin(TAU * (cycles * t / LOOP + phase));
    }

    /** Akordeon dili: hafif akortsuz iki ses, körükle açılıp kapanır. */
    private static double[] reed(double midi, double seconds) {
        double[] o = GenerateSounds.buf(seconds + 0.25);
        double f = GenerateSounds.hz(midi), a = GenerateSounds.rnd.nextDouble(), b = GenerateSounds.rnd.nextDouble();
        for (int i = 0; i < o.length; i++) {
            double t = (double) i / RATE;
            a += f * 0.9975 / RATE;
            b += f * 1.0035 / RATE;
            a -= Math.floor(a);
            b -= Math.floor(b);
            double e = GenerateSounds.ramp(t, 0, 0.09) * (1 - GenerateSounds.ramp(t, seconds - 0.05, seconds + 0.22));
            o[i] = ((a < 0.32 ? 1 : -0.47) + (b < 0.32 ? 1 : -0.47)) * 0.5 * e * (1 - 0.25 * t / (seconds + 0.25));
        }
        return o;
    }

    /** Denizaltının içinden, eski bir gramofonda çalan ağır bir denizci valsi. Plak aşınmış, devri oynuyor. */
    private static void gramophone(String dir) throws IOException {
        GenerateSounds.rnd = new Random(1861);
        double beat = LOOP / 72; // 24 ölçü, 3/4
        double[] clean = track();
        // Re minör; {nota, vuruş}. 0 = sus.
        int[][] tune = {
                {69, 2}, {74, 1}, {77, 2}, {76, 1}, {74, 3}, {69, 3}, {70, 2}, {74, 1}, {79, 2}, {77, 1}, {76, 3}, {0, 3},
                {69, 2}, {73, 1}, {76, 2}, {79, 1}, {77, 2}, {76, 1}, {74, 3}, {70, 2}, {69, 1}, {67, 2}, {64, 1}, {65, 3}, {0, 3},
                {77, 2}, {79, 1}, {81, 2}, {77, 1}, {79, 2}, {77, 1}, {74, 3}, {70, 1}, {74, 1}, {73, 1}, {69, 2}, {73, 1}, {74, 3}, {0, 3}};
        double at = 0;
        for (int[] n : tune) {
            if (n[0] > 0) place(clean, reed(n[0], n[1] * beat * 0.94), at * beat, 0.5);
            at += n[1];
        }
        // Eşlik: bas - akor - akor
        int[][] chords = {{50, 65, 69}, {50, 65, 69}, {50, 62, 65}, {50, 62, 65}, {43, 62, 70}, {43, 62, 70}, {45, 61, 67}, {45, 61, 67},
                {45, 61, 64}, {45, 64, 67}, {50, 62, 69}, {50, 62, 65}, {43, 58, 62}, {45, 61, 64}, {50, 62, 65}, {50, 62, 65},
                {53, 65, 69}, {53, 65, 69}, {43, 62, 67}, {43, 62, 70}, {43, 58, 62}, {45, 61, 64}, {50, 62, 65}, {50, 62, 65}};
        for (int bar = 0; bar < chords.length; bar++) {
            int[] c = chords[bar];
            place(clean, reed(c[0], beat * 0.8), bar * 3 * beat, 0.42);
            for (int k = 1; k <= 2; k++) {
                for (int v = 1; v <= 2; v++) place(clean, reed(c[v], beat * 0.42), (bar * 3 + k) * beat, 0.17);
            }
        }
        // Devri oynayan plak: okuma yeri ileri geri kayar, iki yerde tökezler.
        double[] worn = new double[clean.length];
        for (int i = 0; i < worn.length; i++) {
            double t = (double) i / RATE, m = t % LOOP;
            double lag = 0.030 + 0.0035 * Math.sin(TAU * t * 82 / LOOP) + 0.012 * wave(t, 5, 0.2)
                    + 0.16 * GenerateSounds.bump(m, 27.5, 1.1) + 0.22 * GenerateSounds.bump(m, 53.5, 1.5);
            double p = i - lag * RATE;
            int j = (int) Math.floor(p);
            if (j >= 0 && j + 1 < clean.length) worn[i] = clean[j] + (clean[j + 1] - clean[j]) * (p - j);
        }
        // Huni: yalnızca orta sesler geçer.
        double[] horn = GenerateSounds.highpass(GenerateSounds.lowpass(GenerateSounds.lowpass(worn, 1900), 2400), 380);
        double[] ring = GenerateSounds.band(worn, t -> 1150, 3);
        double[] dry = track(), send = track();
        double[] dust = GenerateSounds.band(GenerateSounds.hiss(LOOP + SEAM), t -> 2600, 0.8);
        for (int i = 0; i < dry.length; i++) {
            double v = Math.tanh((horn[i] + ring[i] * 0.8) * 1.4);
            double near = 0.75 + 0.25 * wave((double) i / RATE, 2, 0.1);
            dry[i] = v * 0.20 * near + dust[i] * 0.030;
            send[i] = v * 0.42;
        }
        // Çizik: her turda aynı yerde tıklar.
        for (double t = 0.2; t < LOOP; t += LOOP / 82) place(dry, GenerateSounds.hit(0.02, 1900, 1, 0.002, 3100, 0.6, 0.001), t, 0.10);
        for (int k = 0; k < 260; k++) {
            place(dry, GenerateSounds.hit(0.01, GenerateSounds.range(1500, 5000), 1, 0.0007), GenerateSounds.range(0, LOOP - 0.1),
                    0.12 * Math.pow(GenerateSounds.rnd.nextDouble(), 3));
        }
        GenerateSounds.drone(dry, GenerateSounds.hz(26), 0.035, 170, -20, LOOP + SEAM + 20, 8);
        GenerateSounds.endless(dir, "music", dry, send, 0.93, 0.45, 1.0);
    }
}
