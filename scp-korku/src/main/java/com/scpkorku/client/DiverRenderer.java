package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.DiverEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class DiverRenderer extends MobRenderer<DiverEntity, DiverModel> {
    static final ResourceLocation TEXTURE = new ResourceLocation(ScpKorku.MODID, "textures/entity/diver.png");

    public DiverRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DiverModel(ctx.bakeLayer(DiverModel.LAYER)), 0.5F);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, DiverEntity diver, float swing, float amount,
                               float partial, float age, float headYaw, float headPitch) {
                renderHeld(getParentModel(), diver, pose, buffers, light);
                diver.getFace().ifPresent(id -> renderFace(getParentModel(), BodyRenderer.eyeless(id), pose, buffers, light));
            }
        });
    }

    /**
     * Boşalan giysi yüzüstü devrilir ve yassılaşır. Dünya ekseninde çağrılır (modelin baş aşağı çevrilmesinden önce).
     *
     * @param kneel 0 ayakta, 1 diz çökmüş
     * @param fall  0 dik, 1 yerde
     */
    static void crumple(PoseStack pose, float kneel, float fall) {
        pose.scale(1.0F, 1.0F - 0.42F * fall, 1.0F);
        pose.translate(0.0F, 0.26F * fall - 0.56F * kneel * (1.0F - fall), 0.75F * fall);
        pose.mulPose(Axis.XP.rotationDegrees(-86.0F * fall));
    }

    /** Başlığın camına yapışmış yüz. */
    private static void renderFace(DiverModel model, ResourceLocation skin, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        model.head().translateAndRotate(pose);
        PoseStack.Pose at = pose.last();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(skin));
        float w = 1.75F / 16.0F, top = -6.25F / 16.0F, low = -2.75F / 16.0F, z = -5.43F / 16.0F;
        float[][] corners = {{-w, top, 0.125F, 0.125F}, {-w, low, 0.125F, 0.25F}, {w, low, 0.25F, 0.25F}, {w, top, 0.25F, 0.125F}};
        for (float[] c : corners) {
            out.vertex(at.pose(), c[0], c[1], z).color(0.80F, 0.88F, 0.84F, 1.0F).uv(c[2], c[3]).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light).normal(at.normal(), 0.0F, 0.0F, -1.0F).endVertex();
        }
        pose.popPose();
    }

    /** Sağ elindeki eşya. */
    static void renderHeld(DiverModel model, LivingEntity holder, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack stack = holder.getMainHandItem();
        if (stack.isEmpty()) return;
        pose.pushPose();
        model.arm(true).translateAndRotate(pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.translate(1.0F / 16.0F, 0.125F, -0.625F);
        Minecraft.getInstance().getItemRenderer().renderStatic(holder, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers,
                holder.level(), light, OverlayTexture.NO_OVERLAY, holder.getId());
        pose.popPose();
    }

    @Override
    protected void setupRotations(DiverEntity diver, PoseStack pose, float age, float yaw, float partial) {
        super.setupRotations(diver, pose, age, yaw, partial);
        float inert = Mth.lerp(partial, diver.inertAnimO, diver.inertAnim);
        if (inert > 0.0F) {
            // Yağmursuz kalınca yüzüstü yığılır.
            float fall = inert * inert;
            pose.translate(0.0F, 0.28F * fall, 0.9F * fall);
            pose.mulPose(Axis.XP.rotationDegrees(-88.0F * fall));
        }
        float swim = swim(diver, partial);
        if (swim > 0.0F) {
            // Su altında yüzüstü, başı önde süzülür.
            pose.mulPose(Axis.XP.rotationDegrees(-84.0F * swim));
            pose.translate(0.0F, -1.0F * swim, 0.3F * swim);
        }
        if (diver.staggerTicks > 0) {
            float k = Mth.sin((diver.staggerTicks - partial) / 14.0F * Mth.PI);
            pose.mulPose(Axis.XP.rotationDegrees(14.0F * k));
        }
    }

    /** 0 = ayakta, 1 = yatay. Dört ayak gidenler suda önce doğrulur gibi görünmesin diye geç yatar. */
    static float swim(DiverEntity diver, float partial) {
        float k = Mth.lerp(partial, diver.swimAnimO, diver.swimAnim);
        if (diver.getMood().crawls()) k = Math.max(0.0F, k * 2.0F - 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    /** Sudayken başlığın camından solgun bir ışık sızar: yaklaştığı suyun altından belli olur. */
    @Override
    public void render(DiverEntity diver, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(diver, yaw, partial, pose, buffers, light);
        float glow = Mth.lerp(partial, diver.glowAnimO, diver.glowAnim);
        if (glow <= 0.0F || diver.isInvisible()) return;
        float swim = swim(diver, partial), body = Mth.rotLerp(partial, diver.yBodyRotO, diver.yBodyRot) * Mth.DEG_TO_RAD;
        float ahead = Mth.lerp(swim, 0.32F, 1.25F), time = diver.tickCount + partial + diver.getId() * 31;
        float flicker = 0.88F + 0.12F * Mth.sin(time * 0.19F) * Mth.sin(time * 0.61F);
        pose.pushPose();
        pose.translate(-Mth.sin(body) * ahead, Mth.lerp(swim, 1.6F, 0.35F), Mth.cos(body) * ahead);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        float dist = Mth.sqrt((float) entityRenderDispatcher.distanceToSqr(diver));
        SubmarineRenderer.halo(pose.last().pose(), buffers.getBuffer(SubmarineRenderer.Glow.TYPE), 0.55F + dist * 0.03F,
                0.62F, 1.0F, 0.80F, Mth.lerp(swim, 0.5F, 0.85F) * glow * flicker); // su ışığı boğar
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(DiverEntity diver) {
        return TEXTURE;
    }
}
