package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp3000.MemoryPersonEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * Anıdaki tanımadık insanlar ({@link MemoryPersonModel}): her anının kendi kılıkları, yüzleri silinmiş. Tabuttaki ise
 * sensin: senin kaplaman, yüzü silinmiş (bkz. {@link BodyRenderer#erased}).
 */
public class MemoryPersonRenderer extends EntityRenderer<MemoryPersonEntity> {
    private static final ResourceLocation[] TEXTURES = java.util.Arrays.stream(MemoryPersonEntity.Look.values())
            .map(l -> new ResourceLocation(ScpKorku.MODID, "textures/entity/memory/" + l.name().toLowerCase(java.util.Locale.ROOT) + ".png"))
            .toArray(ResourceLocation[]::new);
    private final PlayerModel<LivingEntity> wide, slim;
    private final MemoryPersonModel model;

    public MemoryPersonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        wide = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        model = new MemoryPersonModel(ctx.bakeLayer(MemoryPersonModel.LAYER));
        shadowRadius = 0.0F;
    }

    @Override
    public void render(MemoryPersonEntity person, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        MemoryPersonEntity.Pose p = person.pose();
        float bodyYaw = Mth.rotLerp(partial, person.yRotO, person.getYRot());
        pose.pushPose();
        if (p == MemoryPersonEntity.Pose.LIE) {
            // Sırtüstü: yüzü tavana dönük, başı baktığı yönde.
            pose.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
            pose.translate(0.0F, 0.12F, -0.9F);
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        }
        MemoryPersonEntity.Look look = person.look();
        float s = 0.9375F * person.scale() * (look.child ? 0.66F : 1.0F);
        pose.scale(-s, -s, s);
        pose.translate(0.0F, -1.501F, 0.0F);
        if (person.owner().isPresent()) {
            self(person.owner().get(), pose, buffers, light);
        } else {
            // Oturanın kalçası konumundadır: 10 piksel aşağı.
            if (p.seated) pose.translate(0.0F, 0.625F, 0.0F);
            float t = person.tickCount + partial + person.getId() * 37 % 211;
            float still = Mth.clamp((person.stareTicks + partial) / 9.0F, 0.0F, 1.0F);
            model.pose(look, p, t, person.stareTicks > 0 ? still : 0.0F,
                    Mth.lerp(partial, person.headYawO, person.headYaw) * Mth.DEG_TO_RAD,
                    Mth.lerp(partial, person.headPitchO, person.headPitch) * Mth.DEG_TO_RAD);
            model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURES[look.ordinal()])), light, 1.0F);
        }
        pose.popPose();
        super.render(person, yaw, partial, pose, buffers, light);
    }

    /** Tabuttaki sen. */
    private void self(UUID id, PoseStack pose, MultiBufferSource buffers, int light) {
        PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(id);
        boolean thin = "slim".equals(info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(id));
        ResourceLocation skin = BodyRenderer.erased(info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id));
        PlayerModel<LivingEntity> m = thin ? slim : wide;
        m.young = m.crouching = m.riding = false;
        m.attackTime = 0.0F;
        m.body.setRotation(0.0F, 0.0F, 0.0F);
        m.head.setRotation(0.0F, 0.0F, 0.0F);
        m.rightLeg.setRotation(0.0F, 0.0F, 0.03F);
        m.leftLeg.setRotation(0.0F, 0.0F, -0.03F);
        // Elleri karnında kavuşmuş.
        m.rightArm.setRotation(-0.5F, -0.45F, 0.0F);
        m.leftArm.setRotation(-0.5F, 0.45F, 0.0F);
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        m.hat.visible = m.jacket.visible = m.rightSleeve.visible = m.leftSleeve.visible = m.rightPants.visible = m.leftPants.visible = true;
        m.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, OverlayTexture.NO_OVERLAY, 0.92F, 0.9F, 0.88F, 1.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(MemoryPersonEntity person) {
        return TEXTURES[person.look().ordinal()];
    }
}
