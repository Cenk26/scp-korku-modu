package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp009.FrozenStatueEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * Donmuş heykeli oyuncunun kendi skin'iyle, kırmızıya boyanmış halde çizer; üstüne yarı saydam bir buz kabuğu giydirir.
 * Poz: öne eğilmiş, başı yukarıda, sağ kolu ileri uzanmış, koşar adım; sanki donmaktan kaçmaya çalışırken kalakalmış.
 */
public class FrozenStatueRenderer extends EntityRenderer<FrozenStatueEntity> {
    private static final ResourceLocation ICE = new ResourceLocation(ScpKorku.MODID, "textures/entity/frozen_statue_ice.png");

    private final PlayerModel<LivingEntity> wide;
    private final PlayerModel<LivingEntity> slim;
    private final PlayerModel<LivingEntity> shell;

    public FrozenStatueRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.wide = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
        this.slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        this.shell = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(new CubeDeformation(0.3F), false), 64, 64).bakeRoot(), false);
        shell.hat.visible = false;
        shell.jacket.visible = false;
        shell.leftSleeve.visible = false;
        shell.rightSleeve.visible = false;
        shell.leftPants.visible = false;
        shell.rightPants.visible = false;
        this.shadowRadius = 0.4F;
    }

    @Override
    public void render(FrozenStatueEntity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        UUID id = entity.getOwner().orElse(entity.getUUID());
        ResourceLocation skin;
        boolean isSlim;
        PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(id);
        if (info != null) {
            skin = info.getSkinLocation();
            isSlim = "slim".equals(info.getModelName());
        } else {
            skin = DefaultPlayerSkin.getDefaultSkin(id);
            isSlim = "slim".equals(DefaultPlayerSkin.getSkinModelName(id));
        }
        PlayerModel<LivingEntity> body = isSlim ? slim : wide;
        applyEscapePose(body);
        applyEscapePose(shell);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getYRot()));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        // Ayaklar sabit, gövde kaçarken öne eğilmiş.
        pose.translate(0.0F, 1.5F, 0.0F);
        pose.mulPose(Axis.XP.rotationDegrees(14.0F));
        pose.translate(0.0F, -1.5F, 0.0F);

        body.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY, 0.95F, 0.38F, 0.42F, 1.0F);
        shell.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(ICE)), light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.85F);
        pose.popPose();
        super.render(entity, yaw, partialTicks, pose, buffers, light);
    }

    private static void applyEscapePose(PlayerModel<LivingEntity> m) {
        m.attackTime = 0.0F;
        m.crouching = false;
        m.riding = false;
        m.young = false;

        m.head.setRotation(-0.40F, 0.0F, 0.0F);          // başı yukarıda, ileri bakıyor
        m.body.setRotation(0.0F, 0.0F, 0.0F);
        m.rightArm.setRotation(-1.60F, -0.10F, 0.05F);   // eli ileri uzanmış
        m.leftArm.setRotation(0.75F, 0.0F, -0.12F);      // diğer kol geride savrulmuş
        m.rightLeg.setRotation(0.60F, 0.0F, 0.0F);       // koşar adım
        m.leftLeg.setRotation(-0.70F, 0.0F, 0.0F);

        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    @Override
    public ResourceLocation getTextureLocation(FrozenStatueEntity entity) {
        return ICE;
    }
}
