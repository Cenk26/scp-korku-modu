import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Küçük bir Ogg Vorbis yazıcısı: Minecraft yalnızca .ogg okur, ayrı bir program kurmak gerekmesin diye.
 * Tek blok boyu, floor 1, residue 1 kullanır. Biçim: https://xiph.org/vorbis/doc/Vorbis_I_spec.html
 */
final class OggWriter {
    private static final int RATE = 44100, POSTS = 28, RANGE = 128, MULTIPLIER = 2, PART = 16;
    private static final int[] DIMS = {1, 2, 4, 2, 1, 1}, ENTRIES = {RANGE, 25, 81, 81, 31, 65};

    private static final class Bits {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int cur, n;

        void put(long v, int bits) {
            for (int i = 0; i < bits; i++) {
                cur |= (int) ((v >>> i) & 1) << n;
                if (++n == 8) {
                    out.write(cur);
                    cur = n = 0;
                }
            }
        }

        byte[] done() {
            if (n > 0) out.write(cur);
            cur = n = 0;
            return out.toByteArray();
        }
    }

    private static final class Book {
        final long[] count;
        int[] length, code;

        Book(int entries) {
            count = new long[entries];
            java.util.Arrays.fill(count, 1);
        }

        void build() {
            int n = count.length;
            length = new int[n];
            record Node(long w, int id, Node a, Node b) {
            }
            PriorityQueue<Node> q = new PriorityQueue<>((x, y) -> x.w != y.w ? Long.compare(x.w, y.w) : Integer.compare(x.id, y.id));
            for (int i = 0; i < n; i++) q.add(new Node(count[i], i, null, null));
            int id = n;
            while (q.size() > 1) {
                Node a = q.poll(), b = q.poll();
                q.add(new Node(a.w + b.w, id++, a, b));
            }
            List<Object[]> stack = new ArrayList<>();
            stack.add(new Object[]{q.poll(), 0});
            while (!stack.isEmpty()) {
                Object[] top = stack.remove(stack.size() - 1);
                Node node = (Node) top[0];
                int depth = (Integer) top[1];
                if (node.a == null) length[node.id] = depth;
                else {
                    stack.add(new Object[]{node.a, depth + 1});
                    stack.add(new Object[]{node.b, depth + 1});
                }
            }
            // Sırayla en soldaki boş kod verilir
            code = new int[n];
            int[] free = new int[33];
            for (int i = 1; i <= length[0]; i++) free[i] = 1 << (32 - i);
            for (int i = 1; i < n; i++) {
                int z = length[i];
                while (z > 0 && free[z] == 0) z--;
                if (z == 0) throw new IllegalStateException("kod ağacı bozuk");
                int res = free[z];
                free[z] = 0;
                code[i] = res;
                for (int y = length[i]; y > z; y--) free[y] = res + (1 << (32 - y));
            }
        }

        void put(Bits b, int entry) {
            for (int i = 0; i < length[entry]; i++) b.put((code[entry] >>> (31 - i)) & 1, 1);
        }
    }

    private final int n, channels;
    private final int[] postX = new int[POSTS + 2], low = new int[POSTS + 2], high = new int[POSTS + 2], sorted;
    private final Book[] books = new Book[ENTRIES.length];
    private final double[] window, twiddleCos, twiddleSin;

