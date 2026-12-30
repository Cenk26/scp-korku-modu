package com.scpkorku.client;

import com.scpkorku.ScpKorku;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.scp3000.HeadEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** SCP-3000'in başı. Boyun ve gövde {@link Scp3000BodyView} ile çizilir. */
public class Scp3000HeadRenderer extends EntityRenderer<HeadEntity> {
    static final ResourceLocation TEXTURE = new ResourceLocation(ScpKorku.MODID, "textures/entity/scp3000_head.png");
    /** Yalnız gören gözü parlar. */
    static final ResourceLocation EYES = new ResourceLocation(ScpKorku.MODID, "textures/entity/scp3000_head_eyes.png");
    /** Model bu kadar büyütülür: 16 piksel 4,5 blok olur (kafa gövdeyle orantılı). */
    static final float SCALE = 4.5F;
    /** Kafanın arkasının ortadan uzaklığı (blok): boyun buradan başlar. */
    static final double BACK = 12.0 / 16.0 * SCALE - 0.2;

    private final Scp3000HeadModel model;

    public Scp3000HeadRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        model = new Scp3000HeadModel(ctx.bakeLayer(Scp3000HeadModel.LAYER));
        shadowRadius = 0.0F;
    }

    @Override
    public void render(HeadEntity head, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = head.stateAge() + partial, time = head.tickCount + partial;
        float mouth, gills, reach = 0.0F;
        switch (head.state()) {
            // Muranalar nefes almak için ağızlarını hep açıp kapar.
            case REST -> {
                mouth = 0.2F + 0.12F * Mth.sin(time * 0.06F);
                gills = 0.15F + 0.15F * Mth.sin(time * 0.06F + 1.2F);
            }
            case WARN -> {
                mouth = Math.min(0.6F, t * 0.08F);
                gills = Math.min(1.0F, t * 0.2F);
            }
            case STRIKE -> {
                mouth = 1.0F;
                gills = 0.7F;
            }
            case DRAG -> {
                mouth = 0.3F;
                gills = 0.5F + 0.3F * Mth.sin(time * 0.5F);
            }
            case SWALLOW -> {
                mouth = t < 32 ? Math.min(1.0F, t / 6.0F) : Math.max(0.0F, 1.0F - (t - 32) / 6.0F);
                gills = 1.0F;
                reach = t < 8 ? 0.0F : t < 16 ? (t - 8) / 8.0F : Math.max(0.0F, 1.0F - (t - 16) / 14.0F);
            }
            case RETREAT -> {
                mouth = 0.04F;
                gills = 0.0F;
            }
            // Tok: ağır ağır nefes alır, solungaçları ardına kadar açık, jöle sızar.
            case FED -> {
                mouth = 0.1F + 0.25F * (0.5F + 0.5F * Mth.sin(time * 0.035F));
                gills = 0.7F + 0.3F * Mth.sin(time * 0.035F + 1.0F);
            }
            default -> {
                mouth = 0.2F;
                gills = 0.3F;
            }
        }
        model.pose(mouth, gills, reach);

        pose.pushPose();
        pose.translate(0.0, HeadEntity.CENTER, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partial, head.yRotO, head.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial, head.xRotO, head.getXRot())));
        pose.scale(-SCALE, -SCALE, SCALE);
        model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), Scp3000BodyView.dim(light));
        // Gözler karanlık suda soluk, hasta bir ışıkla parlar (örümcek gözleri gibi); avlanırken parlar, geri çekilirken söner.
        float glow = switch (head.state()) {
            case WARN, STRIKE, DRAG, SWALLOW -> 1.0F;
            case RETREAT, FED -> 0.15F;
            default -> 0.55F + 0.1F * Mth.sin(time * 0.03F);
        };
        model.render(pose, buffers.getBuffer(RenderType.eyes(EYES)), LightTexture.FULL_BRIGHT, glow, glow, glow, 1.0F);
        pose.popPose();
        super.render(head, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(HeadEntity head) {
        return TEXTURE;
    }
}
