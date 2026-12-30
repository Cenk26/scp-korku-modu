package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp469.AngelEntity;
import com.scpkorku.scp469.Scene;
import com.scpkorku.scp469.Scp469;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * SCP-469: bedeni {@link AngelBody} hesaplar, burada dünyaya yerleştirilir. Karanlıkta solgun bir leke gibi seçilir;
 * koro yükseldikçe aydınlanır, dolunca gözleri açılır ve yanar.
 */
public class AngelRenderer extends EntityRenderer<AngelEntity> {
    static final ResourceLocation TEXTURE = new ResourceLocation(ScpKorku.MODID, "textures/entity/angel.png");

    private final AngelBody body = new AngelBody();

    public AngelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(AngelEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float size = Mth.lerp(partial, e.shownSizeO, e.shownSize), age = e.sceneAge(partial);
        Scene scene = e.scene();
        Scene.Phase phase = scene.phase();
        shadowRadius = size * 0.6F;
        shadowStrength = 0.7F;

        AngelBody b = body;
        b.time = e.tickCount + partial;
        b.swell = Mth.lerp(partial, e.shownSwellO, e.shownSwell);
        b.plumage = Mth.lerp(partial, e.shownPlumageO, e.shownPlumage);
        b.stand = scene.standing(age);
        b.limp = phase == Scene.Phase.DOCILE ? Mth.clamp((scene.length() - age) / 200.0F, 0, 1) : phase == Scene.Phase.FLIGHT ? Mth.clamp((age - scene.length() + 10) / 10.0F, 0, 1) : 0;
        b.reach = b.close = b.tilt = 0;
        if (phase == Scene.Phase.SEIZE) {
            b.reach = Mth.clamp(age / 9.0F, 0, 1);
            b.close = scene.closing(age);
            b.tilt = scene.gazing(age);
        }
        b.headYaw = Mth.lerp(partial, e.headYawO, e.headYaw);
        b.headPitch = Mth.lerp(partial, e.headPitchO, e.headPitch);
        float air = age - Scp469.RISE, span = Scp469.FLAPS * Scp469.FLAP;
        boolean flight = phase == Scene.Phase.FLIGHT;
        b.beat = air < 0 ? 0 : air / Scp469.FLAP * Mth.TWO_PI;
        b.flying = flight ? Mth.clamp((air + 14) / 14.0F, 0, 1) : 0;
        b.falling = flight ? Mth.clamp((air - span + 6) / 12.0F, 0, 1) : 0;
        b.right = e.roomRight / size;
        b.left = e.roomLeft / size;
        b.above = e.roomAbove / size;
        b.crouch = AngelEntity.crouch(b.above);

        int lit = LightTexture.pack(Mth.clamp(Math.max(LightTexture.block(light), 2) + (int) (b.swell * 7 + b.stand * 4), 0, 15), LightTexture.sky(light));
        float turn = Mth.rotLerp(partial, e.shownYawO, e.shownYaw);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-turn));
        if (b.flying > 0) { // uçarken öne yatar
            pose.translate(0, size * 1.4F, 0);
            pose.mulPose(Axis.XP.rotationDegrees(24 * b.flying * (1 - b.falling)));
            pose.translate(0, -size * 1.4F, 0);
        }
        pose.scale(size, size, size);
        PoseStack.Pose m = pose.last();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        b.draw((x, y, z, nx, ny, nz, u, v, red, green, blue, bright) -> out.vertex(m.pose(), x, y, z).color(red, green, blue, 1.0F).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(bright ? LightTexture.FULL_BRIGHT : lit).normal(m.normal(), nx, bright ? 1 : ny, nz).endVertex());
        e.shownFace = new Vec3(new Vector3f(b.face).mul(size).rotateY(-turn * Mth.DEG_TO_RAD));
        pose.popPose();

        if (phase == Scene.Phase.SEIZE && e.getFirstPassenger() != null) {
            Vector3f heart = new Vector3f(b.chest).mul(size).rotateY(-turn * Mth.DEG_TO_RAD);
            tether(e, scene, e.getFirstPassenger(), pose, buffers, heart, partial, age, light);
        }
        super.render(e, yaw, partial, pose, buffers, light);
    }

    /** Kurbana saplanan ve onu çeken tüylerden bağ. */
    private void tether(AngelEntity e, Scene scene, Entity victim, PoseStack pose, MultiBufferSource buffers, Vector3f heart, float partial, float age, int light) {
        float gone = scene.closing(age);
        if (gone > 0.85F) return;
        Vec3 me = e.getPosition(partial), v = victim.getPosition(partial).add(0, victim.getBbHeight() * 0.62, 0).subtract(me);
        Vector3f from = new Vector3f((float) v.x, (float) v.y, (float) v.z), to = heart;
        Vector3f way = new Vector3f(to).sub(from);
        float dist = way.length();
        if (dist < 0.6F) return;
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int count = Mth.clamp((int) (dist / 0.34F), 3, 120);
        float slack = Mth.clamp(1 - age / 14.0F, 0, 1) * 0.7F + 0.06F;
        Vector3f a = new Vector3f(), z = new Vector3f();
        for (int i = 0; i < count; i++) {
            float s = (float) i / count, s1 = s + 1.25F / dist;
            strand(from, way, s, slack, e.tickCount + partial, a);
            strand(from, way, Math.min(1, s1), slack, e.tickCount + partial, z);
            blade(pose.last(), out, a, z, i * 1.1F, light, 1.0F);
        }
    }

    private static void strand(Vector3f from, Vector3f way, float s, float slack, float time, Vector3f to) {
        float bow = Mth.sin(s * Mth.PI) * slack;
        to.set(way).mul(s).add(from);
        to.add(bow * Mth.sin(s * 9 - time * 0.9F), bow * (0.6F + 0.4F * Mth.cos(s * 7 - time * 0.7F)), bow * Mth.cos(s * 8 - time * 0.8F));
    }

    /** Birbirine dik iki yaprak halinde tek tüy (5x20 piksel): kökü {@code a}, ucu {@code z}. */
    static void blade(PoseStack.Pose m, VertexConsumer out, Vector3f a, Vector3f z, float roll, int light, float shade) {
        Vector3f d = new Vector3f(z).sub(a).normalize(), side = Math.abs(d.y) > 0.95F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        side.cross(d).normalize().rotateAxis(roll, d.x, d.y, d.z);
        float u0 = 88.0F / 128, u1 = 93.0F / 128, v0 = 48.0F / 128, v1 = 68.0F / 128, half = 2.5F / 16;
        for (int k = 0; k < 2; k++) {
            float x = side.x * half, y = side.y * half, w = side.z * half;
            Vector3f f = new Vector3f(side).cross(d);
            corner(m, out, a.x - x, a.y - y, a.z - w, u0, v1, light, shade, f);
            corner(m, out, z.x - x, z.y - y, z.z - w, u0, v0, light, shade, f);
            corner(m, out, z.x + x, z.y + y, z.z + w, u1, v0, light, shade, f);
            corner(m, out, a.x + x, a.y + y, a.z + w, u1, v1, light, shade, f);
            side = f;
        }
    }

    private static void corner(PoseStack.Pose m, VertexConsumer out, float x, float y, float z, float u, float v, int light, float shade, Vector3f f) {
        out.vertex(m.pose(), x, y, z).color(shade, shade, shade, 1.0F).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(m.normal(), f.x, Math.abs(f.y), f.z).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(AngelEntity e) {
        return TEXTURE;
    }
}
