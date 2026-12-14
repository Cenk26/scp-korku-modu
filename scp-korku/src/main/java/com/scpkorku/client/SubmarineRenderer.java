package com.scpkorku.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.SubmarineEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Denizaltının gövdesi ve sisi tarayan ışıldağı. Işıldağın parıltısı sisin içinden bile seçilir. */
public class SubmarineRenderer extends EntityRenderer<SubmarineEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(ScpKorku.MODID, "textures/entity/submarine.png");
    /** Işıldağın gövdedeki yeri. */
    private static final float LAMP_Y = 4.35F, LAMP_Z = 1.35F;
    private static final float BEAM = 26.0F;

    private final SubmarineMesh mesh = new SubmarineMesh();

    public SubmarineRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(SubmarineEntity sub, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float time = sub.tickCount + partial;
        float roll = Mth.sin(time * 0.027F) * 0.5F;
        pose.pushPose();
        pose.translate(0.0, sub.height(partial) + Math.sin(time * 0.035) * 0.03, 0.0);
        if (sub.isAlongX()) pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        mesh.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light);

        // Işıldak ağır ağır iki yana süzülür.
        pose.translate(0.0F, LAMP_Y, LAMP_Z);
        VertexConsumer glow = buffers.getBuffer(Glow.TYPE);
        float flicker = 0.9F + 0.1F * Mth.sin(time * 0.7F) * Mth.sin(time * 0.23F);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(time * 0.012F) * 75.0F));
        pose.mulPose(Axis.XP.rotationDegrees(7.0F));
        beam(pose.last().pose(), glow, 0.13F * flicker);
        pose.popPose();

        pose.mulPose(Axis.ZP.rotationDegrees(-roll));
        if (sub.isAlongX()) pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        float dist = Mth.sqrt((float) entityRenderDispatcher.distanceToSqr(sub));
        halo(pose.last().pose(), glow, 0.7F + dist * 0.035F, 1.0F, 0.83F, 0.52F, 0.55F * flicker);
        pose.popPose();
        super.render(sub, yaw, partial, pose, buffers, light);
    }

    private static void beam(Matrix4f m, VertexConsumer out, float alpha) {
        int n = 14;
        for (int layer = 0; layer < 2; layer++) {
            float r0 = layer == 0 ? 0.18F : 0.1F, r1 = layer == 0 ? 3.4F : 1.8F;
            for (int i = 0; i < n; i++) {
                float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
                point(m, out, Mth.cos(a0) * r0, Mth.sin(a0) * r0, 0, alpha);
                point(m, out, Mth.cos(a1) * r0, Mth.sin(a1) * r0, 0, alpha);
                point(m, out, Mth.cos(a1) * r1, Mth.sin(a1) * r1, BEAM, 0);
                point(m, out, Mth.cos(a0) * r1, Mth.sin(a0) * r1, BEAM, 0);
            }
        }
    }

    /** Bakana dönük, ortası parlak yuvarlak parıltı. */
    static void halo(Matrix4f m, VertexConsumer out, float radius, float red, float green, float blue, float alpha) {
        int n = 16;
        for (float k : new float[]{1.0F, 0.35F}) {
            for (int i = 0; i < n; i++) {
                float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n, r = radius * k;
                out.vertex(m, 0, 0, 0).color(red, green, blue, alpha).endVertex();
                out.vertex(m, Mth.cos(a0) * r, Mth.sin(a0) * r, 0).color(red, green, blue, 0.0F).endVertex();
                out.vertex(m, Mth.cos(a1) * r, Mth.sin(a1) * r, 0).color(red, green, blue, 0.0F).endVertex();
                out.vertex(m, 0, 0, 0).color(red, green, blue, alpha).endVertex();
            }
        }
    }

    private static void point(Matrix4f m, VertexConsumer out, float x, float y, float z, float alpha) {
        out.vertex(m, x, y, z).color(1.0F, 0.83F, 0.52F, alpha).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(SubmarineEntity sub) {
        return TEXTURE;
    }

    /** Sisten etkilenmeyen, üstüne eklenen ışık. */
    static final class Glow extends RenderType {
        static final RenderType TYPE = create("scpkorku_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
                CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));

        private Glow() {
            super("", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }
}
