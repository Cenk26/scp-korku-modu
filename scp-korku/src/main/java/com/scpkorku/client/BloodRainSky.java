package com.scpkorku.client;

import org.joml.Matrix4f;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.Scp1861;
import com.scpkorku.scp1861.Scp1861Network;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * SCP-1861: kanlı yağmurun görüntüsü ve sesi. Yağmur her biyomda kırmızı yağar, dünya kırmızı bir sise ve loşluğa
 * gömülür. Sunucu yalnızca nerede yağdığını söyler; geçişleri burası yumuşatır.
 */
public final class BloodRainSky extends DimensionSpecialEffects.OverworldEffects {
    private static final ResourceLocation STREAKS = new ResourceLocation(ScpKorku.MODID, "textures/environment/blood_rain.png");
    /** Kanlı yağmurda görüş mesafesi. */
    private static final float FOG_FAR = 42.0F;
    private static final int EDGE = 30;

    /** 0 = sıradan hava, 1 = kanlı yağmurun ortası. */
    private static float level, levelO;
    private static DossierLoop ambience, music;

    private final float[] sizeX = new float[1024], sizeZ = new float[1024];
    private int soundTime;

    public BloodRainSky() {
        for (int i = 0; i < 32; i++) {
            for (int j = 0; j < 32; j++) {
                float dx = j - 16, dz = i - 16, d = Math.max(0.001F, Mth.sqrt(dx * dx + dz * dz));
                sizeX[i << 5 | j] = -dz / d;
                sizeZ[i << 5 | j] = dx / d;
            }
        }
    }

    static float strength(float partialTick) {
        return Mth.lerp(partialTick, levelO, level);
    }

    // ------------------------------------------------------------------ yağmur

    @Override
    public boolean renderSnowAndRain(ClientLevel world, int ticks, float partial, LightTexture lights, double camX, double camY, double camZ) {
        float blood = strength(partial), rain = world.getRainLevel(partial);
        if (blood <= 0.01F || rain <= 0.0F) return false;

        float r = Mth.lerp(blood, 0.45F, 0.50F), g = Mth.lerp(blood, 0.55F, 0.03F), b = Mth.lerp(blood, 0.85F, 0.04F);
        lights.turnOnLightLayer();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
        RenderSystem.setShader(GameRenderer::getParticleShader);
        RenderSystem.setShaderTexture(0, STREAKS);
        int cx = Mth.floor(camX), cy = Mth.floor(camY), cz = Mth.floor(camZ);
        int range = Minecraft.useFancyGraphics() ? 10 : 5;
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = cz - range; z <= cz + range; z++) {
            for (int x = cx - range; x <= cx + range; x++) {
                int ground = world.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                int y0 = Math.max(cy - range, ground), y1 = Math.max(cy + range, ground);
                if (y0 == y1) continue;
                int index = (z - cz + 16) * 32 + x - cx + 16;
                double sx = sizeX[index] * 0.5, sz = sizeZ[index] * 0.5;
                RandomSource random = RandomSource.create(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761);
                int phase = ticks + x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761 & 31;
                // Desen 32 tick'te bir başa döner; kesinti görünmesin diye tam sayı kadar kayar.
                float fall = -(phase + partial) / 32.0F * (2 + random.nextInt(2));
                double dx = x + 0.5 - camX, dz = z + 0.5 - camZ;
                float far = (float) Math.sqrt(dx * dx + dz * dz) / range;
                float alpha = Mth.clamp((1.0F - far * far) * 0.5F + 0.5F, 0.0F, 1.0F) * rain;
                // Yağmur görmeyen biyomlarda (çöl, kar) yalnızca kan yağar.
                pos.set(x, y0, z);
                if (world.getBiome(pos).value().getPrecipitationAt(pos) != Biome.Precipitation.RAIN) alpha *= blood;
                int light = LevelRenderer.getLightColor(world, pos.set(x, Math.max(ground, cy), z));
                buf.vertex(dx - sx, y1 - camY, dz - sz).uv(0.0F, y0 * 0.25F + fall).color(r, g, b, alpha).uv2(light).endVertex();
                buf.vertex(dx + sx, y1 - camY, dz + sz).uv(1.0F, y0 * 0.25F + fall).color(r, g, b, alpha).uv2(light).endVertex();
                buf.vertex(dx + sx, y0 - camY, dz + sz).uv(1.0F, y1 * 0.25F + fall).color(r, g, b, alpha).uv2(light).endVertex();
                buf.vertex(dx - sx, y0 - camY, dz - sz).uv(0.0F, y1 * 0.25F + fall).color(r, g, b, alpha).uv2(light).endVertex();
            }
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        lights.turnOffLightLayer();
        return true;
    }

