package com.scpkorku.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp990.Overlook;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Rüyanın göğü: tozlu bir gün batımı, ağır bulutlar, köşeli bir güneş ve şehrin üstüne neredeyse durmuş gibi ağır inen
 * füzeler. Rüya ilerledikçe kararır. Sonunda şehrin ortasında bloklardan bir mantar bulutu yükselir.
 */
public final class DreamSky extends DimensionSpecialEffects {
    private static final ResourceLocation SKY = new ResourceLocation(ScpKorku.MODID, "textures/environment/dream_sky.png");
    private static final ResourceLocation CLOUDS = new ResourceLocation(ScpKorku.MODID, "textures/environment/dream_clouds.png");
    /** tools/scp990_assets.py ile aynı: resmin alt ve üst kenarı (derece), pus rengi, güneşin yönü (kuzeye göre). */
    private static final float ELEV0 = -20.0F, ELEV1 = 92.0F, SUN_AZ = -20.0F;
    private static final float[] HAZE = {212 / 255.0F, 164 / 255.0F, 112 / 255.0F};
    private static final float R = 100.0F;

    DreamSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        return color;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    /** Göğün parlaklığı: rüya boyunca ağır ağır düşer. */
    private static float dim(float partial) {
        float p = DreamView.progress(partial);
        return 1.0F - 0.42F * p * p;
    }

    /** Patlamanın aydınlığı. */
    private static float glare(float partial) {
        float b = DreamView.blast(partial);
        return b < 0.0F ? 0.0F : 0.45F + 0.55F * Mth.clamp(1.0F - b / 40.0F, 0.0F, 1.0F);
    }

    /** Işık: gökten turuncu, lambadan sarı; gölgeler mor kahverengi. Üst dünyanın gün ışığına bağlı değildir. */
    @Override
    public void adjustLightmapColors(ClientLevel level, float partial, float skyDarken, float skyLight, float blockLight, int x, int y, Vector3f colors) {
        float sky = (float) Math.pow(y / 15.0F, 1.5) * dim(partial), block = (float) Math.pow(x / 15.0F, 1.7), g = glare(partial) * (y / 15.0F);
        colors.set(Mth.clamp(0.13F + 0.80F * sky + 0.85F * block + g, 0.0F, 1.0F),
                Mth.clamp(0.10F + 0.60F * sky + 0.60F * block + g * 0.8F, 0.0F, 1.0F),
                Mth.clamp(0.12F + 0.42F * sky + 0.30F * block + g * 0.55F, 0.0F, 1.0F));
    }

