package com.scpkorku.client;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp469.AngelEntity;
import com.scpkorku.scp469.QuietRoom;
import com.scpkorku.scp469.Scene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SCP-469'un duyulan yanı. Koro dokuz katmandır ve hepsi aynı anda, birbirine kilitli döner; hangilerinin duyulduğunu
 * meleğin uyanıklığı belirler: önce uzakta tek bir ses, sonra yanına katılanlar, sonunda bütün koro. Tüy saplandığı an
 * hepsi birden kesilir. Sessizken dünya boğuklaşır, arada uzaktan bir ağlama gelir.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class AngelChoir {
    private static final String[] LAYERS = {"solo", "near", "women", "men", "full", "lost1", "lost2", "lost3", "lost4"};
    private static final int VOICES = 5; // bundan sonrakiler yutulanların sesleri
    private static final float LOUDNESS = 0.80F;
    /** Uyanıklık sıfırken bu kadar beklenirse şarkı baştan başlar: ilk duyulan hep o tek ses olsun. */
    private static final int FORGET = 100;

    @Nullable
    private static AngelEntity angel;
    private static final List<Layer> CHOIR = new ArrayList<>();
    private static int generation, silent, weepIn = 80, rustleIn, quillIn;
    private static float hush, room;

    /** Ses iş parçacığında: bu kuşaktan çalmaya başlayan kaynaklar. */
    private static final Map<Integer, Integer> STARTED = new HashMap<>();
    private static int startedGeneration = -1;

    private AngelChoir() {}

    @Nullable
    static AngelEntity angel() {
        return angel;
    }

    /** Oyuncuyu şu an tutan melek; yoksa null. */
    @Nullable
    static AngelEntity holding(@Nullable LocalPlayer player) {
        return player != null && player.getVehicle() instanceof AngelEntity a && a.phase() == Scene.Phase.SEIZE ? a : null;
    }

    @SubscribeEvent
    public static void onChoirTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            angel = null;
            stop(mc);
            hush = room = 0;
            Muffle.set(0);
            Muffle.music(mc, false);
            return;
        }
        if (mc.isPaused()) return;
        LocalPlayer player = mc.player;
        Vec3 ear = mc.gameRenderer.getMainCamera().isInitialized() ? mc.gameRenderer.getMainCamera().getPosition() : player.getEyePosition();
        if (player.tickCount % 5 == 0 || angel != null && angel.isRemoved()) angel = find(mc, ear);

        double d = angel == null ? 999 : Math.max(0, angel.center().distanceTo(ear) - angel.shownSize);
        boolean on = angel != null && !angel.mute();
        Scene.Phase phase = angel == null ? Scene.Phase.REST : angel.phase();
        if (!on || d > 210 || phase == Scene.Phase.SEIZE || phase == Scene.Phase.DOCILE) stop(mc);
        else if (CHOIR.isEmpty() && d < 180) start(mc);

        Muffle.music(mc, on && d < (phase == Scene.Phase.FLIGHT ? 210 : 110)); // koronun duyulabildiği yerde oyunun müziği susar
        if (on) {
            float swell = angel.shownSwell;
            if (swell <= 0.002F) {
                if (++silent == FORGET) rewind();
            } else {
                silent = 0;
            }
            whisper(mc, player.getRandom(), phase, swell, d);
        }
        muffle(mc, player, on, phase, d);
    }

    @Nullable
    private static AngelEntity find(Minecraft mc, Vec3 ear) {
        AngelEntity best = null;
        double nearest = Double.MAX_VALUE;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof AngelEntity a && !a.isRemoved() && a.distanceToSqr(ear) < nearest) {
                nearest = a.distanceToSqr(ear);
                best = a;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- ağlama ve hışırtı

    private static void whisper(Minecraft mc, RandomSource r, Scene.Phase phase, float swell, double d) {
        Vec3 c = angel.center();
        if (phase == Scene.Phase.REST && swell < 0.03F) {
            if (d < 48 && --weepIn <= 0) {
                weepIn = 280 + r.nextInt(360);
                mc.level.playLocalSound(c.x, c.y, c.z, ModRegistry.SCP469_WEEP.get(), SoundSource.HOSTILE, 0.75F, 0.95F + r.nextFloat() * 0.1F, false);
            }
        } else {
            weepIn = Math.max(weepIn, 160);
        }
        // tüyler çıkarken: yalnız yanındayken duyulur, güzel şarkının altından
        if (--quillIn <= 0 && d < 13 && angel.shownPlumage > angel.shownPlumageO + 0.001F && phase != Scene.Phase.SEIZE) {
            quillIn = 7 + r.nextInt(13);
            mc.level.playLocalSound(c.x, c.y, c.z, ModRegistry.SCP469_QUILL.get(), SoundSource.HOSTILE, 0.55F, 0.85F + r.nextFloat() * 0.35F, false);
        }
        if (phase != Scene.Phase.SEIZE && --rustleIn <= 0) {
            rustleIn = (int) Mth.lerp(swell, 260, 26) + r.nextInt(40);
            if (d < 40) {
                mc.level.playLocalSound(c.x, c.y, c.z, ModRegistry.SCP469_RUSTLE.get(), SoundSource.HOSTILE,
                        0.25F + swell * 0.75F, 0.85F + r.nextFloat() * 0.25F, false);
            }
        }
    }

    // ---------------------------------------------------------------- boğuk dünya

    private static void muffle(Minecraft mc, LocalPlayer player, boolean on, Scene.Phase phase, double d) {
        if (player.tickCount % 20 == 0) room = QuietRoom.around(mc.level, BlockPos.containing(player.getEyePosition())) != null ? 0.62F : 0;
        float near = (float) Mth.clamp((46 - d) / 34, 0, 1), want = room;
        if (on) {
            want = Math.max(want, switch (phase) {
                case REST -> 0.74F * near;
                case FLIGHT -> 0.35F * near;
                case DOCILE -> 0.55F * near;
                case SEIZE -> near > 0 ? 1.55F : 0;
            });
        }
        boolean held = holding(player) != null;
        if (held) want = 1.96F;
        if (player.isDeadOrDying()) want = 0;
        boolean seized = phase == Scene.Phase.SEIZE && want > 1;
        if (seized) hush = want; // koroyla birlikte, aynı anda
        else hush = Mth.approach(hush, want, player.isDeadOrDying() ? 0.25F : 0.02F);
        Muffle.set(hush);
    }

    // ---------------------------------------------------------------- koro

    private static void start(Minecraft mc) {
        generation++;
        for (int i = 0; i < LAYERS.length; i++) {
            Layer layer = new Layer(i, generation);
            CHOIR.add(layer);
            mc.getSoundManager().play(layer);
        }
    }

    private static void stop(Minecraft mc) {
        if (CHOIR.isEmpty()) return;
        for (Layer layer : CHOIR) {
            layer.quit();
            mc.getSoundManager().stop(layer);
        }
        CHOIR.clear();
    }

    /** Katmanlar ayrı ayrı yüklenir ve farklı anlarda başlar; sonuncusu da başlayınca hepsi birden baştan alınır. */
    @SubscribeEvent
    public static void onLayerStarted(PlaySoundSourceEvent event) {
        if (!(event.getSound() instanceof Layer layer)) return;
        if (layer.generation != startedGeneration) {
            startedGeneration = layer.generation;
            STARTED.clear();
        }
        STARTED.put(layer.index, Muffle.source(event.getChannel()));
        if (STARTED.size() == LAYERS.length) together();
    }

    private static void rewind() {
        Muffle.run(() -> {
            if (STARTED.size() == LAYERS.length) together();
        });
    }

    private static void together() {
        int[] ids = STARTED.values().stream().mapToInt(Integer::intValue).toArray();
        for (int id : ids) if (!AL10.alIsSource(id)) return;
        AL10.alSourceStopv(ids);
        for (int id : ids) AL10.alSourcei(id, AL11.AL_SAMPLE_OFFSET, 0);
        AL10.alSourcePlayv(ids);
        AL10.alGetError();
    }

    /** Katmanın uyanıklığa göre payı. */
    static float share(int layer, float swell, int voices) {
        return switch (layer) {
            case 0 -> ramp(swell, 0.015F, 0.16F) * (1 - 0.35F * ramp(swell, 0.6F, 1.0F));
            case 1 -> ramp(swell, 0.14F, 0.40F);
            case 2 -> ramp(swell, 0.32F, 0.62F);
            case 3 -> ramp(swell, 0.50F, 0.80F);
            case 4 -> ramp(swell, 0.74F, 1.0F);
            // Her yutulan insan koroda duyulur: ilk ses hep var, sonrakiler ikişer ikişer dolar
            default -> Mth.clamp((voices - 1 - (layer - VOICES) * 2) / 2.0F, 0, 1) * ramp(swell, 0.10F + 0.12F * (layer - VOICES), 0.45F + 0.12F * (layer - VOICES));
        };
    }

    private static float ramp(float v, float from, float to) {
        float t = Mth.clamp((v - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static final class Layer extends AbstractTickableSoundInstance {
        private final int index, generation;

        Layer(int index, int generation) {
            super(SoundEvent.createVariableRangeEvent(new ResourceLocation(ScpKorku.MODID, "scp469.choir_" + LAYERS[index])),
                    SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
            this.index = index;
            this.generation = generation;
            looping = true;
            delay = 0;
            volume = 0;
            attenuation = Attenuation.NONE;
        }

        void quit() {
            volume = 0;
            stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            AngelEntity a = angel;
            if (a == null || mc.player == null) {
                volume = 0;
                return;
            }
            Vec3 ear = mc.gameRenderer.getMainCamera().getPosition(), way = a.center().subtract(ear);
            double dist = way.length(), d = Math.max(0, dist - a.shownSize);
            float swell = a.shownSwell;
            double range = a.phase() == Scene.Phase.FLIGHT ? 190 : Mth.lerp(swell, 30, 78);
            float far = (float) Math.pow(Mth.clamp(1.06 - d / range, 0, 1), 1.35);
            volume = LOUDNESS * share(index, swell, a.voices()) * far;
            // Önce bir yönden gelir; yükseldikçe katmanlar iki yana açılır, sonunda dört bir yandadır
            float spread = swell * (index == 0 ? 0.15F : 1.0F), side = ((index * 5) % LAYERS.length) / (LAYERS.length - 1.0F) * 2 - 1;
            Vec3 dir = dist < 0.01 ? new Vec3(0, 0, 1) : way.scale(1 / dist);
            dir = dir.yRot(side * spread * 1.5F);
            double r = 1.6 * (1 - 0.55 * spread * Mth.clamp(1.3 - d / 30, 0, 1));
            x = ear.x + dir.x * r;
            y = ear.y + dir.y * r;
            z = ear.z + dir.z * r;
        }
    }
}
