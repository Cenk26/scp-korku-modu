package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * HMS Wintersheimer'ın gövdesi: B sınıfı bir denizaltı (1900'lerin başı). Kutulardan değil, kesitlerden örülür.
 * Birim bloktur; y = 0 su yüzeyi, +z baş taraf. Kaplamadaki bölgeler {@code generate_assets.py} içindeki
 * {@code submarine()} ile aynıdır (256 x 256).
 */
final class SubmarineMesh {
    private record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {}

    /** Kaplama bölgesi, piksel. */
    private record Region(float u0, float v0, float u1, float v1) {
        float u(float t) {
            return (u0 + (u1 - u0) * t) / 256.0F;
        }

        float v(float t) {
            return (v0 + (v1 - v0) * t) / 256.0F;
        }
    }

    private static final Region HULL = new Region(0, 0, 128, 128);
    private static final Region DECK = new Region(128, 0, 192, 64);
    private static final Region STEEL = new Region(128, 64, 192, 128);
    private static final Region TOWER = new Region(0, 128, 256, 208);
    private static final Region BRASS = new Region(192, 0, 224, 32);
    private static final Region HATCH = new Region(192, 64, 256, 128);
    private static final Region LAMP = new Region(224, 0, 256, 32);

    private static final int SIDES = 16;
    private static final float TOWER_BASE = 1.15F, TOWER_TOP = 3.9F, TOWER_Z = 0.1F;

    private final List<Vertex> vertices = new ArrayList<>();

    SubmarineMesh() {
        hull();
        casing();
        tower();
        steps();
        fittings();
    }

