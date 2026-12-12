package com.scpkorku.client;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * SCP-575 saldırganlaştıkça artan ambiyans. Sunucu gizli efektin gücüyle ne kadar tehlikede olunduğunu söyler:
 * 0 = karanlık çöktü, 1 = avlanıyor, 2 = avlanıyor ve çok yakında.
 * - Karanlık çökünce kafanın içinde alçak bir uğultu başlar; avlandıkça yükselir, uzaklaşınca söner.
 * - Avlanırken kalp atışı duyulur; çok yaklaşınca hızlanır ve güçlenir.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class DarknessAmbience {
    private static Drone drone;
    private static int heartbeatIn;

    private DarknessAmbience() {}

    /** -1 = yok, 0-2 = tehlike düzeyi. */
    static int danger(LocalPlayer player) {
        if (player == null) return -1;
        MobEffectInstance e = player.getEffect(ModRegistry.PREDATORY_DARKNESS.get());
        return e == null ? -1 : e.getAmplifier();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        int danger = danger(mc.player);

        if (danger >= 0 && (drone == null || drone.isStopped())) {
            drone = new Drone();
            mc.getSoundManager().play(drone);
        }

        if (danger >= 1) {
            if (--heartbeatIn <= 0) {
                heartbeatIn = danger == 2 ? 11 : 19;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModRegistry.SCP575_HEARTBEAT.get(), 1.0F,
                        danger == 2 ? 1.0F : 0.6F));
            }
        } else {
            heartbeatIn = 0;
        }
    }

    /** Döngüdeki uğultu: sesi tehlikeye göre yavaşça yükselir ve alçalır, tehlike geçince kendini kapatır. */
    private static final class Drone extends AbstractTickableSoundInstance {
        private float level;

        Drone() {
            super(ModRegistry.SCP575_DRONE.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0.001F;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            int danger = danger(Minecraft.getInstance().player);
            float target = switch (danger) {
                case 0 -> 0.35F;
                case 1 -> 0.7F;
                case 2 -> 1.0F;
                default -> 0.0F;
            };
            level += (target - level) * (target > level ? 0.04F : 0.03F);
            volume = Math.max(0.001F, level);
            if (danger < 0 && level < 0.01F) stop();
        }
    }
}
