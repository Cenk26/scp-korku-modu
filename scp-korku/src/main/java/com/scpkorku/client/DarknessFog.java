package com.scpkorku.client;

import com.scpkorku.ScpKorku;
import com.scpkorku.scp575.Scp575;
import com.scpkorku.scp575.Scp575Network;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * SCP-575: ışığın işlemediği karanlık. Efekt varken ve oyuncu karanlıktayken dünya 2-3 blok ötede simsiyah bir sise
 * gömülür; ışık seviyesinden bağımsızdır, yani normal karanlıktan daha karanlıktır. Ana elde ışık tutan biraz daha
 * uzağı görür, aydınlığa yaklaştıkça sis açılır. Bakıp "orada bir şey var mı" diye doğrulamak mümkün olmaz.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class DarknessFog {
    /** 0 = normal, 1 = tam karanlık. Yavaşça çöker, daha hızlı kalkar. */
    private static float darkness, prevDarkness;
    private static float far = 2.5F;

    private DarknessFog() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        LocalPlayer player = Minecraft.getInstance().player;
        prevDarkness = darkness;
        if (player == null) {
            darkness = prevDarkness = 0.0F;
            return;
        }
        float target = 0.0F;
        float wantFar = far;
        if (Scp575.isHunting(player)) {
            BlockPos eye = BlockPos.containing(player.getEyePosition());
            int light = Scp575.light(player.level(), eye);
            if (Scp575.isShadow(player.level(), eye)) {
                target = 1.0F;
                wantFar = Scp575.holdsLight(player) ? 6.0F : 2.5F;
            } else if (light <= 8) {
                target = 1.0F;
                wantFar = 6.0F + (light - Scp575.DARK_MAX) * 3.0F;
            }
        }
        darkness = target > darkness ? Math.min(target, darkness + 0.025F) : Math.max(target, darkness - 0.05F);
        far += (wantFar - far) * 0.1F;
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        float d = (float) Mth.lerp(event.getPartialTick(), prevDarkness, darkness);
        if (d <= 0.0F) return;
        float end = Mth.lerp(d, event.getFarPlaneDistance(), far);
        if (end >= event.getFarPlaneDistance()) return;
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), end * 0.1F));
        event.setFarPlaneDistance(end);
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float d = (float) Mth.lerp(event.getPartialTick(), prevDarkness, darkness);
        if (d <= 0.0F) return;
        float k = 1.0F - d;
        event.setRed(event.getRed() * k);
        event.setGreen(event.getGreen() * k);
        event.setBlue(event.getBlue() * k);
    }

    /** Karanlıkta boşluğa vurmak: sunucu görünmez noktaya isabet edip etmediğine bakar. */
    @SubscribeEvent
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (Scp575.isHunting(event.getEntity())) {
            Scp575Network.CHANNEL.sendToServer(new Scp575Network.StrikeDarkness());
        }
    }
}