    void render(PoseStack pose, VertexConsumer out, int light) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (Vertex v : vertices) {
            out.vertex(m, v.x, v.y, v.z).color(255, 255, 255, 255).uv(v.u, v.v)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, v.nx, v.ny, v.nz).endVertex();
        }
    }

    // ------------------------------------------------------------------ gövde

    /** Gövdenin z konumundaki kalınlığı, 0-1: baş küt, kıç uzun uzun incelir. */
    private static float girth(float z) {
        float t = z > 0 ? z / 14.0F : -z / 15.0F;
        float p = z > 0 ? 3.0F : 2.0F;
        return Mth.sqrt(Math.max(0.0F, 1.0F - (float) Math.pow(t, p)));
    }

    private static Vertex hullPoint(float z, int side) {
        float a = Mth.TWO_PI * side / SIDES;
        float k = girth(z);
        float x = Mth.sin(a) * 2.2F * k, y = -0.95F + Mth.cos(a) * 1.75F * k;
        // Kalınlık azalırken yüzey başa ya da kıça bakar.
        float slope = (girth(z - 0.2F) - girth(z + 0.2F)) / 0.4F * 2.0F;
        return new Vertex(x, y, z, 0, 0, Mth.sin(a), Mth.cos(a), slope);
    }

    private void hull() {
        for (int i = -15; i < 14; i++) {
            float u0 = Math.floorMod(i, 4) / 4.0F, u1 = u0 + 0.25F;
            for (int s = 0; s < SIDES; s++) {
                // Kaplama üstten alta iner; iki yan da aynısını kullanır.
                float v0 = 1.0F - Math.abs(1.0F - s * 2.0F / SIDES), v1 = 1.0F - Math.abs(1.0F - (s + 1) * 2.0F / SIDES);
                add(hullPoint(i, s), HULL, u0, v0);
                add(hullPoint(i, s + 1), HULL, u0, v1);
                add(hullPoint(i + 1, s + 1), HULL, u1, v1);
                add(hullPoint(i + 1, s), HULL, u1, v0);
            }
        }
    }

    private static float casingWidth(float z) {
        float t = Math.abs(z) / 13.5F;
        return 1.2F * Mth.sqrt(Math.max(0.0F, 1.0F - t * t * t * t)) + 0.06F;
    }

    /** Gövdenin üstündeki dar, düz güverte. */
    private void casing() {
        float top = 1.15F, bottom = -0.2F;
        for (int i = 0; i < 18; i++) {
            float z = -13.5F + i * 1.5F, z1 = z + 1.5F, w0 = casingWidth(z), w1 = casingWidth(z1);
            quad(DECK, 0, 1, 0,
                    -w0, top, z, 0.5F - w0 / 2.6F, 0, -w1, top, z1, 0.5F - w1 / 2.6F, 0.75F,
                    w1, top, z1, 0.5F + w1 / 2.6F, 0.75F, w0, top, z, 0.5F + w0 / 2.6F, 0);
            for (int s = -1; s <= 1; s += 2) {
                quad(STEEL, s, 0, 0,
                        s * w0, top, z, 0, 0, s * w0, bottom, z, 0, 0.6F,
                        s * w1, bottom, z1, 0.75F, 0.6F, s * w1, top, z1, 0.75F, 0);
            }
        }
    }

    // ------------------------------------------------------------------ kule

    /** Kulenin çevresi: yanları düz, önü ve arkası yuvarlak. t = 0-1 çevre boyunca; {x, z, nx, nz}. */
    private static float[] towerPoint(float t) {
        float r = 0.95F, straight = 2.1F, half = straight / 2, arc = Mth.PI * r;
        float d = t * 2 * (straight + arc);
        if (d < straight) return new float[]{r, TOWER_Z - half + d, 1, 0};
        d -= straight;
        if (d < arc) {
            float a = d / r;
            return new float[]{Mth.cos(a) * r, TOWER_Z + half + Mth.sin(a) * r, Mth.cos(a), Mth.sin(a)};
        }
        d -= arc;
        if (d < straight) return new float[]{-r, TOWER_Z + half - d, -1, 0};
        float a = (d - straight) / r;
        return new float[]{-Mth.cos(a) * r, TOWER_Z - half - Mth.sin(a) * r, -Mth.cos(a), -Mth.sin(a)};
    }

    private void tower() {
        int n = 32;
        float rim = 1.07F, y0 = TOWER_BASE - 0.3F, up = TOWER_TOP + 0.04F, down = TOWER_TOP - 0.14F;
        for (int i = 0; i < n; i++) {
            float t0 = (float) i / n, t1 = (float) (i + 1) / n;
            float u0 = 1.0F - t0, u1 = 1.0F - t1; // Çevre sağdan sola döner; ters çevrilmezse gemi adı aynadaki gibi görünür.
            float[] a = towerPoint(t0), b = towerPoint(i + 1 == n ? 0.0F : t1);
            add(new Vertex(a[0], TOWER_TOP, a[1], 0, 0, a[2], 0, a[3]), TOWER, u0, 0);
            add(new Vertex(a[0], y0, a[1], 0, 0, a[2], 0, a[3]), TOWER, u0, 1);
            add(new Vertex(b[0], y0, b[1], 0, 0, b[2], 0, b[3]), TOWER, u1, 1);
            add(new Vertex(b[0], TOWER_TOP, b[1], 0, 0, b[2], 0, b[3]), TOWER, u1, 0);
            // Üstü: ortadan çevreye dilimler
            quad(DECK, 0, 1, 0,
                    0, TOWER_TOP, TOWER_Z, 0.5F, 0.5F, a[0], TOWER_TOP, a[1], 0.5F + a[0] / 4.5F, 0.5F + a[1] / 4.5F,
                    b[0], TOWER_TOP, b[1], 0.5F + b[0] / 4.5F, 0.5F + b[1] / 4.5F, 0, TOWER_TOP, TOWER_Z, 0.5F, 0.5F);
            // Tepedeki kalın bilezik
            float ax = a[0] * rim, az = (a[1] - TOWER_Z) * rim + TOWER_Z, bx = b[0] * rim, bz = (b[1] - TOWER_Z) * rim + TOWER_Z;
            float u = (i % 8) / 8.0F;
            add(new Vertex(ax, up, az, 0, 0, a[2], 0, a[3]), STEEL, u, 0);
            add(new Vertex(ax, down, az, 0, 0, a[2], 0, a[3]), STEEL, u, 0.1F);
            add(new Vertex(bx, down, bz, 0, 0, b[2], 0, b[3]), STEEL, u + 0.125F, 0.1F);
            add(new Vertex(bx, up, bz, 0, 0, b[2], 0, b[3]), STEEL, u + 0.125F, 0);
            quad(STEEL, 0, 1, 0, a[0] * 0.94F, up, a[1], 0, 0, ax, up, az, 0, 0.05F, bx, up, bz, 0.1F, 0.05F, b[0] * 0.94F, up, b[1], 0.1F, 0);
        }
        // Kapak: kulenin üstünde yuvarlak, çarklı
        cylinder(0, TOWER_TOP, -0.15F, 0.62F, 0.2F, 16, STEEL, HATCH);
        cylinder(0, TOWER_TOP + 0.2F, -0.15F, 0.05F, 0.16F, 6, BRASS, BRASS);
        ring(0, TOWER_TOP + 0.34F, -0.15F, 0.30F, 0.035F);
    }

    /** Kulenin arkasından tırmanılan basamaklar; SubmarineEntity'deki kutularla aynı yerde. */
    private void steps() {
        float[][] s = {{-3.4F, -2.9F, 1.65F}, {-2.9F, -2.7F, 2.1F}, {-2.7F, -2.5F, 2.6F}, {-2.5F, -2.2F, 3.1F}, {-2.2F, -1.9F, 3.6F}};
        for (float[] a : s) {
            box(-0.55F, a[2] - 0.08F, a[0], 0.55F, a[2], a[1] + 0.06F, DECK);
            for (int side = -1; side <= 1; side += 2) {
                box(side * 0.55F - 0.04F, 1.0F, a[0], side * 0.55F + 0.04F, a[2] + 0.02F, a[0] + 0.07F, STEEL);
            }
        }
        box(-0.55F, 1.1F, -1.95F, 0.55F, 3.55F, -0.9F, STEEL);
    }

    private void fittings() {
        // Periskoplar
        cylinder(0.0F, TOWER_TOP, 0.75F, 0.09F, 2.5F, 8, STEEL, STEEL);
        box(-0.13F, TOWER_TOP + 2.4F, 0.6F, 0.13F, TOWER_TOP + 2.66F, 0.93F, STEEL);
        cylinder(0.32F, TOWER_TOP, 0.55F, 0.05F, 1.7F, 6, STEEL, STEEL);
        // Öndeki ışıldak
        cylinder(0.0F, TOWER_TOP, 1.12F, 0.06F, 0.3F, 6, STEEL, STEEL);
        box(-0.2F, TOWER_TOP + 0.25F, 0.95F, 0.2F, TOWER_TOP + 0.65F, 1.3F, BRASS);
        quad(LAMP, 0, 0, 1,
                -0.16F, TOWER_TOP + 0.61F, 1.31F, 0, 0, -0.16F, TOWER_TOP + 0.29F, 1.31F, 0, 1,
                0.16F, TOWER_TOP + 0.29F, 1.31F, 1, 1, 0.16F, TOWER_TOP + 0.61F, 1.31F, 1, 0);
        // Pirinç çan: kulenin önündeki askıda
        box(-0.04F, 3.1F, 1.95F, 0.04F, 3.18F, 2.45F, STEEL);
        bell(0.0F, 3.08F, 2.38F);
        // Baş ve kıç dümen kanatları
        box(1.5F, -0.55F, 9.2F, 3.1F, -0.43F, 10.6F, STEEL);
        box(-3.1F, -0.55F, 9.2F, -1.5F, -0.43F, 10.6F, STEEL);
        box(0.6F, -1.0F, -13.6F, 2.2F, -0.88F, -12.4F, STEEL);
        box(-2.2F, -1.0F, -13.6F, -0.6F, -0.88F, -12.4F, STEEL);
        box(-0.07F, -2.4F, -15.6F, 0.07F, 0.75F, -14.2F, STEEL);
        // Güverte babaları ve korkuluk
        for (float z : new float[]{-11.0F, -7.0F, 7.0F, 10.5F}) {
            for (int s = -1; s <= 1; s += 2) cylinder(s * 0.55F, 1.15F, z, 0.1F, 0.22F, 8, STEEL, STEEL);
        }
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 4; i++) {
                float z = 2.6F + i * 1.1F;
                box(s * 0.98F - 0.025F, 1.1F, z, s * 0.98F + 0.025F, 1.95F, z + 0.05F, STEEL);
            }
            box(s * 0.98F - 0.02F, 1.92F, 2.6F, s * 0.98F + 0.02F, 1.97F, 5.95F, STEEL);
        }
        // Periskoptan başa ve kıça inen teller
        wire(0, TOWER_TOP + 2.3F, 0.75F, 0, 1.2F, 13.0F);
        wire(0, TOWER_TOP + 2.3F, 0.75F, 0, 1.2F, -12.8F);
    }

    private void bell(float x, float y, float z) {
        float[] radius = {0.06F, 0.13F, 0.16F, 0.18F, 0.26F}, down = {0.0F, 0.05F, 0.2F, 0.3F, 0.4F};
        int n = 10;
        for (int i = 0; i < 4; i++) {
            for (int s = 0; s < n; s++) {
                int[][] corners = {{s, i}, {s, i + 1}, {s + 1, i + 1}, {s + 1, i}};
                for (int[] c : corners) {
                    float a = Mth.TWO_PI * c[0] / n, cos = Mth.cos(a), sin = Mth.sin(a), r = radius[c[1]];
                    add(new Vertex(x + cos * r, y - down[c[1]], z + sin * r, 0, 0, cos, 0.2F, sin), BRASS, (float) c[0] / n, c[1] / 4.0F);
                }
            }
        }
    }

    // ------------------------------------------------------------------ yapı taşları

    private void add(Vertex v, Region r, float u, float t) {
        float len = Mth.sqrt(v.nx * v.nx + v.ny * v.ny + v.nz * v.nz);
        vertices.add(new Vertex(v.x, v.y, v.z, r.u(u), r.v(t), v.nx / len, v.ny / len, v.nz / len));
    }

    /** Dört köşe, her biri x y z u v. */
    private void quad(Region r, float nx, float ny, float nz, float... p) {
        for (int i = 0; i < 20; i += 5) add(new Vertex(p[i], p[i + 1], p[i + 2], 0, 0, nx, ny, nz), r, p[i + 3], p[i + 4]);
    }

    private void box(float x0, float y0, float z0, float x1, float y1, float z1, Region r) {
        float w = Math.min(1, (x1 - x0) / 2), h = Math.min(1, (y1 - y0) / 2), d = Math.min(1, (z1 - z0) / 2);
        quad(r, 0, 1, 0, x0, y1, z0, 0, 0, x0, y1, z1, 0, d, x1, y1, z1, w, d, x1, y1, z0, w, 0);
        quad(r, 0, -1, 0, x0, y0, z1, 0, 0, x0, y0, z0, 0, d, x1, y0, z0, w, d, x1, y0, z1, w, 0);
        quad(r, 0, 0, 1, x0, y1, z1, 0, 0, x0, y0, z1, 0, h, x1, y0, z1, w, h, x1, y1, z1, w, 0);
        quad(r, 0, 0, -1, x1, y1, z0, 0, 0, x1, y0, z0, 0, h, x0, y0, z0, w, h, x0, y1, z0, w, 0);
        quad(r, 1, 0, 0, x1, y1, z1, 0, 0, x1, y0, z1, 0, h, x1, y0, z0, d, h, x1, y1, z0, d, 0);
        quad(r, -1, 0, 0, x0, y1, z0, 0, 0, x0, y0, z0, 0, h, x0, y0, z1, d, h, x0, y1, z1, d, 0);
    }

    private void cylinder(float x, float y, float z, float radius, float height, int n, Region side, Region top) {
        float h = y + height, v = Math.min(1, height / 2);
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float u0 = (float) i / n, u1 = (float) (i + 1) / n;
            add(new Vertex(x + c0 * radius, h, z + s0 * radius, 0, 0, c0, 0, s0), side, u0, 0);
            add(new Vertex(x + c0 * radius, y, z + s0 * radius, 0, 0, c0, 0, s0), side, u0, v);
            add(new Vertex(x + c1 * radius, y, z + s1 * radius, 0, 0, c1, 0, s1), side, u1, v);
            add(new Vertex(x + c1 * radius, h, z + s1 * radius, 0, 0, c1, 0, s1), side, u1, 0);
            quad(top, 0, 1, 0,
                    x, h, z, 0.5F, 0.5F, x + c0 * radius, h, z + s0 * radius, 0.5F + c0 / 2, 0.5F + s0 / 2,
                    x + c1 * radius, h, z + s1 * radius, 0.5F + c1 / 2, 0.5F + s1 / 2, x, h, z, 0.5F, 0.5F);
        }
    }

    /** Kapağın çarkı: yatay halka ve iki kolu. */
    private void ring(float x, float y, float z, float radius, float thick) {
        int n = 14;
        float r0 = radius - thick, r1 = radius + thick;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            for (int f = -1; f <= 1; f += 2) {
                float h = y + f * thick;
                quad(BRASS, 0, f, 0, x + c0 * r0, h, z + s0 * r0, 0, 0, x + c0 * r1, h, z + s0 * r1, 0, 0.2F,
                        x + c1 * r1, h, z + s1 * r1, 0.2F, 0.2F, x + c1 * r0, h, z + s1 * r0, 0.2F, 0);
            }
            for (float r : new float[]{r0, r1}) {
                quad(BRASS, c0, 0, s0, x + c0 * r, y + thick, z + s0 * r, 0, 0, x + c0 * r, y - thick, z + s0 * r, 0, 0.2F,
                        x + c1 * r, y - thick, z + s1 * r, 0.2F, 0.2F, x + c1 * r, y + thick, z + s1 * r, 0.2F, 0);
            }
        }
        box(x - radius, y - 0.025F, z - 0.025F, x + radius, y + 0.025F, z + 0.025F, BRASS);
        box(x - 0.025F, y - 0.025F, z - radius, x + 0.025F, y + 0.025F, z + radius, BRASS);
    }

    private void wire(float x0, float y0, float z0, float x1, float y1, float z1) {
        float t = 0.018F;
        quad(STEEL, 0, 1, 0, x0 - t, y0, z0, 0, 0, x0 + t, y0, z0, 0.1F, 0, x1 + t, y1, z1, 0.1F, 0.1F, x1 - t, y1, z1, 0, 0.1F);
        quad(STEEL, 1, 0, 0, x0, y0 - t, z0, 0, 0, x0, y0 + t, z0, 0.1F, 0, x1, y1 + t, z1, 0.1F, 0.1F, x1, y1 - t, z1, 0, 0.1F);
    }
}
