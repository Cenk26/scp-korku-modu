package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp009.FrozenStatueEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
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

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Donmuş heykeli oyuncunun kendi skin'iyle, kırmızıya boyanmış halde çizer; üstüne yarı saydam bir buz kabuğu giydirir.
 * Poz: öne eğilmiş, başı yukarıda, sağ kolu ileri uzanmış, koşar adım; sanki donmaktan kaçmaya çalışırken kalakalmış.
 * Mağaradaki köylü ve hayvanlar oyunun kendi modelleri ve kaplamalarıyla, aynı kırmızı boya ve buz kabuğuyla çizilir.
 */
public class FrozenStatueRenderer extends EntityRenderer<FrozenStatueEntity> {
    private static final ResourceLocation ICE = new ResourceLocation(ScpKorku.MODID, "textures/entity/frozen_statue_ice.png");

    private final PlayerModel<LivingEntity> wide;
    private final PlayerModel<LivingEntity> slim;
    private final PlayerModel<LivingEntity> shell;
    /** Her şeklin katmanları: model ve kaplaması. */
    private final Map<FrozenStatueEntity.Kind, List<Layer>> creatures = new EnumMap<>(FrozenStatueEntity.Kind.class);

    private record Layer(ModelPart root, ResourceLocation texture) {}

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

        ModelPart villager = ctx.bakeLayer(ModelLayers.VILLAGER);
        creatures.put(FrozenStatueEntity.Kind.VILLAGER, List.of(layer(villager, "villager/villager"), layer(villager, "villager/type/snow")));
        creatures.put(FrozenStatueEntity.Kind.COW, List.of(layer(ctx.bakeLayer(ModelLayers.COW), "cow/cow")));
        creatures.put(FrozenStatueEntity.Kind.SHEEP, List.of(layer(ctx.bakeLayer(ModelLayers.SHEEP), "sheep/sheep"), layer(ctx.bakeLayer(ModelLayers.SHEEP_FUR), "sheep/sheep_fur")));
        creatures.put(FrozenStatueEntity.Kind.PIG, List.of(layer(ctx.bakeLayer(ModelLayers.PIG), "pig/pig")));
        creatures.put(FrozenStatueEntity.Kind.WOLF, List.of(layer(ctx.bakeLayer(ModelLayers.WOLF), "wolf/wolf")));
        creatures.put(FrozenStatueEntity.Kind.CHICKEN, List.of(layer(ctx.bakeLayer(ModelLayers.CHICKEN), "chicken")));
    }

    private static Layer layer(ModelPart root, String texture) {
        return new Layer(root, new ResourceLocation("textures/entity/" + texture + ".png"));
    }

    private void renderCreature(FrozenStatueEntity entity, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean villager = entity.getKind() == FrozenStatueEntity.Kind.VILLAGER, drained = entity.isDrained();
        float r = drained ? 0.62F : 0.95F, g = drained ? 0.80F : 0.38F, b = drained ? 1.0F : 0.42F;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getYRot()));
        pose.scale(-1.0F, -1.0F, 1.0F);
        if (villager) {
            pose.scale(0.9375F, 0.9375F, 0.9375F);
            pose.mulPose(Axis.XP.rotationDegrees(10.0F)); // kaçarken öne eğilmiş
        }
        pose.translate(0.0F, -1.501F, 0.0F);
        List<Layer> layers = creatures.get(entity.getKind());
        for (Layer l : layers) {
            freeze(l.root, entity.getKind(), entity.getUUID().hashCode());
            l.root.render(pose, buffers.getBuffer(RenderType.entityTranslucent(l.texture)), light, OverlayTexture.NO_OVERLAY, r, g, b, 1.0F);
        }
        // Buz kabuğu: en dıştaki katmanın biraz şişirilmişi.
        float middle = 1.5F - entity.getBbHeight() * 0.5F;
        pose.translate(0.0F, middle, 0.0F);
        pose.scale(1.07F, 1.04F, 1.07F);
        pose.translate(0.0F, -middle, 0.0F);
        layers.get(layers.size() - 1).root.render(pose, buffers.getBuffer(RenderType.entityTranslucent(ICE)), light, OverlayTexture.NO_OVERLAY,
                drained ? 0.45F : 1.0F, 1.0F, 1.0F, drained ? 0.35F : 0.85F);
        pose.popPose();
    }

    /** Son anındaki duruş: köylü koşar adım, elleri öne uzanmış; hayvanların başı havada ya da yana dönük. */
    private static void freeze(ModelPart root, FrozenStatueEntity.Kind kind, int seed) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float a = Math.floorMod(seed, 100) / 100.0F, b = Math.floorMod(seed / 100, 100) / 100.0F;
        ModelPart head = root.getChild("head");
        head.yRot = (a - 0.5F) * 0.9F;
        head.xRot = -0.15F - 0.35F * b;
        if (kind == FrozenStatueEntity.Kind.VILLAGER) {
            root.getChild("arms").xRot = -1.35F;
            root.getChild("right_leg").xRot = 0.55F;
            root.getChild("left_leg").xRot = -0.65F;
        } else if (kind == FrozenStatueEntity.Kind.CHICKEN) {
            for (String part : new String[]{"beak", "red_thing"}) {
                root.getChild(part).xRot = head.xRot;
                root.getChild(part).yRot = head.yRot;
            }
            root.getChild("right_wing").zRot = 0.9F * b;
            root.getChild("left_wing").zRot = -0.9F * b;
            root.getChild("right_leg").xRot = 0.4F;
            root.getChild("left_leg").xRot = -0.4F;
        } else {
            float step = 0.25F + 0.35F * a;
            root.getChild("right_front_leg").xRot = step;
            root.getChild("left_hind_leg").xRot = step;
            root.getChild("left_front_leg").xRot = -step;
            root.getChild("right_hind_leg").xRot = -step;
        }
    }

    @Override
    public void render(FrozenStatueEntity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        if (entity.getKind() != FrozenStatueEntity.Kind.PLAYER) {
            renderCreature(entity, pose, buffers, light);
            super.render(entity, yaw, partialTicks, pose, buffers, light);
            return;
        }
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
