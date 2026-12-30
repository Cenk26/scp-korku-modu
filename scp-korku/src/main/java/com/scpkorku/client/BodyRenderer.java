package com.scpkorku.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.BodyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gözü ve ağzı olmayan bedenler: suda asılı, kolları iki yana açılmış, hafifçe sallanır. Birinin yerinde sen varsan
 * kendi kıyafetinle, yüzün silinmiş durursun.
 */
public class BodyRenderer extends EntityRenderer<BodyEntity> {
    private static final ResourceLocation SAILOR = new ResourceLocation(ScpKorku.MODID, "textures/entity/body_sailor.png");
    private static final ResourceLocation VILLAGER = new ResourceLocation(ScpKorku.MODID, "textures/entity/body_villager.png");
    private static final Map<ResourceLocation, ResourceLocation> ERASED = new HashMap<>(), EYELESS = new HashMap<>();

    private final PlayerModel<LivingEntity> wide, slim;
    private final VillagerModel<Villager> villager;

    public BodyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        wide = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        villager = new VillagerModel<>(ctx.bakeLayer(ModelLayers.VILLAGER));
        villager.root().getChild("head").getChild("hat").visible = false;
    }

    @Override
    public void render(BodyEntity body, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = body.tickCount + partial + body.getId() * 37 % 211;
        float sway = Mth.sin(t * 0.035F), drift = Mth.sin(t * 0.023F + 1.7F);
        pose.pushPose();
        if (body.isLying()) {
            // Sırtüstü: başı yastıkta, yüzü tavana dönük.
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, body.yRotO, body.getYRot())));
            pose.translate(0.0F, 0.16F + sway * 0.02F, -1.46F);
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
        } else {
            pose.translate(0.0F, 0.24F + 0.08F * sway, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partial, body.yRotO, body.getYRot())));
            pose.mulPose(Axis.ZP.rotationDegrees(3.5F * drift));
            pose.mulPose(Axis.XP.rotationDegrees(4.0F + 2.5F * sway));
        }
        pose.scale(-0.94F, -0.94F, 0.94F);
        pose.translate(0.0F, -1.501F, 0.0F);

        if (body.getKind() == BodyEntity.Kind.VILLAGER) {
            villager.root().getAllParts().forEach(p -> p.resetPose());
            villager.getHead().setRotation(0.16F + 0.05F * sway, 0.0F, 0.10F * drift);
            villager.root().getChild("right_leg").xRot = 0.14F * drift;
            villager.root().getChild("left_leg").xRot = -0.10F * sway;
            villager.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(VILLAGER)), light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            boolean self = body.getKind() == BodyEntity.Kind.SELF, thin = false;
            ResourceLocation skin = SAILOR;
            if (self) {
                UUID id = body.getOwner().orElse(body.getUUID());
                PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(id);
                thin = "slim".equals(info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(id));
                skin = erased(info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id));
            }
            PlayerModel<LivingEntity> model = thin ? slim : wide;
            pose(model, body.isLying(), sway, drift, self);
            float tone = self ? 0.82F : 1.0F;
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, OverlayTexture.NO_OVERLAY, tone * 0.95F, tone, tone, 1.0F);
        }
        pose.popPose();
        super.render(body, yaw, partial, pose, buffers, light);
    }

    private static void pose(PlayerModel<LivingEntity> m, boolean lying, float sway, float drift, boolean layers) {
        m.young = false;
        m.crouching = false;
        m.riding = false;
        m.attackTime = 0.0F;
        m.body.setRotation(0.0F, 0.0F, 0.0F);
        if (lying) {
            m.head.setRotation(0.05F, 0.0F, 0.0F);
            m.rightArm.setRotation(0.0F, 0.0F, 0.06F);
            m.leftArm.setRotation(0.0F, 0.0F, -0.06F);
            m.rightLeg.setRotation(0.0F, 0.0F, 0.03F);
            m.leftLeg.setRotation(0.0F, 0.0F, -0.03F);
        } else {
            m.head.setRotation(0.18F + 0.06F * sway, 0.0F, 0.14F * drift);
            m.rightArm.setRotation(-0.45F + 0.12F * drift, 0.0F, 0.42F + 0.10F * sway);
            m.leftArm.setRotation(-0.30F - 0.10F * drift, 0.0F, -0.48F - 0.10F * sway);
            m.rightLeg.setRotation(0.22F + 0.10F * sway, 0.0F, 0.05F);
            m.leftLeg.setRotation(0.05F - 0.12F * drift, 0.0F, -0.06F);
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        m.hat.visible = m.jacket.visible = m.rightSleeve.visible = m.leftSleeve.visible = m.rightPants.visible = m.leftPants.visible = layers;
    }

    // ------------------------------------------------------------------ silinmiş yüz

    /** Aynı kaplama, yüzü silinmiş (anıdaki tanımadık insanlar da böyle). */
    static ResourceLocation erased(ResourceLocation skin) {
        return ERASED.computeIfAbsent(skin, s -> erase(s, false));
    }

    /** Aynı yüz, ama gözlerinin yeri boş. */
    static ResourceLocation eyeless(UUID id) {
        PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(id);
        return EYELESS.computeIfAbsent(info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id), s -> erase(s, true));
    }

    /** Oyuncunun kaplaması ekran kartından okunur; yüzün yerine kendi teni sürülür. */
    private static ResourceLocation erase(ResourceLocation skin, boolean eyesOnly) {
        Minecraft.getInstance().getTextureManager().getTexture(skin).bind();
        int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w < 64 || h != w) return SAILOR;
        NativeImage img = new NativeImage(w, h, false);
        img.downloadTexture(0, false);
        int s = w / 64;
        // Ten rengi: gözlerin altındaki yanaklar.
        int cheek = mix(img.getPixelRGBA(9 * s, 14 * s), img.getPixelRGBA(14 * s, 14 * s), 0.5F);
        for (int y = 8 * s; y < 16 * s; y++) {
            for (int x = 8 * s; x < 16 * s; x++) {
                int row = y / s - 8, col = x / s - 8;
                if (eyesOnly) {
                    // Suda kalmış yüz: solgun; göz çukurları kapkara, altlarından kan akmış.
                    boolean socket = row == 4 && (col == 1 || col == 2 || col == 5 || col == 6), run = row > 4 && (col == 2 || col == 5);
                    int c = mix(shade(img.getPixelRGBA(x, y), 0.85F), FastColor.ABGR32.color(255, 120, 128, 112), 0.35F);
                    if (socket) c = FastColor.ABGR32.color(255, 6, 4, 10);
                    else if (run) c = mix(c, FastColor.ABGR32.color(255, 14, 12, 78), row == 5 ? 0.75F : 0.45F);
                    img.setPixelRGBA(x, y, c);
                    if (row >= 3) img.setPixelRGBA(x + 32 * s, y, 0);
                    continue;
                }
                if (row >= 3) {
                    // Gözlerin yeri belli belirsiz çukur.
                    boolean hollow = row == 4 && (col == 1 || col == 2 || col == 5 || col == 6);
                    img.setPixelRGBA(x, y, shade(cheek, hollow ? 0.78F : row == 5 ? 0.95F : 1.0F));
                }
                // Dış katmanda gözlük, sakal, maske varsa o da silinir.
                if (row >= 2) img.setPixelRGBA(x + 32 * s, y, 0);
            }
        }
        DynamicTexture texture = new DynamicTexture(img);
        return Minecraft.getInstance().getTextureManager().register("scpkorku_erased", texture);
    }

    private static int mix(int a, int b, float k) {
        return FastColor.ABGR32.color(255, (int) Mth.lerp(k, FastColor.ABGR32.blue(a), FastColor.ABGR32.blue(b)),
                (int) Mth.lerp(k, FastColor.ABGR32.green(a), FastColor.ABGR32.green(b)), (int) Mth.lerp(k, FastColor.ABGR32.red(a), FastColor.ABGR32.red(b)));
    }

    private static int shade(int c, float k) {
        return FastColor.ABGR32.color(255, (int) (FastColor.ABGR32.blue(c) * k), (int) (FastColor.ABGR32.green(c) * k), (int) (FastColor.ABGR32.red(c) * k));
    }

    @Override
    public ResourceLocation getTextureLocation(BodyEntity body) {
        return SAILOR;
    }
}
