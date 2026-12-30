package com.scpkorku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp469.AngelEntity;
import com.scpkorku.scp469.Scene;
import com.scpkorku.scp469.Scp469;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Tüy saplanan oyuncunun gördüğü: sürüklenirken savrulan bakış, sonra her yandan kapanan kanatlar ve karanlık. */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class CaughtView {
    private static final int FEATHERS = 64;

    private CaughtView() {}

    static void render(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        AngelEntity a = AngelChoir.holding(Minecraft.getInstance().player);
        if (a == null) return;
        Scene scene = a.scene();
        float age = a.sceneAge(partial), close = scene.closing(age);
        if (close <= 0) return;
        float dark = Mth.clamp((age - scene.drag() - Scp469.GAZE - 16) / 22.0F, 0, 1);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, AngelRenderer.TEXTURE);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        // gece karanlık, gündüz ağarık: dünyanın ışığıyla
        float day = 0.42F + 0.58F * a.level().getMaxLocalRawBrightness(Minecraft.getInstance().player.blockPosition()) / 15.0F;
        float cx = w / 2.0F, cy = h / 2.0F, reach = Mth.sqrt(w * w + h * h) / 2;
        for (int i = 0; i < FEATHERS; i++) {
            float hash = Mth.frac(i * 0.618034F), odd = Mth.frac(i * 0.754878F), late = hash * 0.28F;
            float k = Mth.clamp((close - late) / 0.72F, 0, 1);
            k = 1 - (1 - k) * (1 - k);
            if (k <= 0) continue;
            float angle = (i + odd * 0.9F) / FEATHERS * Mth.TWO_PI * 7 + Mth.sin(age * 0.09F + i) * 0.03F; // yedi tur: üst üste biner
            float ux = Mth.cos(angle), uy = Mth.sin(angle);
            float tip = reach * Mth.lerp(k, 1.35F, 0.02F + odd * 0.42F), length = reach * (1.0F + hash * 0.45F), half = reach * (0.075F + 0.075F * hash);
            float px = -uy * half, py = ux * half;
            float tx = cx + ux * tip, ty = cy + uy * tip, bx = cx + ux * (tip + length), by = cy + uy * (tip + length);
            float s = day * (0.50F + 0.50F * hash) * (1 - dark * 0.7F) * (1 - k * 0.18F);
            corner(out, m, bx - px, by - py, 64, 28, s);
            corner(out, m, tx - px, ty - py, 64, 0, s);
            corner(out, m, tx + px, ty + py, 71, 0, s);
            corner(out, m, bx + px, by + py, 71, 28, s);
        }
        BufferUploader.drawWithShader(out.end());
        int black = (int) (255 * (dark * dark * (3 - 2 * dark)));
        if (black > 0) g.fill(0, 0, w, h, black << 24);
        RenderSystem.enableDepthTest();
    }

    private static void corner(BufferBuilder out, Matrix4f m, float x, float y, float u, float v, float s) {
        out.vertex(m, x, y, 0).uv(u / 128, v / 128).color(s, s, s * 0.98F, 1.0F).endVertex();
    }

    /** Kanatlar kapanırken can, eşya çubuğu ve öteki göstergeler görünmez. */
    @SubscribeEvent
    public static void onCaughtHud(RenderGuiOverlayEvent.Pre event) {
        AngelEntity a = AngelChoir.holding(Minecraft.getInstance().player);
        if (a != null && !event.getOverlay().id().getPath().equals("angel_wings")) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onCaughtHand(RenderHandEvent event) {
        if (AngelChoir.holding(Minecraft.getInstance().player) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onCaughtCamera(ViewportEvent.ComputeCameraAngles event) {
        AngelEntity a = AngelChoir.holding(Minecraft.getInstance().player);
        if (a == null) return;
        float age = a.sceneAge((float) event.getPartialTick());
        float jolt = Mth.clamp(1 - age / 10.0F, 0, 1), drag = Mth.clamp((age - 8) / 14.0F, 0, 1) * (1 - a.scene().closing(age));
        // bakış, istese de istemese de onun yüzüne döner
        Vec3 way = a.getPosition((float) event.getPartialTick()).add(a.shownFace != null ? a.shownFace : new Vec3(0, a.size() * 1.9, 0))
                .subtract(event.getCamera().getPosition());
        float turn = Mth.clamp((age - 7) / Math.max(14.0F, a.scene().drag() * 0.7F), 0, 1);
        turn = turn * turn * (3 - 2 * turn);
        if (way.horizontalDistanceSqr() > 0.02) {
            event.setYaw(Mth.rotLerp(turn, event.getYaw(), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90));
            event.setPitch(Mth.lerp(turn, event.getPitch(), (float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG)));
        }
        event.setPitch(event.getPitch() - 13 * jolt * Mth.sin(Mth.clamp(age / 5.0F, 0, 1) * Mth.PI) + drag * 1.6F * Mth.sin(age * 0.8F));
        event.setRoll(event.getRoll() + 9 * jolt * Mth.sin(age * 0.6F) + drag * 5.0F * Mth.sin(age * 0.27F));
    }
}