    /** Yere düşen damlalar kırmızı sıçrar; yağmurun sesi kalın ve boğuktur. */
    @Override
    public boolean tickRain(ClientLevel world, int ticks, Camera camera) {
        if (level < 0.4F) return false;
        Minecraft mc = Minecraft.getInstance();
        float rain = world.getRainLevel(1.0F);
        if (rain <= 0.0F) return true;
        ParticleStatus status = mc.options.particles().get();
        int count = (int) (90 * rain * rain) / (status == ParticleStatus.ALL && Minecraft.useFancyGraphics() ? 1 : 2);
        RandomSource random = RandomSource.create(ticks * 312987231L);
        BlockPos eye = BlockPos.containing(camera.getPosition());
        BlockPos heard = null;
        for (int i = 0; i < count; i++) {
            BlockPos top = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, eye.offset(random.nextInt(21) - 10, 0, random.nextInt(21) - 10));
            if (Math.abs(top.getY() - eye.getY()) > 10 || top.getY() <= world.getMinBuildHeight()) continue;
            heard = top.below();
            if (status == ParticleStatus.MINIMAL) break;
            double x = random.nextDouble(), z = random.nextDouble();
            double h = Math.max(world.getBlockState(heard).getCollisionShape(world, heard).max(Direction.Axis.Y, x, z),
                    world.getFluidState(heard).getHeight(world, heard));
            world.addParticle(ModRegistry.BLOOD_SPLASH.get(), heard.getX() + x, heard.getY() + h, heard.getZ() + z, 0.0, 0.0, 0.0);
        }
        if (heard != null && random.nextInt(3) < soundTime++) {
            soundTime = 0;
            boolean roof = heard.getY() > eye.getY() + 1
                    && world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, eye).getY() > eye.getY();
            world.playLocalSound(heard, roof ? SoundEvents.WEATHER_RAIN_ABOVE : SoundEvents.WEATHER_RAIN,
                    SoundSource.WEATHER, roof ? 0.12F : 0.2F, roof ? 0.5F : 0.75F, false);
        }
        return true;
    }

    /** SCP-469'un kulübesinin çevresinde gök seçilmez: yerini sisin karası alır. */
    @Override
    public boolean renderSky(ClientLevel world, int ticks, float partial, PoseStack pose, Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        return AngelGloom.level(partial) > 0.8F;
    }

    /** Gökten gelen ışık kızıllaşır ve loşlaşır; meşale ışığı olduğu gibi kalır. */
    @Override
    public void adjustLightmapColors(ClientLevel world, float partial, float skyDarken, float blockFlicker, float skyLight, int blockX, int skyY, Vector3f colors) {
        float k = strength(partial) * skyY / 15.0F * (1.0F - blockX / 15.0F * 0.8F);
        if (k > 0.0F) colors.mul(1.0F - 0.18F * k, 1.0F - 0.58F * k, 1.0F - 0.74F * k);
        AngelGloom.dim(partial, blockX, skyY, colors); // SCP-469'un kulübesinin çevresi
        // Dönen dalgıç karanlıkta da görür: başlığının solgun ışığı.
        if (SubmarineInside.returned()) colors.set(Math.max(colors.x, 0.17F), Math.max(colors.y, 0.19F), Math.max(colors.z, 0.16F));
    }

    // ------------------------------------------------------------------ sis, renk, uğultu

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            if (player == null) {
                level = levelO = 0.0F;
                if (ambience != null) mc.getSoundManager().stop(ambience);
                if (music != null) mc.getSoundManager().stop(music);
                ambience = music = null;
                return;
            }
            if (mc.isPaused()) return;
            levelO = level;
            float target = target(player);
            level = target > level ? Math.min(target, level + 1.0F / (14 * 20)) : Math.max(target, level - 1.0F / (7 * 20));
            ambience(mc);
        }

        private static float target(LocalPlayer player) {
            Scp1861Network.RainState rain = Scp1861Network.RainState.current;
            if (!rain.active() || player.level().dimension() != Level.OVERWORLD) return 0.0F;
            double d = Math.sqrt(Mth.square(player.getX() - rain.center().getX()) + Mth.square(player.getZ() - rain.center().getZ()));
            float k = (float) Mth.clamp((Scp1861.RADIUS + EDGE * 0.5 - d) / EDGE, 0.0, 1.0);
            // Yerin derinlerine ne sis iner ne kırmızılık.
            int ground = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ());
            boolean deep = player.getY() < ground - 12
                    && player.level().getBrightness(LightLayer.SKY, BlockPos.containing(player.getEyePosition())) == 0;
            return deep ? 0.0F : k;
        }

        private static void ambience(Minecraft mc) {
            if (level > 0.02F && (ambience == null || !mc.getSoundManager().isActive(ambience))) {
                ambience = new DossierLoop(ModRegistry.SCP1861_AMBIENCE.get(), SoundSource.AMBIENT);
                mc.getSoundManager().play(ambience);
            }
            if (ambience != null) {
                ambience.set(Math.max(0.001F, level * 0.6F), 1.0F);
                if (level <= 0.0F) {
                    mc.getSoundManager().stop(ambience);
                    ambience = null;
                }
            }
            if (level > 0.3F) mc.getMusicManager().stopPlaying();

            // Müzik, kırmızılık iyice çöktükten sonra uğultunun üstüne biner.
            if (level > 0.3F && (music == null || !mc.getSoundManager().isActive(music))) {
                music = new DossierLoop(ModRegistry.SCP1861_MUSIC.get(), SoundSource.MUSIC);
                mc.getSoundManager().play(music);
            }
            if (music != null) {
                music.set(Math.max(0.001F, (level - 0.3F) / 0.7F * 0.5F), 1.0F);
                if (level <= 0.3F) {
                    mc.getSoundManager().stop(music);
                    music = null;
                }
            }
        }

        /** SCP-575'in karanlığı önce gelir: o sisi kurduysa bu hiç çağrılmaz. */
        @SubscribeEvent(priority = EventPriority.LOW)
        public static void onRenderFog(ViewportEvent.RenderFog event) {
            float k = strength((float) event.getPartialTick());
            if (k <= 0.0F || event.getType() == FogType.LAVA || event.getType() == FogType.POWDER_SNOW) return;
            float want = event.getType() == FogType.WATER ? 18.0F : FOG_FAR;
            // Sis onun içinden gelir; ötesini biraz daha görür.
            if (SubmarineInside.returned()) want *= 1.6F;
            if (want >= event.getFarPlaneDistance()) return;
            // Uzaklık üstel azalır: sis düz değil, çökerek gelir.
            float end = (float) Math.exp(Mth.lerp(k, Math.log(event.getFarPlaneDistance()), Math.log(want)));
            event.setFarPlaneDistance(end);
            event.setNearPlaneDistance(Mth.lerp(k, Math.min(event.getNearPlaneDistance(), end), 2.0F));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            float k = strength((float) event.getPartialTick());
            if (k <= 0.0F) return;
            FogType in = event.getCamera().getFluidInCamera();
            if (in == FogType.LAVA || in == FogType.POWDER_SNOW) return;
            // Gündüz paslı kızıl, gece neredeyse kara.
            float bright = in == FogType.WATER ? 0.35F : Mth.clamp((event.getRed() + event.getGreen() + event.getBlue()) / 1.2F, 0.12F, 1.0F);
            event.setRed(Mth.lerp(k, event.getRed(), 0.36F * bright));
            event.setGreen(Mth.lerp(k, event.getGreen(), 0.075F * bright));
            event.setBlue(Mth.lerp(k, event.getBlue(), 0.065F * bright));
        }
    }
}
