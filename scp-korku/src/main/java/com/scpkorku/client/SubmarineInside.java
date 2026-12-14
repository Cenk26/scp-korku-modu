package com.scpkorku.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.Depths;
import com.scpkorku.scp1861.DivingSuitItem;
import com.scpkorku.scp1861.Melting;
import com.scpkorku.scp1861.Returned;
import com.scpkorku.scp1861.Scp1861Network;
import com.scpkorku.scp1861.SubmarineInterior;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Denizaltının içi ve dalgıç giysisi: koridorun karanlığı ve uğultusu, başlığın camından görünüş, giysili oyuncu,
 * binerken ve inerken kararan ekran.
 */
public final class SubmarineInside extends DimensionSpecialEffects {
    private static final ResourceLocation HELMET = new ResourceLocation(ScpKorku.MODID, "textures/gui/helmet_view.png");

    private static DossierLoop hum;
    private static boolean humDepths;
    private static int breathIn = 40;
    private static DiverModel suit;
    /** Dönen dalgıcın başlığındaki su: yağmur dindikçe alçalır. */
    private static float water, waterO;

    public SubmarineInside() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        return color;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return true;
    }

    private static boolean wearing() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && DivingSuitItem.isWearing(p);
    }

    /** Lambalar sönünce başlığın solgun yeşil ışığı kalır. */
    @Override
    public void adjustLightmapColors(ClientLevel level, float partial, float skyDarken, float blockFlicker, float skyLight, int blockX, int skyY, Vector3f colors) {
        float r = 0.075F, g = 0.066F, b = 0.060F;
        if (wearing()) {
            r = 0.15F;
            g = 0.25F;
            b = 0.20F;
        }
        colors.set(Math.max(colors.x, r), Math.max(colors.y * 0.92F, g), Math.max(colors.z * 0.82F, b));
    }

    // ------------------------------------------------------------------ ekran

    /** Elin ve dünyanın üstüne, can ve envanter çubuğunun altına çizilir. */
    static void renderHelmet(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (!wearing() || !mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() != mc.player || Returned.isOpen(mc.player)) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Yürürken başlık omuzlarda hafifçe oynar.
        float walk = Mth.lerp(partial, mc.player.oBob, mc.player.bob), dist = -Mth.lerp(partial, mc.player.walkDistO, mc.player.walkDist);
        float dx = Mth.sin(dist * Mth.PI) * walk * 12.0F, dy = Math.abs(Mth.cos(dist * Mth.PI)) * walk * 9.0F;
        if (water > 0.0F) renderWater(g, Mth.lerp(partial, waterO, water), mc.player, partial, w, h);
        int pad = 6;
        g.pose().pushPose();
        g.pose().translate(dx, dy, 0.0F);
        g.blit(HELMET, -pad, -pad, -90, 0.0F, 0.0F, w + pad * 2, h + pad * 2, w + pad * 2, h + pad * 2);
        g.pose().popPose();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Artık dalgıç olan oyuncu: başlığında kalan son su, ne kadar vakti olduğunu gösterir. */
    static boolean returned() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && Returned.is(p);
    }

    private static void renderWater(GuiGraphics g, float level, LocalPlayer p, float partial, int w, int h) {
        float t = p.tickCount + partial;
        // Başını çevirince su yana yatar.
        float turn = Mth.clamp(Mth.wrapDegrees(p.getViewYRot(partial) - Mth.rotLerp(partial, p.yBobO, p.yBob)) * 0.06F, -1.0F, 1.0F);
        float surface = h * (1.0F - level * 0.86F) - h * 0.03F;
        for (int x = 0; x < w; x += 2) {
            float side = (x - w * 0.5F) / w;
            int y = Math.round(surface + side * turn * h * 0.35F + Mth.sin(t * 0.07F + x * 0.021F) * 1.8F + Mth.sin(t * 0.11F - x * 0.047F) * 1.1F);
            g.fill(x, y, x + 2, y + 1, 0x70A8C4B8);
            g.fill(x, y + 1, x + 2, y + 3, 0x40355A50);
            g.fillGradient(x, y + 3, x + 2, Math.max(y + 3, h), 0x24284A42, 0x6A0E2420);
        }
        // Dolgu çizimi saydamlığı kapatıp bırakır; ardından başlık çizilecek.
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** 0 açık, 1 kapkara. */
    private static float darkness(float partial) {
        Scp1861Network.Fade f = Scp1861Network.Fade.current;
        if (f == null) return 0.0F;
        float t = Scp1861Network.Fade.age + partial;
        if (t < f.in()) return t / f.in();
        t -= f.in() + f.hold();
        return t < 0.0F ? 1.0F : Math.max(0.0F, 1.0F - t / f.out());
    }

    static void renderFade(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        float k = darkness(partial);
        if (k > 0.0F) g.fill(0, 0, w, h, (int) (255 * k * k * (3 - 2 * k)) << 24 | 0x030101);
        LocalPlayer p = Minecraft.getInstance().player;
        float shut = p == null || !Melting.isPouring(p) ? 0.0F : MeltView.shut(Melting.age(p, partial));
        if (shut > 0.0F) g.fill(0, 0, w, h, (int) (255 * shut) << 24 | 0x030101);
    }

    /** Boyut değişirken toprak desenli yükleme ekranı yerine karanlık. */
    private static final class Blackout extends ReceivingLevelScreen {
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            g.fill(0, 0, width, height, 0xFF030101);
        }
    }

    // ------------------------------------------------------------------ giysili oyuncu

    private static DiverModel suit() {
        if (suit == null) suit = new DiverModel(Minecraft.getInstance().getEntityModels().bakeLayer(DiverModel.LAYER));
        return suit;
    }

    private static void renderSuited(AbstractClientPlayer p, RenderPlayerEvent event) {
        float partial = event.getPartialTick();
        PoseStack pose = event.getPoseStack();
        float body = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), head = Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot);
        float amount = p.isPassenger() ? 0.0F : Math.min(1.0F, p.walkAnimation.speed(partial)), swing = p.walkAnimation.position(partial);
        pose.pushPose();
        boolean pouring = Melting.isPouring(p);
        float age = Melting.age(p, partial), kneel = MeltView.kneel(age), fall = MeltView.fall(age);
        if (!pouring) MeltView.squash(pose, Melting.amount(p, partial));
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - body));
        if (pouring) DiverRenderer.crumple(pose, kneel, fall);
        else if (p.deathTime > 0) pose.mulPose(Axis.ZP.rotationDegrees(Math.min(1.0F, Mth.sqrt((p.deathTime + partial - 1.0F) / 20.0F * 1.6F)) * 90.0F));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        DiverModel model = suit();
        model.wear(p, swing, amount, p.tickCount + partial, Mth.wrapDegrees(head - body), Mth.lerp(partial, p.xRotO, p.getXRot()), partial);
        if (pouring) model.crumple(age, kneel, fall, Returned.isOpen(p));
        model.renderToBuffer(pose, event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(DiverRenderer.TEXTURE)), event.getPackedLight(),
                OverlayTexture.pack(0.0F, !pouring && (p.hurtTime > 0 || p.deathTime > 0)), 1.0F, 1.0F, 1.0F, 1.0F);
        DiverRenderer.renderHeld(model, p, pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }

    // ------------------------------------------------------------------ olaylar

    // Adı "Events" olamaz: Forge dinleyicileri kısa sınıf adıyla ayırt eder, BloodRainSky.Events ile karışır.
    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
    public static final class InsideEvents {
        private InsideEvents() {}

        @SubscribeEvent
        public static void onPlayerRender(RenderPlayerEvent.Pre event) {
            if (event.getEntity() instanceof AbstractClientPlayer p && DivingSuitItem.isWearing(p) && !p.isSpectator()) {
                event.setCanceled(true);
                // Boşalan giysinin yerini ölünce kalıntısı alır.
                if (Melting.isPouring(p) ? p.isAlive() : Melting.amount(p, event.getPartialTick()) < 0.98F) renderSuited(p, event);
            }
        }

        /** Birinci şahısta da kendi kolun değil, giysinin kolu görünür. */
        @SubscribeEvent
        public static void onArm(RenderArmEvent event) {
            if (!DivingSuitItem.isWearing(event.getPlayer())) return;
            event.setCanceled(true);
            ModelPart arm = suit().arm(event.getArm() == HumanoidArm.RIGHT);
            arm.resetPose();
            arm.render(event.getPoseStack(), event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(DiverRenderer.TEXTURE)),
                    event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        }

        @SubscribeEvent
        public static void onScreen(ScreenEvent.Opening event) {
            if (event.getNewScreen() != null && event.getNewScreen().getClass() == ReceivingLevelScreen.class && darkness(0.0F) > 0.0F) {
                event.setNewScreen(new Blackout());
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null) {
                if (hum != null) mc.getSoundManager().stop(hum);
                hum = null;
                Scp1861Network.Fade.current = null;
                return;
            }
            if (mc.isPaused()) return;
            Scp1861Network.Fade f = Scp1861Network.Fade.current;
            if (f != null && ++Scp1861Network.Fade.age > f.in() + f.hold() + f.out()) Scp1861Network.Fade.current = null;

            boolean depths = Depths.isDepths(p.level());
            if (hum != null && humDepths != depths) {
                mc.getSoundManager().stop(hum);
                hum = null;
            }
            if (depths || SubmarineInterior.isInside(p.level())) {
                mc.getMusicManager().stopPlaying();
                if (hum == null || !mc.getSoundManager().isActive(hum)) {
                    hum = new DossierLoop(depths ? ModRegistry.SCP1861_DEPTHS.get() : ModRegistry.SCP1861_INSIDE.get(), SoundSource.AMBIENT);
                    humDepths = depths;
                    mc.getSoundManager().play(hum);
                }
                // Suyun altında makinenin sesi boğuklaşır.
                if (depths) hum.set(0.6F, 1.0F);
                else hum.set(p.isUnderWater() ? 0.35F : 0.5F, p.isUnderWater() ? 0.8F : 1.0F);
            } else if (hum != null) {
                mc.getSoundManager().stop(hum);
                hum = null;
            }
            Scp1861Network.RainState.age++;
            waterO = water;
            float want = returned() ? Math.max(0.02F, Scp1861Network.RainState.remaining()) : 0.0F;
            if (Melting.isPouring(p)) {
                // Son anda giysi içeriden dolar: su, artık kendisidir.
                water = Mth.approach(water, 1.08F, 1.1F / Melting.SPILL);
            } else {
                water = water <= 0.0F || want <= 0.0F ? want : Mth.approach(water, want, 0.004F);
            }
            if (water <= 0.0F) waterO = 0.0F;
            // Başlığın içinde kendi nefesini duyarsın.
            if (DivingSuitItem.isWearing(p) && --breathIn <= 0) {
                breathIn = p.isUnderWater() ? 72 : 88;
                p.playSound(ModRegistry.SCP1861_BREATH.get(), 0.35F, 1.05F);
            }
        }

        /** Onu artık hiçbir şey yaralayamaz, acıktıramaz: canı, açlığı ve havası gösterilmez. */
        @SubscribeEvent
        public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
            if (!returned()) return;
            ResourceLocation id = event.getOverlay().id();
            // Yere düşmüş bir gözün nişangâhı ve çantası olmaz.
            if (MeltView.isWatching() && (id.equals(VanillaGuiOverlay.CROSSHAIR.id()) || id.equals(VanillaGuiOverlay.HOTBAR.id())
                    || id.equals(VanillaGuiOverlay.EXPERIENCE_BAR.id()) || id.equals(VanillaGuiOverlay.ITEM_NAME.id()))) {
                event.setCanceled(true);
                return;
            }
            if (id.equals(VanillaGuiOverlay.PLAYER_HEALTH.id()) || id.equals(VanillaGuiOverlay.FOOD_LEVEL.id())
                    || id.equals(VanillaGuiOverlay.AIR_LEVEL.id()) || id.equals(VanillaGuiOverlay.ARMOR_LEVEL.id())) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFog(ViewportEvent.RenderFog event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || !SubmarineInterior.isInside(p.level()) || event.getType() == FogType.LAVA) return;
            boolean water = event.getType() == FogType.WATER;
            event.setNearPlaneDistance(water ? 0.5F : 2.0F);
            event.setFarPlaneDistance(water ? (wearing() ? 15.0F : 7.0F) : 21.0F);
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || !SubmarineInterior.isInside(p.level())) return;
            boolean water = event.getCamera().getFluidInCamera() == FogType.WATER;
            event.setRed(water ? 0.085F : 0.022F);
            event.setGreen(water ? 0.024F : 0.014F);
            event.setBlue(water ? 0.022F : 0.013F);
        }
    }
}
