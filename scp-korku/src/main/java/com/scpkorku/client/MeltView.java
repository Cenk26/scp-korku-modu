package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.DivingSuitItem;
import com.scpkorku.scp1861.Melting;
import com.scpkorku.scp1861.RemainsEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.util.List;

/**
 * Sıvıya dönüşmenin görüntüsü: dünya aşağı akar (melt gölgelendiricisi), bakış yere iner ve yana yatar, eller uzayıp
 * kaybolur; dışarıdan bakan bedenin çöküp yayıldığını görür.
 */
public final class MeltView {
    private static final ResourceLocation EFFECT = new ResourceLocation(ScpKorku.MODID, "shaders/post/melt.json");
    private static PostChain chain;
    /** Oyuncunun yere düşen gözü: son saniyelerini buradan izler. */
    private static RemainsEntity eye;
    private static CameraType view = CameraType.FIRST_PERSON;

    private MeltView() {}

    /** Ayakta duran beden çöker ve yere yayılır. */
    static void squash(PoseStack pose, float k) {
        if (k <= 0.0F) return;
        float s = k * k * (3 - 2 * k);
        pose.scale(1.0F + s * 1.1F, Math.max(0.03F, 1.0F - s * 0.97F), 1.0F + s * 1.1F);
    }

    // ------------------------------------------------------------------ giysinin boşalması

    static float kneel(float age) {
        float k = Mth.clamp(age / 45.0F, 0.0F, 1.0F);
        return k * k * (3 - 2 * k);
    }

    static float fall(float age) {
        float k = Mth.clamp((age - Melting.FALL) / 14.0F, 0.0F, 1.0F);
        return k * k;
    }

    /** Göz ağır ağır kararır. */
    static float shut(float age) {
        float k = Mth.clamp((age - 158.0F) / 20.0F, 0.0F, 1.0F);
        return k * k * (3 - 2 * k);
    }

