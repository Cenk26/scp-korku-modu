import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * SCP-469 dosyasının ikinci fotoğrafı: orman toprağında tek bir beyaz tüy, sapının ucunda kurumuş bir damla. Baştan çizilir.
 * Kullanım (scp-korku klasöründe):
 *   java tools/RenderScp469Photo.java build/scp469.png
 *   tools/prepare_photo.ps1 -Source build/scp469.png -Id scp469 -Tone archive
 */
public class RenderScp469Photo {
    static final int W = 1920, H = 1440;
    static final Random R = new Random(469);

    public static void main(String[] args) throws Exception {
        BufferedImage ground = ground();
        BufferedImage shadow = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB), feather = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        feather(pen(shadow), true);
        feather(pen(feather), false);
        Graphics2D g = pen(ground);
        g.drawImage(blur(shadow, 26), 26, 40, null);
        // odak sapta: uca doğru bulanıklaşır
        BufferedImage soft = blur(feather, 7);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double far = Math.max(0, Math.min(1, (x - 0.52 * W + (0.5 * H - y) * 0.6) / (0.45 * W)));
                ground.setRGB(x, y, over(ground.getRGB(x, y), mix(feather.getRGB(x, y), soft.getRGB(x, y), far)));
            }
        }
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double dx = (x - W * 0.47) / (W * 0.62), dy = (y - H * 0.5) / (H * 0.66), v = Math.max(0.12, 1 - 0.62 * (dx * dx + dy * dy)), n = R.nextGaussian() * 7;
                int c = ground.getRGB(x, y);
                out.setRGB(x, y, rgb((c >> 16 & 255) * v + n, (c >> 8 & 255) * v + n, (c & 255) * v + n));
            }
        }
        ImageIO.write(out, "png", new File(args[0]));
    }

    static BufferedImage ground() {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        double[][] a = noise(24, 18), b = noise(96, 72), c = noise(320, 240);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double n = 0.45 * at(a, x, y) + 0.35 * at(b, x, y) + 0.2 * at(c, x, y), k = 22 + 62 * n;
                img.setRGB(x, y, rgb(k * 1.05, k * 0.96, k * 0.82));
            }
        }
        Graphics2D g = pen(img);
        for (int i = 0; i < 2600; i++) { // çam iğneleri ve kuru yaprak kırıkları
            double x = R.nextDouble() * W, y = R.nextDouble() * H, t = R.nextDouble() * Math.PI * 2, l = 40 + R.nextDouble() * 130, bend = R.nextGaussian() * 18;
            int k = 18 + R.nextInt(78);
            g.setColor(new Color(k, (int) (k * 0.86), (int) (k * 0.66), 150));
            g.setStroke(new BasicStroke(2 + R.nextFloat() * 5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            double ex = x + Math.cos(t) * l, ey = y + Math.sin(t) * l;
            g.draw(new QuadCurve2D.Double(x, y, (x + ex) / 2 - Math.sin(t) * bend, (y + ey) / 2 + Math.cos(t) * bend, ex, ey));
        }
        return blur(img, 5);
    }

    /** Sapın üstündeki nokta (t: 0 kök, 1 uç). */
    static Point2D.Double shaft(double t) {
        double x0 = 300, y0 = 1130, x1 = 900, y1 = 860, x2 = 1660, y2 = 300, u = 1 - t;
        return new Point2D.Double(u * u * x0 + 2 * u * t * x1 + t * t * x2, u * u * y0 + 2 * u * t * y1 + t * t * y2);
    }

    static void feather(Graphics2D g, boolean dark) {
        int n = 1500;
        double[] split = {0.33, 0.52, 0.71, 0.86};
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < n; i++) {
                double t = 0.17 + 0.83 * i / n;
                Point2D.Double p = shaft(t), q = shaft(Math.min(1, t + 0.002)), o = shaft(t - 0.002);
                double ax = q.x - o.x, ay = q.y - o.y, d = Math.hypot(ax, ay);
                ax /= d;
                ay /= d;
                double nx = -ay * side, ny = ax * side;
                double body = Math.min(1, (t - 0.16) / 0.10) * Math.pow(Math.max(0, 1 - Math.pow(t, 7)), 0.6);
                double len = (side > 0 ? 215 : 150) * body * (0.97 + R.nextDouble() * 0.05);
                boolean down = t < 0.27; // kökteki hav: dağınık ve ince
                double lean = down ? 0.2 + R.nextDouble() * 0.9 : 0.95 + 0.25 * Math.sin(t * 9), wild = down ? R.nextGaussian() * 60 : R.nextGaussian() * 2.5;
                for (double s : split) if (side > 0 == (s * 100 % 2 < 1)) lean += 0.2 * Math.exp(-Math.pow((t - s) * 90, 2)) * Math.signum(t - s);
                double ex = p.x + nx * len + ax * len * lean + wild, ey = p.y + ny * len + ay * len * lean + wild * 0.6;
                double mx = p.x + nx * len * 0.62 + ax * len * lean * 0.36, my = p.y + ny * len * 0.62 + ay * len * lean * 0.36;
                int k = dark ? 0 : (int) Math.max(120, Math.min(255, 226 + 6 * Math.sin(t * 160 + side) + R.nextGaussian() * 13 - (side < 0 ? 24 : 0) - 26 * Math.sin(t * 5)));
                g.setColor(new Color(k, k, (int) (k * 0.97), dark ? 90 : down ? 70 : 118));
                g.setStroke(new BasicStroke(down ? 1.6F : 3.1F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new QuadCurve2D.Double(p.x, p.y, mx, my, ex, ey));
            }
        }
        for (int i = 0; i < 600; i++) { // sap: kökte kalın ve sarımsı, uçta ince
            double t = i / 600.0;
            Point2D.Double p = shaft(t), q = shaft(t + 1 / 600.0);
            float w = (float) (15 * (1 - t) + 2.2) * (float) Math.min(1, 0.25 + t * 9);
            g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(dark ? new Color(0, 0, 0, 150) : new Color(188, 178, 154));
            g.draw(new Line2D.Double(p.x, p.y, q.x, q.y));
            if (dark) continue;
            g.setStroke(new BasicStroke(w * 0.35F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(244, 238, 222, 210));
            g.draw(new Line2D.Double(p.x - w * 0.16, p.y - w * 0.2, q.x - w * 0.16, q.y - w * 0.2));
        }
        if (dark) return;
        for (int i = 0; i < 70; i++) { // ucunda kurumuş damla
            double t = Math.abs(R.nextGaussian()) * 0.024;
            Point2D.Double p = shaft(t);
            double r = 4 + R.nextDouble() * 7;
            g.setColor(new Color(52 + R.nextInt(22), 12, 9, 190));
            g.fill(new Ellipse2D.Double(p.x - r + R.nextGaussian() * 2, p.y - r + R.nextGaussian() * 2, r * 2, r * 2));
        }
    }

    // ---------------------------------------------------------------- araçlar
    static Graphics2D pen(BufferedImage i) {
        Graphics2D g = i.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    static double[][] noise(int w, int h) {
        double[][] v = new double[h + 2][w + 2];
        for (double[] row : v) for (int i = 0; i < row.length; i++) row[i] = R.nextDouble();
        return v;
    }

    static double at(double[][] v, int x, int y) {
        double fx = (double) x / W * (v[0].length - 2), fy = (double) y / H * (v.length - 2);
        int i = (int) fx, j = (int) fy;
        fx -= i;
        fy -= j;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        return (v[j][i] * (1 - fx) + v[j][i + 1] * fx) * (1 - fy) + (v[j + 1][i] * (1 - fx) + v[j + 1][i + 1] * fx) * fy;
    }

    /** Üç kez kutu bulanıklığı: Gauss'a yakın. */
    static BufferedImage blur(BufferedImage src, int r) {
        int[] px = src.getRGB(0, 0, W, H, null, 0, W);
        double[][] ch = new double[4][W * H];
        for (int i = 0; i < px.length; i++) {
            double a = (px[i] >>> 24) / 255.0;
            ch[0][i] = a;
            for (int c = 0; c < 3; c++) ch[c + 1][i] = (px[i] >> 16 - 8 * c & 255) * a;
        }
        for (double[] c : ch) {
            for (int pass = 0; pass < 3; pass++) {
                box(c, r, W, H, 1, W);
                box(c, r, H, W, W, 1);
            }
        }
        for (int i = 0; i < px.length; i++) {
            double a = Math.max(ch[0][i], 1e-6);
            px[i] = (int) Math.round(Math.min(1, ch[0][i]) * 255) << 24 | rgb(ch[1][i] / a, ch[2][i] / a, ch[3][i] / a) & 0xFFFFFF;
        }
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, W, H, px, 0, W);
        return out;
    }

    static void box(double[] v, int r, int n, int lines, int step, int stride) {
        double[] t = new double[n];
        for (int l = 0; l < lines; l++) {
            int o = l * stride;
            double sum = 0;
            for (int i = -r; i <= r; i++) sum += v[o + Math.max(0, Math.min(n - 1, i)) * step];
            for (int i = 0; i < n; i++) {
                t[i] = sum / (2 * r + 1);
                sum += v[o + Math.min(n - 1, i + r + 1) * step] - v[o + Math.max(0, i - r) * step];
            }
            for (int i = 0; i < n; i++) v[o + i * step] = t[i];
        }
    }

    static int rgb(double r, double g, double b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, v));
    }

    static int mix(int a, int b, double t) {
        int out = 0;
        for (int s = 0; s < 32; s += 8) out |= (int) Math.round((a >>> s & 255) * (1 - t) + (b >>> s & 255) * t) << s;
        return out;
    }

    static int over(int under, int top) {
        double a = (top >>> 24) / 255.0;
        return rgb((under >> 16 & 255) * (1 - a) + (top >> 16 & 255) * a, (under >> 8 & 255) * (1 - a) + (top >> 8 & 255) * a, (under & 255) * (1 - a) + (top & 255) * a);
    }
}