    private OggWriter(int blockSize, int channels) {
        this.n = blockSize / 2;
        this.channels = channels;
        for (int i = 0; i < books.length; i++) books[i] = new Book(ENTRIES[i]);
        window = new double[blockSize];
        for (int i = 0; i < blockSize; i++) {
            double s = Math.sin((i + 0.5) / blockSize * Math.PI);
            window[i] = Math.sin(Math.PI / 2 * s * s);
        }
        twiddleCos = new double[blockSize];
        twiddleSin = new double[blockSize];
        for (int i = 0; i < blockSize; i++) {
            twiddleCos[i] = Math.cos(2 * Math.PI * i / blockSize);
            twiddleSin[i] = -Math.sin(2 * Math.PI * i / blockSize);
        }
        // Floor noktaları: düşük frekansta sık, yüksekte seyrek
        int[] xs = new int[POSTS];
        int prev = 0;
        for (int i = 0; i < POSTS; i++) {
            int x = (int) Math.round(n * (Math.exp(4.0 * (i + 1) / (POSTS + 1)) - 1) / (Math.exp(4.0) - 1));
            prev = xs[i] = Math.max(prev + 1, x);
        }
        postX[0] = 0;
        postX[1] = n;
        int[] at = {2};
        bisect(xs, 0, POSTS - 1, at);
        for (int i = 2; i < POSTS + 2; i++) {
            int l = 0, h = 1;
            for (int j = 0; j < i; j++) {
                if (postX[j] < postX[i] && postX[j] > postX[l]) l = j;
                if (postX[j] > postX[i] && postX[j] < postX[h]) h = j;
            }
            low[i] = l;
            high[i] = h;
        }
        sorted = java.util.stream.IntStream.range(0, POSTS + 2).boxed()
                .sorted((a, b) -> Integer.compare(postX[a], postX[b])).mapToInt(Integer::intValue).toArray();
    }

    private void bisect(int[] xs, int a, int b, int[] at) {
        if (a > b) return;
        int m = (a + b) / 2;
        postX[at[0]++] = xs[m];
        bisect(xs, a, m - 1, at);
        bisect(xs, m + 1, b, at);
    }