    // ------------------------------------------------------------------ gök

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partial, PoseStack pose, double x, double y, double z, Matrix4f projection) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partial, net.minecraft.client.renderer.LightTexture light, double x, double y, double z) {
        return true;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partial, PoseStack pose, Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        Matrix4f m = pose.last().pose();
        float time = DreamView.time(partial), light = dim(partial), glare = glare(partial);
        FogRenderer.setupNoFog();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        dome(m, SKY, 0.0F, Math.min(1.0F, light + glare), Math.min(1.0F, light * (0.97F - 0.06F * (1 - light)) + glare * 0.9F), Math.min(1.0F, light * 0.96F + glare * 0.75F));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        sun(m, light);
        float drift = time * 0.000045F;
        dome(m, CLOUDS, drift, light + glare * 0.5F, light * 0.96F + glare * 0.4F, light * 0.94F + glare * 0.3F);
        missiles(m, time, partial);
        if (glare > 0.0F) halo(m, partial);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        return true;
    }

    /** Kuzeye göre yön (az, doğu artı) ve ufuktan yükseklik (derece) → gökteki nokta. */
    private static Vector3f at(float az, float el) {
        float a = az * Mth.DEG_TO_RAD, e = el * Mth.DEG_TO_RAD, c = Mth.cos(e);
        return new Vector3f(Mth.sin(a) * c * R, Mth.sin(e) * R, -Mth.cos(a) * c * R);
    }

    private static void dome(Matrix4f m, ResourceLocation texture, float shift, float r, float g, float b) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(Mth.clamp(r, 0, 1), Mth.clamp(g, 0, 1), Mth.clamp(b, 0, 1), 1.0F);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        float stepA = 7.5F, stepE = 7.0F;
        for (float e = ELEV0; e < ELEV1 - 0.01F; e += stepE) {
            float v0 = (ELEV1 - e) / (ELEV1 - ELEV0), v1 = (ELEV1 - e - stepE) / (ELEV1 - ELEV0);
            for (float a = -180.0F; a < 179.9F; a += stepA) {
                float u0 = (a + 180.0F) / 360.0F + shift, u1 = u0 + stepA / 360.0F;
                put(buf, m, a, e, u0, v0);
                put(buf, m, a + stepA, e, u1, v0);
                put(buf, m, a + stepA, e + stepE, u1, v1);
                put(buf, m, a, e + stepE, u0, v1);
            }
        }
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void put(BufferBuilder buf, Matrix4f m, float az, float el, float u, float v) {
        Vector3f p = at(az, Math.min(el, 90.0F));
        buf.vertex(m, p.x, p.y, p.z).uv(u, v).endVertex();
    }

    /** Göğe yapışık, köşeli bir kare; size derece. */
    private static void square(BufferBuilder buf, Matrix4f m, float az, float el, float size, float turn, float r, float g, float b, float a) {
        float s = size * 0.5F, c = Mth.cos(turn), n = Mth.sin(turn);
        float wide = 1.0F / Math.max(0.2F, Mth.cos(el * Mth.DEG_TO_RAD));
        for (int[] k : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            float x = (k[0] * c - k[1] * n) * s, y = (k[0] * n + k[1] * c) * s;
            Vector3f p = at(az + x * wide, el + y);
            buf.vertex(m, p.x, p.y, p.z).color(r, g, b, a).endVertex();
        }
    }

    private static BufferBuilder glowing() {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        return buf;
    }

    private static void sun(Matrix4f m, float light) {
        BufferBuilder buf = glowing();
        for (int i = 0; i < 18; i++) square(buf, m, SUN_AZ, 8.5F, 8.6F + i * (1.0F + i * 0.05F), 0.0F, 1.0F, 0.66F, 0.34F, (0.042F - i * 0.0018F) * light);
        square(buf, m, SUN_AZ, 8.5F, 8.0F, 0.0F, 1.0F, 0.86F, 0.62F, 0.75F * light);
        square(buf, m, SUN_AZ, 8.5F, 6.4F, 0.0F, 1.0F, 0.94F, 0.80F, 0.55F * light);
        BufferUploader.drawWithShader(buf.end());
    }

    // ------------------------------------------------------------------ füzeler

    /** Başladığı ve düştüğü yer (derece), rüyanın hangi anında görünüp nerede bittiği (0-1), parlaklığı. */
    private record Missile(float az0, float el0, float az1, float el1, float from, float to, float size) {}

    private static final Missile[] MISSILES = {
            // Şehrin ortasına düşen: patlamadan hemen önce ufka varır
            new Missile(-16.0F, 62.0F, 6.6F, -3.5F, 0.06F, 1.0F, 1.5F),
            new Missile(-44.0F, 50.0F, -30.0F, -2.0F, -0.45F, 1.25F, 1.0F),
            new Missile(-2.0F, 47.0F, 21.0F, -2.0F, -0.25F, 1.35F, 1.15F),
            new Missile(22.0F, 58.0F, 41.0F, -2.0F, 0.18F, 1.5F, 1.1F),
            new Missile(-60.0F, 66.0F, -50.0F, 2.0F, 0.30F, 1.6F, 0.95F),
            new Missile(50.0F, 44.0F, 64.0F, -2.0F, -0.10F, 1.3F, 0.85F),
            new Missile(6.0F, 74.0F, 33.0F, 6.0F, 0.48F, 1.55F, 1.2F),
            new Missile(-26.0F, 78.0F, -9.0F, 4.0F, 0.62F, 1.5F, 1.3F),
    };

    private static void missiles(Matrix4f m, float time, float partial) {
        float p = DreamView.progress(partial);
        float gone = Math.max(0.0F, DreamView.blast(partial));
        // Önce duman (ışığı örter), sonra ateş (ekler)
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.defaultBlendFunc();
        BufferBuilder smoke = Tesselator.getInstance().getBuilder();
        smoke.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < MISSILES.length; i++) trail(smoke, m, MISSILES[i], i, p, time, gone, false);
        BufferUploader.drawWithShader(smoke.end());
        BufferBuilder fire = glowing();
        for (int i = 0; i < MISSILES.length; i++) trail(fire, m, MISSILES[i], i, p, time, gone, true);
        BufferUploader.drawWithShader(fire.end());
    }

    private static void trail(BufferBuilder buf, Matrix4f m, Missile s, int seed, float p, float time, float gone, boolean fire) {
        float k = (p - s.from) / (s.to - s.from);
        if (seed == 0 && gone > 0.0F) k = 1.0F;
        if (k <= 0.0F || k > 1.0F || seed == 0 && gone > 0.0F) return;
        float show = Mth.clamp(k * 14.0F, 0.0F, 1.0F);
        RandomSource r = RandomSource.create(seed * 7919L);
        int n = 46;
        float length = 0.30F;
        for (int i = n; i >= 0; i--) {
            float back = i / (float) n, at = k - back * back * length;
            float jx = r.nextFloat() - 0.5F, jy = r.nextFloat() - 0.5F, spin = r.nextFloat() * 1.5F;
            if (at < 0.0F) continue;
            // Hafifçe kavisli iner
            float bend = Mth.sin(at * Mth.PI) * 2.5F;
            float az = Mth.lerp(at, s.az0, s.az1) + bend, el = Mth.lerp(at * (0.75F + 0.25F * at), s.el0, s.el1);
            float wide = s.size * (0.45F + back * 1.5F);
            float ox = jx * back * 1.5F * s.size, oy = jy * back * 1.2F * s.size;
            if (fire) {
                float heat = 1.0F - back;
                float flick = 0.85F + 0.15F * Mth.sin(time * 1.7F + i * 2.3F + seed);
                if (heat < 0.25F) continue;
                float a = show * flick * (heat - 0.25F) * (heat - 0.25F) * 1.25F;
                square(buf, m, az + ox * 0.5F, el + oy * 0.5F, wide * 0.8F, spin, 1.0F, 0.32F + 0.5F * heat * heat, 0.08F + 0.45F * heat * heat * heat, Math.min(0.9F, a));
            } else {
                float a = show * Mth.sin(Mth.clamp(back * 1.1F, 0.0F, 1.0F) * Mth.PI) * 0.34F;
                square(buf, m, az + ox, el + oy, wide * 1.25F, spin, 0.24F, 0.15F, 0.13F, a);
            }
        }
        if (fire) {
            float az = Mth.lerp(k, s.az0, s.az1) + Mth.sin(k * Mth.PI) * 2.5F, el = Mth.lerp(k * (0.75F + 0.25F * k), s.el0, s.el1);
            float pulse = 1.0F + 0.12F * Mth.sin(time * 0.9F + seed);
            square(buf, m, az, el, 3.4F * s.size * pulse, 0.0F, 1.0F, 0.50F, 0.18F, 0.07F * show);
            square(buf, m, az, el, 2.7F * s.size * pulse, 0.0F, 1.0F, 0.56F, 0.24F, 0.10F * show);
            square(buf, m, az, el, 1.9F * s.size * pulse, 0.0F, 1.0F, 0.68F, 0.34F, 0.22F * show);
            square(buf, m, az, el, 0.8F * s.size, 0.0F, 1.0F, 0.96F, 0.86F, show);
        }
    }

    /** Patlamanın göğe vuran ışığı. */
    private static void halo(Matrix4f m, float partial) {
        float b = DreamView.blast(partial), k = Mth.clamp(1.2F - b / 90.0F, 0.0F, 1.0F);
        BufferBuilder buf = glowing();
        for (int i = 0; i < 7; i++) square(buf, m, 6.6F, 2.0F + b * 0.05F, 16.0F + i * 11.0F, i * 0.13F, 1.0F, 0.72F, 0.42F, 0.13F * k);
        BufferUploader.drawWithShader(buf.end());
    }

    // ------------------------------------------------------------------ patlama

    /** Bulutun bir bloğu: patlamanın merkezine göre son yeri, boyu ve ne kadar geç çıktığı. */
    private record Puff(float x, float y, float z, float size, float delay, float heat, boolean ring) {}

    private static final List<Puff> CLOUD = cloud();

    private static List<Puff> cloud() {
        List<Puff> out = new ArrayList<>();
        RandomSource r = RandomSource.create(990);
        // Gövde: dipte geniş, ortada ince
        for (int i = 0; i < 90; i++) {
            float y = r.nextFloat() * 44.0F, k = y / 44.0F;
            float wide = 3.0F + 9.0F * (1.0F - k) * (1.0F - k) + 2.0F * k, a = r.nextFloat() * Mth.TWO_PI, d = wide * Mth.sqrt(r.nextFloat());
            out.add(new Puff(Mth.cos(a) * d, y, Mth.sin(a) * d, 4.0F + r.nextFloat() * 3.5F, k * 0.45F, 0.9F - 0.5F * k, false));
        }
        // Şapka
        for (int i = 0; i < 230; i++) {
            float a = r.nextFloat() * Mth.TWO_PI, tilt = (r.nextFloat() - 0.35F) * Mth.PI, tube = 9.0F * Mth.sqrt(r.nextFloat());
            float d = 13.0F + Mth.cos(tilt) * tube;
            out.add(new Puff(Mth.cos(a) * d, 50.0F + Mth.sin(tilt) * tube * 1.05F, Mth.sin(a) * d, 5.0F + r.nextFloat() * 4.5F, 0.25F + r.nextFloat() * 0.15F,
                    Mth.sin(tilt) < 0 ? 0.95F : 0.45F + r.nextFloat() * 0.2F, false));
        }
        for (int i = 0; i < 40; i++) {
            float a = r.nextFloat() * Mth.TWO_PI, d = 12.0F * Mth.sqrt(r.nextFloat());
            out.add(new Puff(Mth.cos(a) * d, 57.0F + r.nextFloat() * 5.0F, Mth.sin(a) * d, 6.0F + r.nextFloat() * 4.0F, 0.3F, 0.4F, false));
        }
        // Yerde yayılan toz halkası
        for (int i = 0; i < 520; i++) {
            float a = r.nextFloat() * Mth.TWO_PI, d = 0.82F + r.nextFloat() * 0.18F;
            out.add(new Puff(Mth.cos(a) * d, r.nextFloat() * r.nextFloat() * 9.0F, Mth.sin(a) * d, 1.6F + r.nextFloat() * 2.4F, 0.0F, r.nextFloat(), true));
        }
        return out;
    }

    private static void drawCloud(PoseStack pose, Vec3 cam, float b) {
        BlockOrigin o = new BlockOrigin(cam);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = pose.last().pose();
        float grow = b / DreamView.SHOCK, cool = Mth.clamp(grow * 0.9F, 0.0F, 1.0F);
        for (Puff p : CLOUD) {
            float x, y, z, size;
            if (p.ring) {
                // Şok dalgası vardığında halka tepeye ulaşmış olur.
                float d = 8.0F + 112.0F * (float) Math.pow(Math.max(0.0F, grow), 1.25);
                x = p.x * d;
                y = p.y * (0.4F + grow);
                z = p.z * d;
                size = p.size * (0.6F + grow * 0.7F);
            } else {
                float k = Mth.clamp((grow * 1.35F - p.delay) / (1.0F - p.delay * 0.6F), 0.0F, 1.1F);
                if (k <= 0.0F) continue;
                float e = 1.0F - (1.0F - Math.min(k, 1.0F)) * (1.0F - Math.min(k, 1.0F));
                x = p.x * (0.35F + 0.65F * e);
                z = p.z * (0.35F + 0.65F * e);
                y = p.y * e;
                size = p.size * (0.45F + 0.55F * e);
            }
            float heat = Mth.clamp(p.heat * 1.45F - cool * 0.55F, 0.0F, 1.0F);
            // Kor turuncusundan kurum rengine; en sıcak yerleri sarı
            float r = Mth.lerp(heat, 0.27F, 1.0F), g = Mth.lerp(heat * heat, 0.17F, 0.68F), bl = Mth.lerp(heat * heat * heat, 0.14F, 0.34F);
            if (p.ring) {
                // Toz duvarı: pusun renginde, üstü daha açık
                float k = 0.62F + 0.26F * p.heat + p.y * 0.012F;
                r = 0.86F * k;
                g = 0.66F * k;
                bl = 0.47F * k;
            }
            float up = p.ring ? 1.0F : 1.45F;
            box(buf, m, o.x + x * up, o.y + y * up, o.z + z * up, size * 0.5F * up, r, g, bl);
        }
        BufferUploader.drawWithShader(buf.end());
    }

    /** Patlamanın merkezi, kameraya göre. */
    private static final class BlockOrigin {
        final float x, y, z;

        BlockOrigin(Vec3 cam) {
            Vec3 at = Vec3.atLowerCornerOf(Overlook.originAt(cam.x)).add(Overlook.IMPACT).subtract(cam);
            x = (float) at.x;
            y = (float) at.y;
            z = (float) at.z;
        }
    }

    private static void box(BufferBuilder buf, Matrix4f m, float x, float y, float z, float s, float r, float g, float b) {
        float x0 = x - s, x1 = x + s, y0 = y - s, y1 = y + s, z0 = z - s, z1 = z + s;
        quad(buf, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, 1.0F);
        quad(buf, m, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, r, g, b, 0.62F);
        quad(buf, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, 0.84F);
        quad(buf, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, 0.84F);
        quad(buf, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, 0.72F);
        quad(buf, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, 0.72F);
    }

    private static void quad(BufferBuilder buf, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float r, float g, float b, float k) {
        buf.vertex(m, ax, ay, az).color(r * k, g * k, b * k, 1.0F).endVertex();
        buf.vertex(m, bx, by, bz).color(r * k, g * k, b * k, 1.0F).endVertex();
        buf.vertex(m, cx, cy, cz).color(r * k, g * k, b * k, 1.0F).endVertex();
        buf.vertex(m, dx, dy, dz).color(r * k, g * k, b * k, 1.0F).endVertex();
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
    public static final class DreamSkyEvents {
        private DreamSkyEvents() {}

        @SubscribeEvent
        public static void onStage(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !DreamView.inside()) return;
            float b = DreamView.blast(event.getPartialTick());
            if (b >= 0.0F) drawCloud(event.getPoseStack(), event.getCamera().getPosition(), b);
        }

        @SubscribeEvent
        public static void onFog(ViewportEvent.RenderFog event) {
            if (!DreamView.inside()) return;
            float far = Math.min(235.0F, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0F - 4.0F);
            event.setNearPlaneDistance(far * 0.14F);
            event.setFarPlaneDistance(far);
            event.setFogShape(FogShape.CYLINDER);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            if (!DreamView.inside()) return;
            float p = (float) event.getPartialTick(), light = dim(p), g = glare(p);
            event.setRed(Math.min(1.0F, HAZE[0] * light + g * 0.5F));
            event.setGreen(Math.min(1.0F, HAZE[1] * light * 0.99F + g * 0.42F));
            event.setBlue(Math.min(1.0F, HAZE[2] * light * 0.96F + g * 0.3F));
        }
    }
}
