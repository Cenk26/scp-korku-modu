package com.scpkorku.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.Depths;
import com.scpkorku.scp1861.Melting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/** Su dünyasının ışığı ve sisi: gökyüzü yok, yirmi otuz blok ötesi kara yeşil su. */
public final class DepthsView extends DimensionSpecialEffects {
    DepthsView() {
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

    /** Başlığın solgun ışığı; sönmemiş fenerlerin sarısı suda yeşile çalar. */
    @Override
    public void adjustLightmapColors(ClientLevel level, float partial, float skyDarken, float blockFlicker, float skyLight, int blockX, int skyY, Vector3f colors) {
        colors.set(Math.max(colors.x * 0.80F, 0.22F), Math.max(colors.y * 0.95F, 0.35F), Math.max(colors.z * 0.95F, 0.34F));
    }

    private static boolean here() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && Depths.isDepths(p.level());
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
    public static final class DepthsEvents {
        private DepthsEvents() {}

        @SubscribeEvent
        public static void onFog(ViewportEvent.RenderFog event) {
            if (!here()) return;
            LocalPlayer p = Minecraft.getInstance().player;
            float t = p.tickCount + (float) event.getPartialTick();
            // Görüş ağır ağır açılıp daralır, sanki su nefes alıyormuş gibi.
            float far = 31.0F + 4.0F * Mth.sin(t * 0.011F);
            event.setNearPlaneDistance(1.0F);
            event.setFarPlaneDistance(far * (1.0F - 0.6F * Melting.amount(p, 0.0F)));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            if (!here()) return;
            event.setRed(0.012F);
            event.setGreen(0.040F);
            event.setBlue(0.041F);
        }
    }
}
