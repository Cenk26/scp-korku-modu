package com.scpkorku.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp3000.Amnesia;
import com.scpkorku.scp3000.MemoryScenes;
import com.scpkorku.scp3000.Scp3000Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * İstemcide anının içi ({@link MemoryScenes}): yürünemez, bir şeye dokunulamaz, el ve ekran yazıları görünmez; yalnızca
 * baş çevrilir. Görüntü eski bir fotoğraf gibi sıcak ve kumludur, beyaz bir parlamayla başlayıp biter. Her anının
 * kendi sesleri var (gerçek kayıtlar): okulda çocuklar, tebeşir ve zil, beşikte müzik kutusu ve devlerin uğultusu, cenazede yağmur, çan ve
 * hıçkırıklar, sofrada çatal bıçak ve saat, kumsalda dalgalar ve kuşlar, hastanede monitör, trende raylar, sahnede
 * alkış, soba başında ateş ve rüzgâr, düğünde eski bir vals. Son saniyelerde sesler kesilir, herkes sana bakar.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class MemorySceneView {
    private static final ResourceLocation VIGNETTE = new ResourceLocation("textures/misc/vignette.png");
    private static final int FLASH = 10;

    private static int lastScene = -1, next, startedAt;
    private static boolean started;

    private MemorySceneView() {}

    static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return Scp3000Network.Client.scene >= 0 && mc.player != null && MemoryScenes.inScene(mc.player);
    }

    // ------------------------------------------------------------------ kilit

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!active()) return;
        Input in = event.getInput();
        in.leftImpulse = 0.0F;
        in.forwardImpulse = 0.0F;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    /**
     * Oyuncu yerine çivilenir: eşyaların çarpışması yoktur, tutulmazsa sandalyenin içinden düşer ve sunucu onu durmadan
     * geri koyardı. Konum sunucuya gönderilmeden önce, önceki konumla birlikte düzeltilir; kamera hiç kımıldamaz.
     */
    @SubscribeEvent
    public static void onHold(TickEvent.PlayerTickEvent event) {
        if (event.player != Minecraft.getInstance().player || !active()) return;
        Vec3 at = MemoryScenes.seat(event.player.position(), MemoryScenes.Scene.values()[Scp3000Network.Client.scene]);
        event.player.setDeltaMovement(Vec3.ZERO);
        event.player.setPos(at);
        event.player.xo = event.player.xOld = at.x;
        event.player.yo = event.player.yOld = at.y;
        event.player.zo = event.player.zOld = at.z;
        event.player.fallDistance = 0.0F;
    }

    @SubscribeEvent
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (active()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (active() && "minecraft".equals(event.getOverlay().id().getNamespace())) event.setCanceled(true);
    }

    /** Bakılan bloğun siyah çerçevesi de görünmez. */
    @SubscribeEvent
    public static void onOutline(RenderHighlightEvent.Block event) {
        if (active()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (active()) event.setCanceled(true);
    }

    /** Anı yalnız senin: başka oyuncular görünmez. */
    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (active() && event.getEntity() != mc.player) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        int scene = Scp3000Network.Client.scene;
        if (player != null && scene != lastScene) {
            lastScene = scene;
            player.refreshDimensions();
            started = false;
        }
        if (scene < 0 || player == null) return;
        int t = ++Scp3000Network.Client.sceneTime;
        if (!MemoryScenes.inScene(player)) return;
        // Üstündeki iksirlerin kabarcıkları başını çevirince gözünün önünde uçuşmasın (anıda başka vanilla parçacık yok).
        mc.particleEngine.setLevel(mc.level);
        while (mc.options.keyDrop.consumeClick()) ;
        while (mc.options.keyInventory.consumeClick()) ;
        while (mc.options.keySwapOffhand.consumeClick()) ;
        while (mc.options.keyChat.consumeClick()) ;
        sounds(mc, player, MemoryScenes.Scene.values()[scene], t, Scp3000Network.Client.sceneLength);
    }

    // ------------------------------------------------------------------ sesler

    /**
     * Sahnenin altında baştan sona çalan kayıt. Herkes sana bakınca kısılır (stare: o sıradaki yüksekliği); müzik
     * kutusu ayrıca yavaşlayıp pesleşir. Anı bitince ya da boyut değişince susar.
     */
    private static final class Bed extends AbstractTickableSoundInstance {
        private final float loud, stare;
        private final boolean windsDown;
        private final int scene;

        Bed(SoundEvent sound, int scene, float loud, float stare, boolean windsDown) {
            super(sound, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.scene = scene;
            this.loud = loud;
            this.stare = stare;
            this.windsDown = windsDown;
            this.volume = 0.05F * loud;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            if (Scp3000Network.Client.scene != scene || !active()) {
                stop();
                return;
            }
            int into = Scp3000Network.Client.sceneTime - (Scp3000Network.Client.sceneLength - MemoryScenes.STARE_TICKS);
            float goal = into >= 0 ? stare : loud;
            volume += Mth.clamp(goal - volume, -0.06F, 0.05F);
            if (windsDown && into > 0) pitch = Math.max(0.5F, 1.0F - into / 95.0F);
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    private static void bed(Minecraft mc, SoundEvent sound, float loud, float stare, boolean windsDown) {
        mc.getSoundManager().play(new Bed(sound, Scp3000Network.Client.scene, loud, stare, windsDown));
    }

    private static void beds(Minecraft mc, MemoryScenes.Scene scene) {
        switch (scene) {
            case SCHOOL -> bed(mc, ModRegistry.MEM_KIDS.get(), 0.8F, 0.0F, false);
            case CRIB -> bed(mc, ModRegistry.MEM_CHIME.get(), 0.75F, 0.6F, true);
            case FUNERAL -> {
                bed(mc, ModRegistry.MEM_RAIN.get(), 0.55F, 0.35F, false);
                bed(mc, ModRegistry.MEM_ORGAN.get(), 0.6F, 0.0F, false);
                bed(mc, ModRegistry.MEM_TOLL.get(), 0.4F, 0.6F, false);
            }
            case DINNER -> {
                bed(mc, ModRegistry.MEM_MURMUR.get(), 0.75F, 0.0F, false);
                bed(mc, ModRegistry.MEM_CLOCK.get(), 0.25F, 0.7F, false);
            }
            case SHORE -> bed(mc, ModRegistry.MEM_WAVE.get(), 0.8F, 0.3F, false);
            case HOSPITAL -> {
                bed(mc, ModRegistry.MEM_BREATH.get(), 0.7F, 0.9F, true);
                bed(mc, ModRegistry.MEM_DOCTORS.get(), 0.6F, 0.0F, false);
            }
            case TRAIN -> bed(mc, ModRegistry.MEM_RAILS.get(), 0.75F, 0.3F, false);
            // Üç vuruş; alkış ardından (sounds).
            case STAGE -> mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(ModRegistry.MEM_KNOCKS.get(), 1.0F, 0.5F));
            case HEARTH -> {
                bed(mc, ModRegistry.MEM_FIRE.get(), 0.7F, 0.5F, false);
                bed(mc, ModRegistry.MEM_WIND.get(), 0.35F, 0.7F, false);
                bed(mc, ModRegistry.MEM_CLOCK.get(), 0.18F, 0.5F, false);
            }
            case WEDDING -> {
                bed(mc, ModRegistry.MEM_WALTZ.get(), 0.7F, 0.6F, true);
                bed(mc, ModRegistry.MEM_GUESTS.get(), 0.35F, 0.0F, false);
            }
        }
    }

    private static void sounds(Minecraft mc, LocalPlayer p, MemoryScenes.Scene scene, int t, int length) {
        RandomSource r = p.getRandom();
        boolean stare = t >= length - MemoryScenes.STARE_TICKS;
        if (!started) {
            started = true;
            next = t + 25;
            startedAt = t;
            play(mc, p, ModRegistry.SCP3000_WHISPER.get(), 0.5F, 1.0F, 0, 0, 0);
            beds(mc, scene);
        }
        if (scene == MemoryScenes.Scene.STAGE && t == startedAt + 55) bed(mc, ModRegistry.MEM_APPLAUSE.get(), 0.75F, 0.0F, false);
        if (t == length - 16) play(mc, p, ModRegistry.SCP3000_WHISPER.get(), 0.5F, 1.0F, 0, 0, 0);
        if (scene == MemoryScenes.Scene.SCHOOL && t == length - 45) play(mc, p, ModRegistry.MEM_BELL.get(), 0.6F, 1.0F, 4, 2.5, -4);
        if (scene == MemoryScenes.Scene.HOSPITAL) {
            // Monitör kalbinle atar, giderek hızlanır; herkes bakınca çizgi düzleşir.
            if (t == length - MemoryScenes.STARE_TICKS) play(mc, p, ModRegistry.MEM_FLATLINE.get(), 0.4F, 1.0F, 2, 0.4, -4);
            else if (!stare && t >= next) {
                play(mc, p, ModRegistry.MEM_MONITOR.get(), 0.32F, 1.0F, 2, 0.4, -4);
                next = t + Math.max(9, 21 - t / 14);
            }
            return;
        }
        if (stare || t < next) return;
        float pitch = 0.95F + r.nextFloat() * 0.1F;
        switch (scene) {
            case SCHOOL -> {
                // Öğretmen tahtaya yazıyor, arada bir köşeden kıkırdama
                if (r.nextInt(3) > 0) play(mc, p, ModRegistry.MEM_CHALK.get(), 0.9F, pitch, -2, 0.6, -6);
                else play(mc, p, ModRegistry.MEM_GIGGLE.get(), 0.45F, pitch, -5 + r.nextInt(9), 0.3, 1 + r.nextInt(2));
                next = t + 65 + r.nextInt(30);
            }
            case CRIB -> {
                play(mc, p, ModRegistry.MEM_GIANT.get(), 0.9F, pitch, r.nextBoolean() ? -2.5 : 2.5, 2.5, 0);
                next = t + 85 + r.nextInt(30);
            }
            case FUNERAL -> {
                play(mc, p, ModRegistry.MEM_SOB.get(), 0.4F, 0.88F + r.nextFloat() * 0.12F, -3 + r.nextInt(7), -0.3, 2 + r.nextInt(5));
                next = t + 75 + r.nextInt(50);
            }
            case DINNER -> {
                if (r.nextInt(5) == 0) {
                    play(mc, p, ModRegistry.MEM_LAUGH.get(), 0.5F, pitch, r.nextBoolean() ? -1 : 1, 0.2, -3);
                    next = t + 60;
                } else {
                    play(mc, p, ModRegistry.MEM_CLINK.get(), 0.6F, pitch, -1 + r.nextInt(3), -0.2, -1 - r.nextInt(4));
                    next = t + 18 + r.nextInt(35);
                }
            }
            case SHORE -> {
                play(mc, p, ModRegistry.MEM_BIRD.get(), 0.6F, pitch, -7 + r.nextInt(15), 6, 2 + r.nextInt(7));
                next = t + 50 + r.nextInt(50);
            }
            case TRAIN -> {
                play(mc, p, ModRegistry.MEM_WHISTLE.get(), 0.4F, pitch * 0.9F, 12, 2, -8);
                next = t + 170;
            }
            case STAGE -> {
                play(mc, p, ModRegistry.MEM_COUGH.get(), 0.35F, pitch, -5 + r.nextInt(11), -1, 6 + r.nextInt(5));
                next = t + 45 + r.nextInt(45);
            }
            case HEARTH -> {
                play(mc, p, ModRegistry.MEM_RADIO.get(), 0.25F, pitch, 2.5, 0.2, -4.5);
                next = t + 100 + r.nextInt(60);
            }
            case WEDDING -> {
                play(mc, p, r.nextInt(3) == 0 ? ModRegistry.MEM_LAUGH.get() : ModRegistry.MEM_TOAST.get(), 0.45F, pitch, r.nextBoolean() ? -5 : 5, 0, 1 + r.nextInt(4));
                next = t + 45 + r.nextInt(40);
            }
            default -> {}
        }
    }

    /** Anının içinde Minecraft müziği çalmaz. */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (Scp3000Network.Client.scene >= 0 && event.getSound() != null && event.getSound().getSource() == SoundSource.MUSIC) event.setSound(null);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        Scp3000Network.Client.scene = -1;
        Scp3000Network.Client.memory = 0.0F;
        Scp3000Network.Client.body = null;
        Amnesia.Client.clear();
        lastScene = -1;
    }

    private static void play(Minecraft mc, LocalPlayer p, SoundEvent sound, float volume, float pitch, double dx, double dy, double dz) {
        if (mc.level == null) return;
        mc.level.playLocalSound(p.getX() + dx, p.getEyeY() + dy, p.getZ() + dz, sound, SoundSource.AMBIENT, volume, Mth.clamp(pitch, 0.5F, 2.0F), false);
    }

    // ------------------------------------------------------------------ görüntü

    /** Sıcak, solgun, kumlu: eski bir fotoğraf gibi. Beyaz bir parlamayla açılır ve kapanır. */
    public static void render(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        if (!active()) return;
        float t = Scp3000Network.Client.sceneTime + partial;
        int length = Scp3000Network.Client.sceneLength;
        MemoryScenes.Scene scene = MemoryScenes.Scene.values()[Scp3000Network.Client.scene];
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Gece sahneleri ve ameliyathane daha soğuk
        boolean cold = scene == MemoryScenes.Scene.HOSPITAL, dark = scene == MemoryScenes.Scene.TRAIN || scene == MemoryScenes.Scene.STAGE;
        g.fill(0, 0, w, h, cold ? 0x26406A60 : dark ? 0x1E5A3A18 : 0x2C704A20);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        // fill saydamlığı kapatıp bırakır; açmazsak pus opak çizilir ve ortası simsiyah olur.
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        g.setColor(0.42F, 0.38F, 0.32F, 1.0F);
        g.blit(VIGNETTE, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();

        // Film kumu
        RandomSource r = RandomSource.create((long) (t * 3.0F));
        RenderSystem.enableBlend();
        for (int i = 0; i < 160; i++) {
            int x = r.nextInt(w), y = r.nextInt(h), size = 1 + r.nextInt(2);
            g.fill(x, y, x + size, y + size, r.nextBoolean() ? 0x22000000 : 0x22FFF4E0);
        }
        // Sobanın titreyen ışığı; trende pencereden geçen fener
        float warm = scene == MemoryScenes.Scene.HEARTH ? 0.05F + 0.035F * Mth.sin(t * 0.31F) + 0.03F * Mth.sin(t * 0.77F + 1.3F)
                : scene == MemoryScenes.Scene.TRAIN ? 0.22F * MemoryLight.passingLamp(t) : 0.0F;
        if (warm > 0.0F) {
            RenderSystem.enableBlend();
            g.fill(0, 0, w, h, ((int) (warm * 255.0F) << 24) | (scene == MemoryScenes.Scene.TRAIN ? 0xFFE6B4 : 0xFF8A30));
        }
        float flash = Math.max(1.0F - t / FLASH, (t - (length - FLASH - 6)) / FLASH);
        if (flash > 0.0F) {
            RenderSystem.enableBlend();
            g.fill(0, 0, w, h, ((int) (Mth.clamp(flash, 0.0F, 1.0F) * 255.0F) << 24) | 0xFFF8EC);
        }
    }
}