    /** X[k] = 4/N * toplam x[i] cos(2pi/N (i + 1/2 + N/4)(k + 1/2)), FFT ile. */
    private double[] mdct(double[] x) {
        int size = n * 2;
        double[] re = new double[size], im = new double[size];
        for (int i = 0; i < size; i++) {
            double a = -Math.PI * i / size;
            re[i] = x[i] * Math.cos(a);
            im[i] = x[i] * Math.sin(a);
        }
        for (int i = 1, j = 0; i < size; i++) {
            int bit = size >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= size; len <<= 1) {
            int step = size / len;
            for (int i = 0; i < size; i += len) {
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = a + len / 2;
                    double wr = twiddleCos[k * step], wi = twiddleSin[k * step];
                    double tr = re[b] * wr - im[b] * wi, ti = re[b] * wi + im[b] * wr;
                    re[b] = re[a] - tr; im[b] = im[a] - ti;
                    re[a] += tr; im[a] += ti;
                }
            }
        }
        double[] out = new double[n];
        double n0 = 0.5 + size / 4.0;
        for (int k = 0; k < n; k++) {
            double a = -2 * Math.PI / size * n0 * (k + 0.5);
            out[k] = 4.0 / size * (re[k] * Math.cos(a) - im[k] * Math.sin(a));
        }
        return out;
    }

    private static int point(int x0, int y0, int x1, int y1, int x) {
        int dy = y1 - y0, off = Math.abs(dy) * (x - x0) / (x1 - x0);
        return dy < 0 ? y0 - off : y0 + off;
    }

    private static final class Packet {
        int[][] floor, q, cls;
    }

    private Packet analyse(double[][] block, double snr) {
        Packet p = new Packet();
        p.floor = new int[channels][];
        p.q = new int[channels][];
        p.cls = new int[channels][];
        for (int c = 0; c < channels; c++) {
            double[] w = new double[n * 2];
            for (int i = 0; i < w.length; i++) w[i] = block[c][i] * window[i];
            double[] spec = mdct(w);

            // Her noktada çevresindeki ortalama seviyenin biraz altı
            int[] target = new int[POSTS + 2];
            for (int s = 0; s < sorted.length; s++) {
                int a = s == 0 ? 0 : (postX[sorted[s - 1]] + postX[sorted[s]]) / 2;
                int b = s == sorted.length - 1 ? n : (postX[sorted[s]] + postX[sorted[s + 1]] + 1) / 2;
                a = Math.max(0, Math.min(a, n - 2));
                b = Math.max(a + 2, Math.min(n, b + 1));
                double sum = 0;
                for (int k = a; k < Math.min(n, b); k++) sum += spec[k] * spec[k];
                double freq = (double) postX[sorted[s]] / n * RATE / 2;
                double db = 10 * Math.log10(sum / (b - a) + 1e-14) - snr + (freq > 9000 ? 5 : 0);
                db = Math.max(db, freq > 15000 ? -80 : -100);
                target[sorted[s]] = Math.max(0, Math.min(RANGE - 1, (int) Math.round((255 + db / 0.546875) / MULTIPLIER)));
            }
            int[] fin = new int[POSTS + 2], val = new int[POSTS + 2];
            boolean[] used = new boolean[POSTS + 2];
            fin[0] = val[0] = target[0];
            fin[1] = val[1] = target[1];
            used[0] = used[1] = true;
            for (int i = 2; i < POSTS + 2; i++) {
                int pred = point(postX[low[i]], fin[low[i]], postX[high[i]], fin[high[i]], postX[i]);
                int highroom = RANGE - pred, lowroom = pred, half = Math.min(highroom, lowroom), d = target[i] - pred;
                fin[i] = target[i];
                if (d == 0) continue;
                if (d < 0) val[i] = -d <= half ? -2 * d - 1 : highroom - 1 - d;
                else val[i] = d < half ? 2 * d : d + lowroom;
                used[i] = used[low[i]] = used[high[i]] = true;
            }
            double[] curve = new double[n];
            int lx = 0, ly = fin[0] * MULTIPLIER;
            for (int s = 1; s < sorted.length; s++) {
                int i = sorted[s];
                if (!used[i]) continue;
                int hx = postX[i], hy = fin[i] * MULTIPLIER;
                line(curve, lx, ly, hx, hy);
                lx = hx;
                ly = hy;
            }
            int[] q = new int[n], cls = new int[n / PART];
            for (int k = 0; k < n; k++) q[k] = (int) Math.max(-1000, Math.min(1000, Math.round(spec[k] / curve[k])));
            for (int b = 0; b < cls.length; b++) {
                int max = 0;
                for (int k = 0; k < PART; k++) max = Math.max(max, Math.abs(q[b * PART + k]));
                cls[b] = max == 0 ? 0 : max <= 1 ? 1 : max <= 4 ? 2 : max <= 15 ? 3 : 4;
            }
            p.floor[c] = val;
            p.q[c] = q;
            p.cls[c] = cls;
        }
        return p;
    }

    private void line(double[] out, int x0, int y0, int x1, int y1) {
        int dy = y1 - y0, adx = x1 - x0, ady = Math.abs(dy), base = dy / adx, sy = dy < 0 ? base - 1 : base + 1, y = y0, err = 0;
        ady -= Math.abs(base) * adx;
        for (int x = x0; x < x1; x++) {
            if (x > x0) {
                err += ady;
                if (err >= adx) {
                    err -= adx;
                    y += sy;
                } else y += base;
            }
            if (x < n) out[x] = Math.exp(Math.log(1.0649863e-07) * (255 - y) / 255.0);
        }
    }

    /** Paketi yazar; bits null ise yalnızca kod kitaplarının sayımını yapar. */
    private void emit(Packet p, Bits bits) {
        if (bits != null) bits.put(0, 1);
        for (int c = 0; c < channels; c++) {
            if (bits != null) {
                bits.put(1, 1);
                bits.put(p.floor[c][0], 7);
                bits.put(p.floor[c][1], 7);
            }
            for (int i = 2; i < POSTS + 2; i++) sym(bits, 0, p.floor[c][i]);
        }
        int parts = n / PART;
        for (int pass = 0; pass < 2; pass++) {
            for (int b = 0; b < parts; b += 2) {
                if (pass == 0) for (int c = 0; c < channels; c++) sym(bits, 1, p.cls[c][b] * 5 + p.cls[c][b + 1]);
                for (int s = b; s < b + 2; s++) {
                    for (int c = 0; c < channels; c++) {
                        int cls = p.cls[c][s];
                        int[] q = p.q[c];
                        int o = s * PART;
                        if (pass == 0 && cls == 1) {
                            for (int k = 0; k < PART; k += 4) {
                                sym(bits, 2, q[o + k] + 1 + 3 * (q[o + k + 1] + 1) + 9 * (q[o + k + 2] + 1) + 27 * (q[o + k + 3] + 1));
                            }
                        } else if (pass == 0 && cls == 2) {
                            for (int k = 0; k < PART; k += 2) sym(bits, 3, q[o + k] + 4 + 9 * (q[o + k + 1] + 4));
                        } else if (pass == 0 && cls == 3) {
                            for (int k = 0; k < PART; k++) sym(bits, 4, q[o + k] + 15);
                        } else if (cls == 4) {
                            for (int k = 0; k < PART; k++) {
                                int coarse = Math.floorDiv(q[o + k] + 15, 31);
                                if (pass == 0) sym(bits, 5, coarse + 32);
                                else sym(bits, 4, q[o + k] - coarse * 31 + 15);
                            }
                        }
                    }
                }
            }
        }
    }

    private void sym(Bits bits, int book, int entry) {
        if (bits == null) books[book].count[entry]++;
        else books[book].put(bits, entry);
    }

    private static void magic(Bits b, int type) {
        b.put(type, 8);
        for (char ch : "vorbis".toCharArray()) b.put(ch, 8);
    }

    private static long packed(int v) {
        return (v < 0 ? 0x80000000L : 0) | (788L << 21) | Math.abs(v);
    }

    private byte[] setup() {
        Bits b = new Bits();
        magic(b, 5);
        b.put(books.length - 1, 8);
        int[][] lookup = {null, null, {-1, 1, 3}, {-4, 1, 9}, {-15, 1, 31}, {-32 * 31, 31, 65}};
        for (int i = 0; i < books.length; i++) {
            b.put(0x564342, 24);
            b.put(DIMS[i], 16);
            b.put(ENTRIES[i], 24);
            b.put(0, 2);
            for (int l : books[i].length) b.put(l - 1, 5);
            if (lookup[i] == null) {
                b.put(0, 4);
                continue;
            }
            b.put(1, 4);
            b.put(packed(lookup[i][0]), 32);
            b.put(packed(lookup[i][1]), 32);
            b.put(7 - 1, 4);
            b.put(0, 1);
            for (int v = 0; v < lookup[i][2]; v++) b.put(v, 7);
        }
        b.put(0, 6);
        b.put(0, 16);
        // floor
        b.put(0, 6);
        b.put(1, 16);
        b.put(POSTS / 4, 5);
        for (int i = 0; i < POSTS / 4; i++) b.put(0, 4);
        b.put(3, 3);
        b.put(0, 2);
        b.put(1, 8);
        b.put(MULTIPLIER - 1, 2);
        int rangeBits = Integer.numberOfTrailingZeros(n);
        b.put(rangeBits, 4);
        for (int i = 2; i < POSTS + 2; i++) b.put(postX[i], rangeBits);
        // residue
        b.put(0, 6);
        b.put(1, 16);
        b.put(0, 24);
        b.put(n, 24);
        b.put(PART - 1, 24);
        b.put(4, 6);
        b.put(1, 8);
        int[] cascade = {0, 1, 1, 1, 3};
        for (int c : cascade) {
            b.put(c, 3);
            b.put(0, 1);
        }
        for (int book : new int[]{2, 3, 4, 5, 4}) b.put(book, 8);
        // mapping
        b.put(0, 6);
        b.put(0, 16);
        b.put(0, 1);
        b.put(0, 1);
        b.put(0, 2);
        b.put(0, 8);
        b.put(0, 8);
        b.put(0, 8);
        // mode
        b.put(0, 6);
        b.put(0, 1);
        b.put(0, 16);
        b.put(0, 16);
        b.put(0, 8);
        b.put(1, 1);
        return b.done();
    }

    private static final int[] CRC = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int r = i << 24;
            for (int k = 0; k < 8; k++) r = (r << 1) ^ (r < 0 ? 0x04c11db7 : 0);
            CRC[i] = r;
        }
    }

    private int pageNo;

    private void page(ByteArrayOutputStream out, List<byte[]> packets, long granule, int flags) {
        Bits b = new Bits();
        for (char ch : "OggS".toCharArray()) b.put(ch, 8);
        b.put(0, 8);
        b.put(flags, 8);
        b.put(granule, 64);
        b.put(0x5C9009, 32);
        b.put(pageNo++, 32);
        b.put(0, 32);
        int segments = packets.stream().mapToInt(p -> p.length / 255 + 1).sum();
        b.put(segments, 8);
        for (byte[] p : packets) {
            for (int i = 0; i < p.length / 255; i++) b.put(255, 8);
            b.put(p.length % 255, 8);
        }
        for (byte[] p : packets) b.out.writeBytes(p);
        byte[] data = b.done();
        int crc = 0;
        for (byte d : data) crc = (crc << 8) ^ CRC[((crc >>> 24) ^ d) & 255];
        for (int i = 0; i < 4; i++) data[22 + i] = (byte) (crc >>> (8 * i));
        out.writeBytes(data);
    }

    /**
     * @param blockSize kısa sert seslerde 512, sürekli seslerde 2048
     * @param loop      true ise başı ve sonu kusursuz birleşir; uzunluk blockSize/2'nin katı olmalı
     */
    static void write(Path file, double[][] pcm, int blockSize, double snr, boolean loop) throws IOException {
        OggWriter w = new OggWriter(blockSize, pcm.length);
        int length = pcm[0].length, n = w.n;
        if (loop && length % n != 0) throw new IllegalArgumentException("döngü boyu " + n + " katı olmalı");
        int packets = (length + n - 1) / n + 1;
        List<Packet> list = new ArrayList<>();
        for (int k = 0; k < packets; k++) {
            double[][] block = new double[pcm.length][n * 2];
            for (int c = 0; c < pcm.length; c++) {
                for (int i = 0; i < n * 2; i++) {
                    int at = (k - 1) * n + i;
                    if (loop) at = Math.floorMod(at, length);
                    if (at >= 0 && at < length) block[c][i] = pcm[c][at];
                }
            }
            Packet p = w.analyse(block, snr);
            w.emit(p, null);
            list.add(p);
        }
        for (Book b : w.books) b.build();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Bits id = new Bits();
        magic(id, 1);
        id.put(0, 32);
        id.put(pcm.length, 8);
        id.put(RATE, 32);
        id.put(0, 32);
        id.put(0, 32);
        id.put(0, 32);
        int log = Integer.numberOfTrailingZeros(blockSize);
        id.put(log, 4);
        id.put(log, 4);
        id.put(1, 1);
        w.page(out, List.of(id.done()), 0, 2);
        Bits comment = new Bits();
        magic(comment, 3);
        byte[] vendor = "scpkorku".getBytes(StandardCharsets.UTF_8);
        comment.put(vendor.length, 32);
        for (byte v : vendor) comment.put(v, 8);
        comment.put(0, 32);
        comment.put(1, 1);
        w.page(out, List.of(comment.done(), w.setup()), 0, 0);

        List<byte[]> pending = new ArrayList<>();
        int segments = 0;
        for (int k = 0; k < packets; k++) {
            Bits b = new Bits();
            w.emit(list.get(k), b);
            byte[] data = b.done();
            int need = data.length / 255 + 1;
            if (segments + need > 200 && !pending.isEmpty()) {
                w.page(out, pending, (long) (k - 1) * n, 0);
                pending.clear();
                segments = 0;
            }
            pending.add(data);
            segments += need;
        }
        w.page(out, pending, length, 4);
        Files.createDirectories(file.getParent());
        Files.write(file, out.toByteArray());
    }
}
