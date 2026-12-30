package com.scpkorku.client;

import com.mojang.blaze3d.audio.Channel;
import com.scpkorku.ScpKorku;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundEngineExecutor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent;
import net.minecraftforge.client.event.sound.PlayStreamingSourceEvent;
import net.minecraftforge.client.event.sound.SoundEngineLoadEvent;
import net.minecraftforge.client.event.sound.SoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTEfx;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Oyunun öteki seslerini boğar: SCP-469'un yanında ve Yankısız odada dünya pamuğun arkasından gelir gibi olur.
 * Çalan her kaynağa OpenAL'in alçak geçiren süzgecini takar; meleğin kendi sesleri süzülmez.
 *
 * <p>OpenAL çağrılarının hepsi oyunun ses iş parçacığında yapılır.</p>
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class Muffle {
    /** En derinde ses bu kadar kısılır ve tizlerinden bu kadarı kalır. */
    private static final float GAIN = 0.45F, HIGHS = 0.025F;

    private static volatile SoundEngine engine;
    /** Ses motoru yeniden yüklendikçe artar: eski süzgecin ve kaynakların hükmü kalmaz. */
    private static volatile int epoch;
    private static float asked;
    /** Meleğin yakınında oyunun kendi müziği başlamaz; çalan da 2 saniyede söner. */
    private static volatile boolean noMusic;
    private static float musicLeft = 1;

    // yalnız ses iş parçacığı
    private static final Set<Integer> SOURCES = new HashSet<>();
    private static int seen = -1, filter;
    private static boolean broken;
    private static float depth, silence;
    private static final Map<Integer, Float> MUSIC = new HashMap<>(); // kaynak ve asıl kazancı

    private Muffle() {}

    /** @param to 0 açık, 1 en boğuk; 1'in üstü (2'ye kadar) tam sessizliğe gider */
    static void set(float to) {
        if (Math.abs(to - asked) < 0.004F && (to > 0 || asked == 0)) return;
        asked = to;
        run(() -> apply(to));
    }

    /**
     * Oyunun müziğini susturur. {@code MusicManager.stopPlaying} her tick çağrılmamalı: müzik o tick başladıysa bekleme
     * sayacı taşar ve müzik sustuğu yerde her tick yeniden başlar; dosyası henüz yüklenmemişse de hiç durmaz.
     */
    static void music(Minecraft mc, boolean off) {
        noMusic = off;
        if (!off) {
            musicLeft = 1;
        } else if (musicLeft > 0) {
            musicLeft = Math.max(0, musicLeft - 0.025F);
            float left = musicLeft;
            run(() -> fade(left));
            if (left == 0) mc.getMusicManager().stopPlaying();
        }
    }

    private static void fade(float left) {
        fresh();
        MUSIC.keySet().removeIf(id -> !AL10.alIsSource(id) || AL10.alGetSourcei(id, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING);
        MUSIC.replaceAll((id, gain) -> gain < 0 ? AL10.alGetSourcef(id, AL10.AL_GAIN) : gain);
        MUSIC.forEach((id, gain) -> {
            AL10.alSourcef(id, AL10.AL_GAIN, gain * left);
            if (left == 0) AL10.alSourceStop(id);
        });
        AL10.alGetError();
    }

    private static boolean gameMusic(SoundInstance s) {
        return s.getSource() == SoundSource.MUSIC && !s.getLocation().getNamespace().equals(ScpKorku.MODID);
    }

    @SubscribeEvent
    public static void onMusicStarts(PlaySoundEvent event) {
        if (noMusic && event.getSound() != null && gameMusic(event.getSound())) event.setSound(null);
    }

    static float level() {
        return asked;
    }

    /** İşi oyunun ses iş parçacığına verir. */
    static void run(Runnable job) {
        SoundEngine e = engine;
        if (e == null) return;
        SoundEngineExecutor executor = ObfuscationReflectionHelper.getPrivateValue(SoundEngine.class, e, "f_120223_"); // executor
        if (executor != null) executor.execute(job);
    }

    static int source(Channel channel) {
        Integer id = ObfuscationReflectionHelper.getPrivateValue(Channel.class, channel, "f_83642_"); // source
        return id == null ? 0 : id;
    }

    @SubscribeEvent
    public static void onMuffledSound(PlaySoundSourceEvent event) {
        started(event);
    }

    @SubscribeEvent
    public static void onMuffledStream(PlayStreamingSourceEvent event) {
        started(event);
    }

    private static void started(SoundEvent.SoundSourceEvent event) {
        engine = event.getEngine();
        fresh();
        int id = source(event.getChannel());
        MUSIC.remove(id); // kaynak numaraları yeniden kullanılır
        if (gameMusic(event.getSound())) {
            if (noMusic) AL10.alSourceStop(id); // susturulduktan sonra yüklenmiş
            else MUSIC.put(id, -1.0F);
        }
        if (untouched(event.getSound())) {
            SOURCES.remove(id);
            return;
        }
        SOURCES.add(id);
        if (depth > 0) attach(id);
    }

    /** Meleğin sesleri, ölüm dosyası ve menü tıklamaları boğulmaz. */
    private static boolean untouched(SoundInstance s) {
        ResourceLocation id = s.getLocation();
        return s.getSource() == SoundSource.MASTER || id.getNamespace().equals(ScpKorku.MODID)
                && (id.getPath().startsWith("scp469.") || id.getPath().startsWith("dossier"));
    }

    private static void fresh() {
        if (seen == epoch) return;
        seen = epoch;
        SOURCES.clear();
        MUSIC.clear();
        filter = 0;
        broken = false;
    }

    private static void apply(float to) {
        fresh();
        depth = Math.min(1, to);
        silence = Math.max(0, Math.min(1, to - 1));
        SOURCES.removeIf(id -> !AL10.alIsSource(id));
        for (int id : SOURCES) attach(id);
        AL10.alGetError();
    }

    private static void attach(int id) {
        if (broken) return;
        try {
            if (filter == 0) {
                long device = ALC10.alcGetContextsDevice(ALC10.alcGetCurrentContext());
                if (!ALC10.alcIsExtensionPresent(device, "ALC_EXT_EFX")) {
                    broken = true;
                    return;
                }
                filter = EXTEfx.alGenFilters();
                EXTEfx.alFilteri(filter, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
            }
            if (depth > 0) {
                EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, (1 - (1 - GAIN) * depth) * (1 - silence));
                EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, (float) Math.pow(HIGHS, depth));
            }
            AL11.alSourcei(id, EXTEfx.AL_DIRECT_FILTER, depth > 0 ? filter : EXTEfx.AL_FILTER_NULL);
        } catch (Throwable t) { // ses kartı desteklemiyorsa oyun olduğu gibi duyulur
            broken = true;
        }
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MuffleLoad {
        @SubscribeEvent
        public static void onSoundEngine(SoundEngineLoadEvent event) {
            engine = event.getEngine();
            epoch++;
            asked = 0;
        }
    }
}
