package com.scpkorku.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp469.AngelEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * SCP-469'un kulübesinin çevresindeki karanlık: ağaçların arasına girdikçe gündüz ışığı söner, sis kararır. Meşale ışığı
 * olduğu gibi kalır. Melek kulübesinden ayrılınca orası da aydınlanır.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
final class AngelGloom {
    /** Karanlığın başladığı ve bütünüyle çöktüğü uzaklık; en karanlık yerde görülebilen uzaklık. */
    private static final float FAR = 52, NEAR = 18, SIGHT = 27;
    private static float level, levelO, warm;

    private AngelGloom() {}

    static float level(float partial) {
        return Mth.lerp(partial, levelO, level);
    }

    @SubscribeEvent
    public static void onGloomTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        levelO = level;
        if (mc.level == null || mc.player == null) {
            level = levelO = warm = 0;
            return;
        }
        if (mc.isPaused()) return;
        AngelEntity a = AngelChoir.angel();
        float want = 0, glow = 0;
        if (a != null && a.home() && !a.isRemoved()) {
            float k = Mth.clamp((FAR - (float) a.position().distanceTo(mc.player.position())) / (FAR - NEAR), 0, 1);
            want = k * k * (3 - 2 * k);
            glow = a.shownSwell;
        }
        level += Mth.clamp(want - level, -0.02F, 0.02F);
        warm += Mth.clamp(glow - warm, -0.02F, 0.02F);
    }

    static void dim(float partial, int blockX, int skyY, Vector3f colors) {
        float k = level(partial) * skyY / 15.0F * (1.0F - blockX / 15.0F * 0.9F);
        if (k > 0) colors.mul(1.0F - 0.80F * k, 1.0F - 0.77F * k, 1.0F - 0.70F * k);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onGloomFog(ViewportEvent.RenderFog event) {
        float k = level((float) event.getPartialTick());
        if (k <= 0 || event.getType() != FogType.NONE || event.getFarPlaneDistance() <= SIGHT) return;
        float end = (float) Math.exp(Mth.lerp(k, Math.log(event.getFarPlaneDistance()), Math.log(SIGHT)));
        event.setNearPlaneDistance(Mth.lerp(k, Math.min(event.getNearPlaneDistance(), end), 3.0F));
        event.setFarPlaneDistance(end);
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onGloomColor(ViewportEvent.ComputeFogColor event) {
        float k = level((float) event.getPartialTick());
        if (k <= 0 || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        k = 1 - (1 - k) * (1 - k);
        event.setRed(Mth.lerp(k, event.getRed(), 0.016F + 0.030F * warm));
        event.setGreen(Mth.lerp(k, event.getGreen(), 0.020F + 0.022F * warm));
        event.setBlue(Mth.lerp(k, event.getBlue(), 0.026F + 0.008F * warm));
    }
}
