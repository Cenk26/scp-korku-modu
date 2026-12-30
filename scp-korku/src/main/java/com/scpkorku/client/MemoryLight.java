package com.scpkorku.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp3000.MemoryScenes;
import com.scpkorku.scp3000.Scp3000Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Anıların ışığı: pencerelerden süzülen huzmeler ve içlerinde uçuşan tozlar, sahnede gözüne vuran ışık, ameliyat
 * lambası; trende pencerenin önünden akıp giden gece ve vagonun sallantısı.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class MemoryLight {
    /** Bir yüzeyden (o, u, v) çıkan huzme: dir boyunca uzar, sonunda spread kat genişler ve söner. */
    private record Shaft(Vec3 o, Vec3 u, Vec3 v, Vec3 dir, float spread, int color, float strength) {}

    private static final int SUN = 0xFFE2A8, MOTES = 26;

    private MemoryLight() {}

    private static Shaft shaft(double x, double y, double z, double ux, double uy, double uz, double vx, double vy, double vz,
                               double dx, double dy, double dz, float spread, int color, float strength) {
        return new Shaft(new Vec3(x, y, z), new Vec3(ux, uy, uz), new Vec3(vx, vy, vz), new Vec3(dx, dy, dz), spread, color, strength);
    }

    private static final Shaft[][] SHAFTS = new Shaft[MemoryScenes.Scene.values().length][0];

    static {
        SHAFTS[MemoryScenes.Scene.SCHOOL.ordinal()] = new Shaft[]{
                shaft(12.9, 1.1, 1.1, 0, 2.8, 0, 0, 0, 1.8, -7.5, -4.2, 1.0, 1.1F, SUN, 0.13F),
                shaft(12.9, 1.1, 4.1, 0, 2.8, 0, 0, 0, 1.8, -7.5, -4.2, 1.0, 1.1F, SUN, 0.13F),
                shaft(12.9, 1.1, 7.1, 0, 2.8, 0, 0, 0, 1.8, -7.5, -4.2, 1.0, 1.1F, SUN, 0.13F)};
        SHAFTS[MemoryScenes.Scene.CRIB.ordinal()] = new Shaft[]{shaft(3.1, 2.1, 0.0, 0, 2.8, 0, 2.8, 0, 0, 0.8, -3.4, 7.0, 1.1F, SUN, 0.12F)};
        SHAFTS[MemoryScenes.Scene.FUNERAL.ordinal()] = new Shaft[]{
                shaft(0.0, 2.0, 2.05, 0, 4, 0, 0, 0, 0.9, 7.0, -4.5, 0.6, 1.3F, 0xFFB090, 0.12F),
                shaft(0.0, 2.0, 5.05, 0, 4, 0, 0, 0, 0.9, 7.0, -4.5, 0.6, 1.3F, 0xB0C4FF, 0.12F),
                shaft(0.0, 2.0, 8.05, 0, 4, 0, 0, 0, 0.9, 7.0, -4.5, 0.6, 1.3F, SUN, 0.12F),
                shaft(4.0, 2.0, 0.0, 0, 4, 0, 3, 0, 0, 0.3, -3.6, 5.5, 1.1F, 0xFFD8C0, 0.10F)};
        SHAFTS[MemoryScenes.Scene.DINNER.ordinal()] = new Shaft[]{shaft(9.0, 1.1, 3.1, 0, 1.8, 0, 0, 0, 2.8, -6.5, -1.9, 0.5, 1.1F, SUN, 0.13F)};
        SHAFTS[MemoryScenes.Scene.HOSPITAL.ordinal()] = new Shaft[]{shaft(3.6, 3.3, 3.6, 1.8, 0, 0, 0, 0, 1.8, -0.3, -2.7, -0.3, 1.35F, 0xF2FFF4, 0.10F)};
        SHAFTS[MemoryScenes.Scene.STAGE.ordinal()] = new Shaft[]{
                shaft(3.8, 8.6, 15.8, 0.5, 0, 0, 0, 0.5, 0, 4.2, -7.0, -12.4, 4.2F, 0xFFF0CC, 0.30F),
                shaft(12.7, 8.6, 15.8, 0.5, 0, 0, 0, 0.5, 0, -4.7, -7.0, -12.4, 4.2F, 0xFFF0CC, 0.30F)};
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (!MemorySceneView.active()) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            sky(event.getPoseStack().last().pose());
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        MemoryScenes.Scene scene = MemoryScenes.Scene.values()[Scp3000Network.Client.scene];
        float t = Scp3000Network.Client.sceneTime + event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        Vec3 origin = MemoryScenes.origin(mc.player.position(), scene);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(origin.x - cam.x, origin.y - cam.y, origin.z - cam.z);
        Matrix4f m = pose.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        if (scene == MemoryScenes.Scene.TRAIN) {
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            night(b, m, t);
            BufferUploader.drawWithShader(b.end());
            RenderSystem.depthMask(false);
        }
        Shaft[] shafts = SHAFTS[scene.ordinal()];
        if (shafts.length > 0) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Vec3 eye = cam.subtract(origin);
            for (int i = 0; i < shafts.length; i++) {
                // Önünden bulut geçer gibi ağır ağır kısılıp açılır.
                float k = shafts[i].strength * (0.86F + 0.14F * Mth.sin(t * 0.03F + i * 1.7F));
                beam(b, m, shafts[i], k);
                motes(b, m, shafts[i], t, i, eye);
            }
            BufferUploader.drawWithShader(b.end());
        }
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    /** Yükseklik (derece) ve rengi: ufukta sıcak, tepede tozlu mavi. */
    private static final float[][] SKY = {{-90, 0xD9C6A0}, {-2, 0xE4D0A8}, {3, 0xF6D9A6}, {9, 0xF2CFA8}, {20, 0xDCC4B4}, {40, 0xA9B4BE}, {90, 0x7F98AE}};

    /** Batmaya yakın güneşin göğü: denizin üstünde solgun bir güneş ve halesi. */
    private static void sky(Matrix4f m) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int n = 24;
        for (int i = 0; i + 1 < SKY.length; i++) {
            for (int k = 0; k < n; k++) {
                double a0 = Math.PI * 2 * k / n, a1 = Math.PI * 2 * (k + 1) / n;
                vertex(b, m, dome(a0, SKY[i][0]), (int) SKY[i][1], 1.0F);
                vertex(b, m, dome(a1, SKY[i][0]), (int) SKY[i][1], 1.0F);
                vertex(b, m, dome(a1, SKY[i + 1][0]), (int) SKY[i + 1][1], 1.0F);
                vertex(b, m, dome(a0, SKY[i + 1][0]), (int) SKY[i + 1][1], 1.0F);
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vec3 sun = dome(0.25, 13.0), right = new Vec3(Math.cos(0.25), 0, -Math.sin(0.25)), up = sun.normalize().cross(right).scale(-1.0);
        for (int i = 0; i < 9; i++) {
            double size = i == 0 ? 2.6 : 2.8 + i * 1.5;
            float alpha = i == 0 ? 0.85F : 0.10F - i * 0.010F;
            vertex(b, m, sun.add(right.scale(-size)).add(up.scale(-size)), 0xFFE6B4, alpha);
            vertex(b, m, sun.add(right.scale(size)).add(up.scale(-size)), 0xFFE6B4, alpha);
            vertex(b, m, sun.add(right.scale(size)).add(up.scale(size)), 0xFFE6B4, alpha);
            vertex(b, m, sun.add(right.scale(-size)).add(up.scale(size)), 0xFFE6B4, alpha);
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** a: güneyden (denizden) doğuya açı. */
    private static Vec3 dome(double a, double degrees) {
        double e = Math.toRadians(degrees), c = Math.cos(e) * 60.0;
        return new Vec3(Math.sin(a) * c, Math.sin(e) * 60.0, Math.cos(a) * c);
    }

    /** Huzmenin içi: birbirine paralel birkaç dilim, kaynağında parlak, ucunda saydam. */
    private static void beam(BufferBuilder b, Matrix4f m, Shaft s, float strength) {
        int slices = 7;
        for (int axis = 0; axis < 2; axis++) {
            Vec3 a = axis == 0 ? s.u : s.v, c = axis == 0 ? s.v : s.u;
            Vec3 centre = s.o.add(s.u.scale(0.5)).add(s.v.scale(0.5)), end = centre.add(s.dir);
            for (int i = 0; i < slices; i++) {
                double k = (i + 0.5) / slices - 0.5;
                Vec3 near = centre.add(c.scale(k)), far = end.add(c.scale(k * s.spread));
                float alpha = strength * (1.0F - 1.2F * (float) Math.abs(k));
                // Kenarları yumuşak: ortadan iki yana söner.
                for (int side = -1; side <= 1; side += 2) {
                    vertex(b, m, near, s.color, alpha);
                    vertex(b, m, near.add(a.scale(0.5 * side)), s.color, alpha * 0.35F);
                    vertex(b, m, far.add(a.scale(0.5 * side * s.spread)), s.color, 0.0F);
                    vertex(b, m, far, s.color, 0.0F);
                }
            }
        }
    }

    private static void motes(BufferBuilder b, Matrix4f m, Shaft s, float t, int seed, Vec3 eye) {
        RandomSource r = RandomSource.create(31L * seed + 7);
        for (int i = 0; i < MOTES; i++) {
            double p = r.nextDouble(), q = r.nextDouble() - 0.5, w = r.nextDouble() - 0.5, phase = r.nextDouble() * 100.0;
            p = (p + t * 0.0006) % 1.0;
            double wide = Mth.lerp(p, 1.0, s.spread);
            Vec3 at = s.o.add(s.u.scale(0.5 + q * wide)).add(s.v.scale(0.5 + w * wide)).add(s.dir.scale(p))
                    .add(0.12 * Math.sin(t * 0.017 + phase), 0.10 * Math.sin(t * 0.023 + phase * 2), 0.12 * Math.cos(t * 0.019 + phase));
            double far = at.distanceTo(eye);
            if (far < 1.1) continue;
            Vec3 look = at.subtract(eye).scale(1.0 / far);
            Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize(), up = right.cross(look);
            double size = 0.007 + 0.006 * r.nextDouble();
            float alpha = (float) (0.55 * Math.min(1.0, 6.0 * p * (1.0 - p)) * (0.6 + 0.4 * Math.sin(t * 0.05 + phase)));
            vertex(b, m, at.add(right.scale(-size)).add(up.scale(-size)), s.color, alpha);
            vertex(b, m, at.add(right.scale(size)).add(up.scale(-size)), s.color, alpha);
            vertex(b, m, at.add(right.scale(size)).add(up.scale(size)), s.color, alpha);
            vertex(b, m, at.add(right.scale(-size)).add(up.scale(size)), s.color, alpha);
        }
    }

    private static void vertex(BufferBuilder b, Matrix4f m, Vec3 p, int color, float alpha) {
        b.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F)).endVertex();
    }

    // ------------------------------------------------------------------ tren

    /** Fenerin pencerenin önünden geçişi: 0-1 (ekran da onunla aydınlanır). */
    static float passingLamp(float t) {
        float x = Mth.positiveModulo(t * 0.95F, 96.0F) - 48.0F;
        return Math.max(0.0F, 1.0F - Math.abs(x) / 5.0F);
    }

    /** Pencerenin dışı: tepeler ağır, ağaçlar daha hızlı, direkler bir anda geçer; uzakta tek tük ışık. */
    private static void night(BufferBuilder b, Matrix4f m, float t) {
        box(b, m, -20, -4, -13.9, 24, -1.2, -2.1, 0x10141E);
        // Ay ışıklı gök
        for (int i = 0; i < 6; i++) box(b, m, -20, -1.2 + i * 1.7, -13.95, 24, 0.5 + i * 1.7, -13.9, new int[]{0x46506E, 0x3C4664, 0x323B58, 0x2A324D, 0x232A43, 0x1E243A}[i]);
        box(b, m, 6.0, 4.6, -13.88, 6.9, 5.5, -13.85, 0xD8DCE0);
        layer(b, m, t, 0.10, -13.2, 5.0, 10, (x, r) -> box(b, m, x, -2, -13.4, x + 5.2, 0.4 + r.nextDouble() * 1.9, -13.0, 0x1D2438));
        layer(b, m, t, 0.12, -12.8, 17.0, 3, (x, r) -> box(b, m, x, 0.5, -12.9, x + 0.22, 0.75, -12.7, 0xFFD27A));
        layer(b, m, t, 0.34, -9.5, 2.2, 21, (x, r) -> {
            double h = 1.6 + r.nextDouble() * 2.6, z = -8.4 - r.nextDouble() * 2.0;
            box(b, m, x + 0.85, -1.4, z, x + 1.1, h * 0.5, z + 0.25, 0x0E121A);
            for (int i = 0; i < 4; i++) box(b, m, x + 0.12 * i * 2, -0.6 + h * 0.27 * i, z - 0.7 + 0.2 * i, x + 1.95 - 0.12 * i * 2, h * 0.3 * (i + 1), z + 0.95 - 0.2 * i, 0x131A24);
        });
        layer(b, m, t, 0.95, -4.2, 12.0, 4, (x, r) -> {
            box(b, m, x, -1.4, -4.3, x + 0.2, 7.5, -4.1, 0x07080C);
            box(b, m, x - 0.7, 5.2, -4.25, x + 0.9, 5.35, -4.15, 0x07080C);
        });
        // Arada bir peron feneri
        double x = Mth.positiveModulo(t * 0.95F, 96.0F) - 48.0 + 1.5;
        if (Math.abs(x) < 18.0) {
            box(b, m, x - 0.05, -1.4, -3.6, x + 0.05, 2.5, -3.5, 0x07080C);
            box(b, m, x - 0.22, 2.3, -3.75, x + 0.22, 2.75, -3.35, 0xFFE9B0);
        }
    }

    private interface Piece {
        void draw(double x, RandomSource r);
    }

    private static void layer(BufferBuilder b, Matrix4f m, float t, double speed, double z, double gap, int count, Piece piece) {
        double shift = t * speed;
        long first = (long) Math.floor(shift / gap);
        for (int i = 0; i < count; i++) {
            // Tren doğuya gider, dışarısı batıya akar... pencereden bakana sağdan sola.
            double x = -20.0 + i * gap + shift - first * gap;
            if (x < -19.5 || x > 18.0) continue;
            piece.draw(x, RandomSource.create((i - first) * 7919L + (long) (z * 100)));
        }
    }

    private static void box(BufferBuilder b, Matrix4f m, double x0, double y0, double z0, double x1, double y1, double z1, int c) {
        // Yalnız pencereden görülebilen yüzler: ön, üst ve iki yan.
        face(b, m, c, 1.0F, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(b, m, c, 1.15F, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        face(b, m, c, 0.8F, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        face(b, m, c, 0.8F, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void face(BufferBuilder b, Matrix4f m, int c, float k, double... p) {
        for (int i = 0; i < 12; i += 3) {
            b.vertex(m, (float) p[i], (float) p[i + 1], (float) p[i + 2])
                    .color(Math.min(255, (int) ((c >> 16 & 255) * k)), Math.min(255, (int) ((c >> 8 & 255) * k)), Math.min(255, (int) ((c & 255) * k)), 255).endVertex();
        }
    }

    /** Vagon sallanır; ameliyat masasında başın döner. */
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!MemorySceneView.active()) return;
        float t = (float) (Scp3000Network.Client.sceneTime + event.getPartialTick());
        if (Scp3000Network.Client.scene == MemoryScenes.Scene.TRAIN.ordinal()) {
            event.setRoll(event.getRoll() + 0.6F * Mth.sin(t * 0.07F));
        } else if (Scp3000Network.Client.scene == MemoryScenes.Scene.HOSPITAL.ordinal()) {
            event.setRoll(event.getRoll() + 2.2F * Mth.sin(t * 0.035F));
        }
    }
}
