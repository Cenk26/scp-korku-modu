package com.scpkorku.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp3000.Amnesia;
import com.scpkorku.scp3000.HeadEntity;
import com.scpkorku.scp3000.Scp3000;
import com.scpkorku.scp3000.Scp3000Network;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * SCP-3000'in istemcideki hafıza kaybı: eşyaların adı "???" olur, pusula ve saat şaşırır, ad etiketleri kaybolur,
 * sohbet geçmişi boşalır, ekranın kenarları solgun bir pusla silinir. Yutulma sahnesi de burada. Derecesini sunucu
 * gönderir ({@link Scp3000Network.Client#memory}). İksirle unutulan eşya adları {@link Amnesia}'dan gelir.
 */
public final class MemoryView {
    private static final ResourceLocation VIGNETTE = new ResourceLocation("textures/misc/vignette.png");
    private static boolean chatCleared;
    private static int chatTimer;

    private MemoryView() {}

    static float memory() {
        return Scp3000Network.Client.memory;
    }

    /** Bu eşyanın adı unutuldu mu? Hafıza azaldıkça daha çok eşya unutulur; hangisi olduğu eşyaya göre sabittir. */
    public static boolean forgotten(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (Amnesia.Client.forgotItem(stack.getItem())) return true;
        float m = memory();
        if (m < 0.15F) return false;
        int hash = (BuiltInRegistries.ITEM.getKey(stack.getItem()).hashCode() * 0x9E3779B1) >>> 8;
        return hash % 100 < (m - 0.15F) / 0.55F * 100.0F;
    }

    /** Pusula, kurtarma pusulası ve saat: hafıza kaybında döner durur. Mod kurulumunda bir kez. */
    static void registerItemProperties() {
        wrap(Items.COMPASS, "angle", 0.021F);
        wrap(Items.RECOVERY_COMPASS, "angle", -0.017F);
        wrap(Items.CLOCK, "time", 0.013F);
    }

    private static void wrap(Item item, String name, float speed) {
        ResourceLocation id = new ResourceLocation(name);
        ItemPropertyFunction vanilla = ItemProperties.getProperty(item, id);
        if (vanilla == null) return;
        ItemProperties.register(item, id, (stack, level, entity, seed) -> {
            if (memory() < 0.15F || level == null) return vanilla.call(stack, level, entity, seed);
            float t = level.getGameTime() + seed * 0.37F;
            return Mth.positiveModulo(t * speed + Mth.sin(t * 0.09F) * 0.12F + Mth.sin(t * 0.031F) * 0.3F, 1.0F);
        });
    }

    @Nullable
    private static HeadEntity swallowedBy(LocalPlayer p) {
        return p != null && p.getVehicle() instanceof HeadEntity head && head.state() == HeadEntity.State.SWALLOW ? head : null;
    }

    /** Ekranın kenarını silen solgun pus (hafıza) ve yutulurkenki karartı. */
    static void renderOverlay(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        float m = memory();
        if (m > 0.05F) {
            float a = Math.min(0.75F, m * 0.8F);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            // Kararmaz: kenarlar solgun bir pusla silinir (ekran rengi).
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            g.setColor(a * 0.62F, a * 0.6F, a * 0.56F, 1.0F);
            g.blit(VIGNETTE, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
        float dark = 0.0F;
        HeadEntity head = swallowedBy(mc.player);
        if (head != null) {
            float t = head.stateAge() + partial;
            dark = Math.max(dark, Mth.clamp((t - Scp3000.SWALLOW_PULL) / (Scp3000.SWALLOW_DARK - Scp3000.SWALLOW_PULL), 0.0F, 1.0F));
        }
        if (dark > 0.0F) {
            RenderSystem.enableBlend();
            g.fill(0, 0, w, h, ((int) (Mth.clamp(dark, 0.0F, 1.0F) * 255.0F) << 24));
        }
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
    public static final class MemoryEvents {
        private MemoryEvents() {}

        @SubscribeEvent
        public static void onTooltip(ItemTooltipEvent event) {
            if (!event.getToolTip().isEmpty() && forgotten(event.getItemStack())) {
                event.getToolTip().set(0, Component.literal("???").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
        }

        /** Elindekinin adı ekranda belirmez. */
        @SubscribeEvent
        public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null && event.getOverlay().id().equals(VanillaGuiOverlay.ITEM_NAME.id()) && forgotten(p.getMainHandItem())) {
                event.setCanceled(true);
            }
        }

        /** Yanındakilerin adını hatırlamazsın. */
        @SubscribeEvent
        public static void onNameTag(RenderNameTagEvent event) {
            if (memory() >= 0.3F && event.getEntity() instanceof Player) event.setResult(Event.Result.DENY);
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            // Sohbet geçmişi: eşiği ilk geçişte ve derinlerde ara sıra boşalır.
            float m = memory();
            if (m >= 0.45F && !chatCleared) {
                chatCleared = true;
                mc.gui.getChat().clearMessages(false);
            } else if (m < 0.3F) {
                chatCleared = false;
            }
            if (m >= 0.6F && ++chatTimer > 900 && mc.player.getRandom().nextInt(300) == 0) {
                chatTimer = 0;
                mc.gui.getChat().clearMessages(false);
            }
            heartbeat(mc);
        }

        /** Yutulurken: karanlıkta, uzaktan, yavaşlayan bir kalp atışı. */
        private static void heartbeat(Minecraft mc) {
            HeadEntity head = swallowedBy(mc.player);
            if (head == null) return;
            int t = head.stateAge();
            float k;
            if (t == Scp3000.SWALLOW_DARK) k = 1.0F;
            else if (t == Scp3000.SWALLOW_DARK + 16) k = 0.8F;
            else if (t == Scp3000.SWALLOW_DARK + 34) k = 0.55F;
            else if (t == Scp3000.SWALLOW_DARK + 55) k = 0.3F;
            else return;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModRegistry.SCP3000_HEARTBEAT.get(), 0.75F + k * 0.15F, k));
        }

        /** Yutulurken bakış boğaza, ağzın içine döner. */
        @SubscribeEvent
        public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
            Minecraft mc = Minecraft.getInstance();
            HeadEntity head = swallowedBy(mc.player);
            if (head == null || event.getCamera().isDetached()) return;
            float partial = (float) event.getPartialTick();
            float k = Mth.clamp((head.stateAge() + partial - 10.0F) / 18.0F, 0.0F, 1.0F);
            float yaw = Mth.rotLerp(partial, head.yRotO, head.getYRot()) + 180.0F;
            event.setYaw(Mth.rotLerp(k, event.getYaw(), yaw));
            event.setPitch(Mth.lerp(k, event.getPitch(), -Mth.lerp(partial, head.xRotO, head.getXRot())));
        }

        @SubscribeEvent
        public static void onHand(RenderHandEvent event) {
            if (swallowedBy(Minecraft.getInstance().player) != null) event.setCanceled(true);
        }
    }
}
