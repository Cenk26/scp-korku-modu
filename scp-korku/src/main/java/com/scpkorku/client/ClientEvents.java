package com.scpkorku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.scpkorku.ModRegistry;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp009.Scp009;
import com.scpkorku.scp1861.Depths;
import com.scpkorku.scp1861.SubmarineInterior;
import com.scpkorku.scp990.Dreams;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

public final class ClientEvents {
    /** Vanilla toz kar buzlanma dokusu; kırmızıya boyanarak çizilir. */
    private static final ResourceLocation FROST_OVERLAY = new ResourceLocation("textures/misc/powder_snow_outline.png");

    private ClientEvents() {}

    private static boolean isInventory(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
    }

    private static boolean feetFrozen(LocalPlayer player) {
        return player != null && Scp009.stage(player) >= 2;
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModRegistry.FROZEN_STATUE.get(), FrozenStatueRenderer::new);
            event.registerEntityRenderer(ModRegistry.DIVER.get(), DiverRenderer::new);
            event.registerEntityRenderer(ModRegistry.SUBMARINE.get(), SubmarineRenderer::new);
            event.registerEntityRenderer(ModRegistry.BODY.get(), BodyRenderer::new);
            event.registerEntityRenderer(ModRegistry.REMAINS.get(), RemainsRenderer::new);
            event.registerEntityRenderer(ModRegistry.ANGEL.get(), AngelRenderer::new);
            event.registerEntityRenderer(ModRegistry.WHITE_FEATHER_ENTITY.get(), AngelFeatherRenderer::new);
            event.registerBlockEntityRenderer(ModRegistry.DARKENED_LIGHT_ENTITY.get(), DarkenedLightRenderer::new);
            event.registerEntityRenderer(ModRegistry.SCP3000_HEAD.get(), Scp3000HeadRenderer::new);
            event.registerEntityRenderer(ModRegistry.THROWN_AMNESTIC.get(), ThrownItemRenderer::new);
            event.registerEntityRenderer(ModRegistry.AMNESTIC_CLOUD.get(), NoopRenderer::new);
            event.registerEntityRenderer(ModRegistry.MEMORY_PERSON.get(), MemoryPersonRenderer::new);
            event.registerEntityRenderer(ModRegistry.SCP990.get(), DreamManRenderer::new);
        }

        @SubscribeEvent
        public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(DiverModel.LAYER, DiverModel::createLayer);
            event.registerLayerDefinition(RemainsRenderer.TOOTH, RemainsRenderer::createTooth);
            event.registerLayerDefinition(Scp3000HeadModel.LAYER, Scp3000HeadModel::createLayer);
            event.registerLayerDefinition(MemoryPersonModel.LAYER, MemoryPersonModel::createLayer);
            event.registerLayerDefinition(DreamManModel.LAYER, DreamManModel::createLayer);
        }

        @SubscribeEvent
        public static void registerParticles(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(ModRegistry.BLOOD_SPLASH.get(), BloodSplashParticle.Provider::new);
            event.registerSpriteSet(ModRegistry.WHITE_FEATHER.get(), WhiteFeatherParticle.Provider::new);
        }

        /** Kanlı yağmur üst dünyanın yağmurunu, ışığını ve sisini değiştirir. */
        @SubscribeEvent
        public static void registerSky(RegisterDimensionSpecialEffectsEvent event) {
            event.register(BuiltinDimensionTypes.OVERWORLD_EFFECTS, new BloodRainSky());
            event.register(SubmarineInterior.DIMENSION.location(), new SubmarineInside());
            event.register(Depths.DIMENSION.location(), new DepthsView());
            event.register(Dreams.DIMENSION.location(), new DreamSky());
        }

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.VIGNETTE.id(), "diving_helmet", SubmarineInside::renderHelmet);
            event.registerAboveAll("submarine_fade", SubmarineInside::renderFade);
            event.registerAboveAll("angel_wings", CaughtView::render);
            event.registerAboveAll("scp3000_memory", MemoryView::renderOverlay);
            event.registerAboveAll("scp3000_scene", MemorySceneView::render);
            event.registerAboveAll("scp990_dream", DreamView::render);
        }

        /** SCP-3000'in yakınında pusula ve saat şaşırır. */
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(MemoryView::registerItemProperties);
        }
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
    public static final class ForgeBus {
        /** Ayakları donan oyuncu envanterine ulaşamaz. */
        @SubscribeEvent
        public static void onScreenOpen(ScreenEvent.Opening event) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (isInventory(event.getNewScreen()) && feetFrozen(player)) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("message.scpkorku.no_inventory").withStyle(ChatFormatting.DARK_RED), true);
            }
        }

        /** Vanilla ölüm ekranının yerine SCP dosyalarının durduğu masa açılır. */
        @SubscribeEvent
        public static void onDeathScreenOpen(ScreenEvent.Opening event) {
            if (event.getNewScreen() == null || event.getNewScreen().getClass() != DeathScreen.class) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Component cause = ObfuscationReflectionHelper.getPrivateValue(
                    DeathScreen.class, (DeathScreen) event.getNewScreen(), "f_95907_"); // causeOfDeath
            event.setNewScreen(new DossierDeathScreen(cause, mc.level.getLevelData().isHardcore()));
        }

        /** SCP-009 enfeksiyonunda ekran kenarındaki buzlanma mavi değil kırmızı olur (normal toz karda mavi kalır). */
        @SubscribeEvent
        public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || !Scp009.isInfected(player)) return;
            ResourceLocation id = event.getOverlay().id();

            if (id.equals(VanillaGuiOverlay.FROSTBITE.id())) {
                float alpha = player.getPercentFrozen();
                if (alpha <= 0.0F) return;
                event.setCanceled(true);
                GuiGraphics g = event.getGuiGraphics();
                int w = event.getWindow().getGuiScaledWidth();
                int h = event.getWindow().getGuiScaledHeight();
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                g.setColor(1.0F, 0.22F, 0.26F, alpha);
                g.blit(FROST_OVERLAY, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
                g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                RenderSystem.depthMask(true);
                RenderSystem.enableDepthTest();
            } else if (id.equals(VanillaGuiOverlay.PLAYER_HEALTH.id()) && player.isFullyFrozen()
                    && Minecraft.getInstance().gui instanceof ForgeGui gui) {
                // Vanilla donmuşken mavi buz kalpleri seçer, Forge da çizmeden önce rengi beyaza sıfırlar.
                // Bu yüzden kalpleri biz çizdiriyoruz: donmayı geçici sıfırlayıp normal kalpleri seçtiriyor,
                // Forge'un hazırlığından SONRA normalden koyu kırmızıya boyuyoruz.
                event.setCanceled(true);
                if (Minecraft.getInstance().options.hideGui || !gui.shouldDrawSurvivalElements()) return;
                GuiGraphics g = event.getGuiGraphics();
                int frozen = player.getTicksFrozen();
                player.setTicksFrozen(0);
                gui.setupOverlayRenderState(true, false);
                g.setColor(0.6F, 0.5F, 0.5F, 1.0F);
                gui.renderHealth(event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight(), g);
                g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                player.setTicksFrozen(frozen);
            }
        }

        /** Envanter açıkken ayaklar donarsa envanter kapanır. */
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (isInventory(mc.screen) && feetFrozen(mc.player)) {
                mc.setScreen(null);
            }
        }
    }
}