    /** Dökülme anında bakış, yere düşen göze geçer; dünya oradan görünür. */
    private static void watch(Minecraft mc, LocalPlayer p) {
        if (!Melting.isPouring(p) || Melting.age(p, 0.0F) < Melting.SPILL) {
            if (eye == null) return;
            if (mc.getCameraEntity() == eye) mc.setCameraEntity(p);
            mc.options.setCameraType(view);
            eye = null;
            return;
        }
        if (eye != null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RemainsEntity r && r.isEyeOf(p) && r.tickCount < 100) eye = r;
        }
        if (eye == null) return;
        view = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(eye); // Gölgelendiriciyi kapatır; aşağıda yeniden açılır.
    }

    static boolean isWatching() {
        return eye != null && Minecraft.getInstance().getCameraEntity() == eye;
    }

    private static void stop(Minecraft mc) {
        if (chain == null) return;
        if (mc.gameRenderer.currentEffect() == chain) mc.gameRenderer.shutdownEffect();
        chain = null;
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
    public static final class MeltEvents {
        private MeltEvents() {}

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                Melting.clientClear();
                stop(mc);
                eye = null;
                return;
            }
            if (mc.isPaused()) return;
            Melting.clientTick(mc.level);
            LocalPlayer p = mc.player;
            watch(mc, p);
            if (Melting.isMelting(p)) {
                // Can akarken ekran her seferinde sarsılmasın.
                p.hurtTime = 0;
                if (chain == null || mc.gameRenderer.currentEffect() != chain) {
                    mc.gameRenderer.loadEffect(EFFECT);
                    chain = mc.gameRenderer.currentEffect();
                }
            } else if (chain != null) {
                stop(mc);
                p.refreshDimensions();
            }
        }

        @SubscribeEvent
        public static void onRenderTick(TickEvent.RenderTickEvent event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (event.phase != TickEvent.Phase.START || chain == null || p == null) return;
            List<PostPass> passes = ObfuscationReflectionHelper.getPrivateValue(PostChain.class, chain, "f_110009_"); // passes
            if (passes == null) return;
            for (PostPass pass : passes) {
                pass.getEffect().safeGetUniform("Amount").set(strength(p, event.renderTickTime));
                pass.getEffect().safeGetUniform("Clock").set((p.tickCount % 24000 + event.renderTickTime) / 20.0F);
            }
        }

        /** Yere düşen göz hâlâ görür: görüntü yalnızca ıslaktır. */
        private static float strength(LocalPlayer p, float partial) {
            if (!Melting.isPouring(p)) return Melting.amount(p, partial);
            float age = Melting.age(p, partial);
            return age < Melting.SPILL ? 0.26F * age / Melting.SPILL : 0.10F + 0.22F * Math.max(0.0F, 1.0F - (age - Melting.SPILL) / 26.0F);
        }

        /** Elleri yoktur artık: hiçbir şeye uzanamaz. */
        @SubscribeEvent
        public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || !Melting.isPouring(p)) return;
            event.setSwingHand(false);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onInventory(ScreenEvent.Opening event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null && p.isAlive() && Melting.isPouring(p) && event.getNewScreen() instanceof AbstractContainerScreen<?>) event.setCanceled(true);
        }

        /** Gözün bakışı: takla atarak düşer, yan yatar, boşalan giysiye döner. */
        private static void fromTheGround(ViewportEvent.ComputeCameraAngles event, LocalPlayer p) {
            float partial = (float) event.getPartialTick(), age = eye.tickCount + partial;
            float spin = (float) Math.pow(1.0F - Mth.clamp(age / 26.0F, 0.0F, 1.0F), 2.0);
            Vec3 to = p.getPosition(partial).add(0.0, Mth.lerp(fall(Melting.age(p, partial)), 0.85, 0.18), 0.0).subtract(event.getCamera().getPosition());
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F, pitch = (float) (-Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
            event.setYaw(yaw + spin * 70.0F);
            event.setPitch(pitch + spin * 500.0F);
            event.setRoll(38.0F + spin * 210.0F + Mth.sin(age * 0.05F) * 1.2F);
        }

        @SubscribeEvent
        public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || event.getCamera().isDetached()) return;
            if (isWatching()) {
                fromTheGround(event, p);
                return;
            }
            float k = Melting.amount(p, (float) event.getPartialTick());
            if (k <= 0.0F) return;
            float t = p.tickCount + (float) event.getPartialTick(), s = k * k;
            event.setRoll(event.getRoll() + s * 34.0F + Mth.sin(t * 0.09F) * 7.0F * k * (1.0F - k));
            event.setPitch(Mth.clamp(event.getPitch() - s * 12.0F + Mth.sin(t * 0.061F) * 4.0F * k, -90.0F, 90.0F));
            event.setYaw(event.getYaw() + Mth.sin(t * 0.047F) * 5.0F * k);
        }

        @SubscribeEvent
        public static void onFov(ViewportEvent.ComputeFov event) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || !event.usedConfiguredFov()) return;
            if (isWatching()) {
                event.setFOV(86.0);
                return;
            }
            float k = Melting.amount(p, (float) event.getPartialTick());
            if (k > 0.0F) event.setFOV(event.getFOV() * (1.0 + k * 0.22 + 0.05 * k * Math.sin((p.tickCount + event.getPartialTick()) * 0.13)));
        }

        /** Eller uzar, sarkar ve görünmez olur. */
        @SubscribeEvent
        public static void onHand(RenderHandEvent event) {
            LocalPlayer p = Minecraft.getInstance().player;
            float k = p == null ? 0.0F : Melting.amount(p, event.getPartialTick());
            if (k <= 0.0F) return;
            if (k > 0.55F || isWatching()) {
                event.setCanceled(true);
            } else if (Melting.isPouring(p)) {
                event.getPoseStack().translate(0.0F, -kneel(Melting.age(p, event.getPartialTick())) * 0.5F, 0.0F); // Kolları iki yana düşer.
            } else if (event.getHand() == InteractionHand.MAIN_HAND) {
                event.getPoseStack().translate(0.0F, -k * k * 2.2F, 0.0F);
                event.getPoseStack().scale(1.0F - k * 0.25F, 1.0F + k * 1.6F, 1.0F);
            }
        }

        @SubscribeEvent
        public static void onPlayer(RenderPlayerEvent.Pre event) {
            Player p = event.getEntity();
            float k = Melting.amount(p, event.getPartialTick());
            // Giysili olanı SubmarineInside çizer.
            if (DivingSuitItem.isWearing(p)) return;
            if (k >= 0.98F) {
                event.setCanceled(true);
            } else if (k > 0.0F && !event.isCanceled()) {
                event.getPoseStack().pushPose();
                squash(event.getPoseStack(), k);
            }
        }

        @SubscribeEvent
        public static void onPlayerDone(RenderPlayerEvent.Post event) {
            float k = Melting.amount(event.getEntity(), event.getPartialTick());
            if (k > 0.0F && k < 0.98F) event.getPoseStack().popPose();
        }
    }
}
