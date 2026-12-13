package com.scpkorku.client;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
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
 * - Karanlık oyuncuyu ilk fark ettiğinde (efekt yokken belirince) uyanış parçası bir kez çalar; o sürerken uğultu
 *   kısılır. Av bitince parça 2 sn'de söner, sonraki avda baştan başlar.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class DarknessAmbience {
    /** Yalnızca istemcide çalındığı için kayıt gerekmez, sounds.json yeterli (bkz. DossierSounds). */
    private static final SoundEvent AWAKEN = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(ScpKorku.MODID, "scp575.awaken"));
    /** Uyanış parçası çalarken uğultunun çarpanı. */
    private static final float DRONE_DUCK = 0.35F;

    private static Drone drone;
    private static Awaken awaken;
    /** Önceki tick'te efekt var mıydı; uyanış yalnız yokken belirince başlar. */
    private static boolean wasHunted;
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

        // Yeni av: uyanış parçası baştan başlar. Av sürerken yeniden başlatılmaz; bitince parça kendini söndürür.
        if (danger >= 0 && !wasHunted) {
            if (awaken != null) mc.getSoundManager().stop(awaken);
            awaken = new Awaken();
            mc.getSoundManager().play(awaken);
        }
        wasHunted = danger >= 0;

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

    /** Uyanış parçası şu an duyuluyor mu (bitince ya da sönünce ses motoru onu bırakır). */
    private static boolean awakenPlaying() {
        return awaken != null && !awaken.isStopped() && Minecraft.getInstance().getSoundManager().isActive(awaken);
    }

    /** Uyanış parçası: bir kez çalar; efekt kaybolursa 2 sn'de söner ve durur. */
    private static final class Awaken extends AbstractTickableSoundInstance {
        private static final float VOLUME = 1.0F;
        private float fade = 1.0F;

        Awaken() {
            super(AWAKEN, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = false;
            delay = 0;
            volume = VOLUME;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            if (danger(Minecraft.getInstance().player) >= 0) return;
            fade -= 1.0F / 40.0F;
            if (fade <= 0.0F) {
                stop();
            } else {
                volume = VOLUME * fade;
            }
        }
    }

    /** Döngüdeki uğultu: sesi tehlikeye göre yavaşça yükselir ve alçalır, tehlike geçince kendini kapatır. */
    private static final class Drone extends AbstractTickableSoundInstance {
        private float level;
        /** Uyanış parçası sürerken kısma çarpanı; yumuşakça iner ve geri çıkar. */
        private float duck = 1.0F;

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
            float duckTarget = awakenPlaying() ? DRONE_DUCK : 1.0F;
            duck += (duckTarget - duck) * 0.05F;
            volume = Math.max(0.001F, level * duck);
            if (danger < 0 && level < 0.01F) stop();
        }
    }
}
