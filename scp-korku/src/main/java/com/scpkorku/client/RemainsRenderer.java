package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.RemainsEntity;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Yere dökülen gözler ve dişler ile bomboş yatan giysi. */
public class RemainsRenderer extends EntityRenderer<RemainsEntity> {
    static final ModelLayerLocation TOOTH = new ModelLayerLocation(new ResourceLocation(ScpKorku.MODID, "tooth"), "main");
    private static final ResourceLocation TEXTURE = new ResourceLocation(ScpKorku.MODID, "textures/entity/remains.png");
    private static final int RINGS = 8, SLICES = 14;
    private static final float RADIUS = 0.085F;

    private final ModelPart tooth;
    private final DiverModel suit;

    public RemainsRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        tooth = ctx.bakeLayer(TOOTH);
        suit = new DiverModel(ctx.bakeLayer(DiverModel.LAYER));
    }

    static LayerDefinition createTooth() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("tooth", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-1.0F, -1.0F, -1.0F, 2, 2, 2)
                .texOffs(8, 32).addBox(-1.0F, 1.0F, -0.5F, 1, 2, 1)
                .texOffs(8, 32).addBox(0.3F, 1.0F, -0.5F, 1, 2, 1), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void render(RemainsEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float still = Mth.lerp(partial, e.settledO, e.settled), roll = Mth.lerp(partial, e.rollO, e.roll) % 360.0F;
        pose.pushPose();
        switch (e.getKind()) {
            case EYE -> {
                pose.translate(0.0F, RADIUS, 0.0F);
                pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(still, e.getYRot(), Mth.rotLerp(partial, e.gazeYawO, e.gazeYaw))));
                pose.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(still, roll, Mth.lerp(partial, e.gazePitchO, e.gazePitch))));
                eyeball(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light);
            }
            case TOOTH -> {
                float size = 0.36F + (e.getId() * 7 % 5) * 0.03F;
                pose.translate(0.0F, 0.025F, 0.0F);
                pose.mulPose(Axis.YP.rotationDegrees(e.getYRot()));
                pose.mulPose(Axis.ZP.rotationDegrees(90.0F + roll * (1.0F - still)));
                pose.scale(size, size, size);
                tooth.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            }
            case SUIT -> {
                pose.mulPose(Axis.YP.rotationDegrees(180.0F - e.getYRot()));
                DiverRenderer.crumple(pose, 1.0F, 1.0F);
                pose.scale(-1.0F, -1.0F, 1.0F);
                pose.translate(0.0F, -1.501F, 0.0F);
                suit.crumple(999.0F, 1.0F, 1.0F, e.isOpen());
                suit.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(DiverRenderer.TEXTURE)), light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    /** Küre: dokunun ortası gözbebeği, +Z yönüne bakar. */
    private static void eyeball(PoseStack.Pose at, VertexConsumer out, int light) {
        for (int i = 0; i < RINGS; i++) {
            for (int j = 0; j < SLICES; j++) {
                point(at, out, light, i, j);
                point(at, out, light, i + 1, j);
                point(at, out, light, i + 1, j + 1);
                point(at, out, light, i, j + 1);
            }
        }
    }

    private static void point(PoseStack.Pose at, VertexConsumer out, int light, int ring, int slice) {
        float v = (float) ring / RINGS, u = (float) slice / SLICES;
        float lat = v * Mth.PI, lon = (u - 0.5F) * Mth.TWO_PI;
        float x = Mth.sin(lat) * Mth.sin(lon), y = Mth.cos(lat), z = Mth.sin(lat) * Mth.cos(lon);
        out.vertex(at.pose(), x * RADIUS, y * RADIUS, z * RADIUS).color(255, 255, 255, 255)
                .uv(u, v * 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(at.normal(), x, y, z).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(RemainsEntity e) {
        return TEXTURE;
    }
}
