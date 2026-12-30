package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp990.DreamManEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** SCP-990 ve arkadaki karaltısı. Ağzı kaydın kendisiyle oynar ({@link DreamView#mouth}). */
final class DreamManRenderer extends EntityRenderer<DreamManEntity> {
    private static final ResourceLocation SKIN = new ResourceLocation(ScpKorku.MODID, "textures/entity/scp990.png");
    private static final ResourceLocation SHADE = new ResourceLocation(ScpKorku.MODID, "textures/entity/scp990_shade.png");
    private static final ResourceLocation EYES = new ResourceLocation(ScpKorku.MODID, "textures/entity/scp990_eyes.png");

    private final DreamManModel model;

    DreamManRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        model = new DreamManModel(ctx.bakeLayer(DreamManModel.LAYER));
        shadowRadius = 0.4F;
        shadowStrength = 0.7F;
    }

    @Override
    public void render(DreamManEntity man, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        // Konuşan hep 990'ın yerindekidir; karaltı onun yerine geçtiğinde ikisinin görünüşü yer değiştirir.
        boolean shade = man.isShade() != DreamView.swapped(partial), sit = man.isSitting();
        float t = man.tickCount + partial, breathe = Mth.sin(t * 0.065F), mouth = man.isShade() ? 0.0F : DreamView.mouth(partial);
        DreamManModel m = model;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - man.getYRot()));
        pose.scale(-0.98F, -1.0F, 0.98F);
        pose.translate(0.0F, sit ? -1.44F : -1.501F, 0.0F);

        m.body.setRotation(0.0F, 0.0F, 0.0F);
        m.body.y = 12.0F;
        m.coat.setRotation(0.0F, 0.0F, 0.0F);
        m.coat.yScale = 1.0F;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1.0F : -1.0F;
            m.leg[i].y = 12.0F;
            m.shin[i].yScale = 1.0F;
            m.shoe[i].yScale = 1.0F;
            if (sit) {
                // Öne eğik oturur, dirsekleri dizlerinde; sigara sağ elinde.
                m.leg[i].y = 13.6F;
                m.leg[i].setRotation(-1.5F, side * 0.20F, 0.0F);
                m.shin[i].setRotation(1.52F, 0.0F, 0.0F);
                m.shin[i].yScale = 1.5F;
                m.shoe[i].yScale = 1.0F / 1.5F;
                m.arm[i].setRotation(-0.62F - 0.01F * breathe, side * -0.16F, side * 0.03F);
                m.forearm[i].setRotation(-0.95F - 0.02F * breathe, side * -0.12F, 0.0F);
            } else {
                m.leg[i].setRotation(0.0F, 0.0F, side * 0.03F);
                m.shin[i].setRotation(0.0F, 0.0F, 0.0F);
                m.arm[i].setRotation(shade ? 0.0F : 0.10F + 0.012F * breathe, 0.0F, side * (0.07F + 0.008F * breathe));
                m.forearm[i].setRotation(shade ? 0.0F : -0.22F, 0.0F, 0.0F);
            }
        }
        if (sit) {
            m.body.y = 14.0F;
            m.body.setRotation(0.24F + 0.012F * breathe, 0.0F, 0.0F);
            m.coat.setRotation(-0.35F, 0.0F, 0.0F);
            m.coat.yScale = 0.30F;
        }
        float nod = mouth * 0.05F;
        float headYaw = Mth.lerp(partial, man.headYawO, man.headYaw) * Mth.DEG_TO_RAD, headPitch = Mth.lerp(partial, man.headPitchO, man.headPitch) * Mth.DEG_TO_RAD;
        m.head.setRotation(headPitch - (sit ? 0.20F : 0.0F) - nod + 0.015F * breathe, headYaw, shade ? 0.16F + mouth * 0.24F : 0.02F);
        m.jaw.visible = !shade;
        m.jaw.yScale = 0.35F + mouth * 1.9F;
        m.cigarette.visible = !shade && sit;

        ResourceLocation skin = shade ? SHADE : SKIN;
        m.root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, OverlayTexture.NO_OVERLAY);
        if (!shade) {
            boolean jaw = m.jaw.visible;
            m.root.render(pose, buffers.getBuffer(RenderType.eyes(EYES)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0.30F, 0.31F, 0.34F, 1.0F);
            m.jaw.visible = jaw;
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(DreamManEntity man) {
        return man.isShade() != DreamView.swapped(0.0F) ? SHADE : SKIN;
    }
}
