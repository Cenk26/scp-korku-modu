package com.scpkorku.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp990.DreamNetwork;
import com.scpkorku.scp990.DreamNetwork.Kind;
import com.scpkorku.scp990.DreamNetwork.DreamMsg;
import com.scpkorku.scp990.Dreams;
import com.scpkorku.scp990.Overlook;
import com.scpkorku.scp990.Voice;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * SCP-990'ın rüyası, oyuncunun gözünden: uykuya gömülüş, göz kırpışlarıyla değişen sahneler, altyazı, sesler, şehrin
 * mahalle mahalle kararması, parlama ve çalar saatle uyanış. Akışı sunucu verir ({@link Dreams}); gökyüzü, füzeler ve
 * patlama {@link DreamSky}'da.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class DreamView {
    private enum Mode { OFF, FALLING, LOADING, PLAYING, WAKING }

    private static final ResourceLocation VIGNETTE = new ResourceLocation("textures/misc/vignette.png");
    private static final ResourceLocation TYPEWRITER = new ResourceLocation(ScpKorku.MODID, "typewriter");
    private static final int CUT_CLOSED = 3, CUT_OPEN = 11, FADE_IN = 60;
    /** Şok dalgasının parlamadan sonra vardığı an (sesi scp990/blast.ogg'da aynı yerde). */
    static final int SHOCK = 86;

    private static Mode mode = Mode.OFF;
    /** Kipin yaşı ve rüyanın saati (tick). */
    private static int age, time;
    private static int total = 1, stage, cutAt = -100, cutTo, opened, alarmAt = -1, blastAt = -1;
    private static String segment = "";
    private static int line, lineAt = -1000, lineTicks;
    private static CameraType camera;
    private static boolean hidGui;
    private static DossierLoop air;
    /** Son söylenen söz. */
    private static SoundInstance voice;
    private static float airVolume;
    private static SoundInstance siren;
    private static int strayed;
    private static int swapAt = -100;
    private static float possessed, possessedO;

    private DreamView() {}

    // ------------------------------------------------------------------ durum (DreamSky ve DreamManRenderer da okur)

    static boolean inside() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && Dreams.inDream(p);
    }

    static float time(float partial) {
        return mode == Mode.PLAYING ? time + partial : 0.0F;
    }

    /** Rüyanın neresindeyiz: 0 başı, 1 parlama anı. */
    static float progress(float partial) {
        return Mth.clamp(time(partial) / total, 0.0F, 1.0F);
    }

    /** Parlamadan bu yana geçen süre; henüz olmadıysa -1. */
    static float blast(float partial) {
        return mode == Mode.PLAYING && blastAt >= 0 ? time - blastAt + partial : -1.0F;
    }

    static float mouth(float partial) {
        if (mode != Mode.PLAYING) return 0.0F;
        float t = time - lineAt + partial;
        return t >= 0.0F && t < lineTicks ? Voice.mouth(segment, line, t) : 0.0F;
    }

    /** 990 ile karaltı yer değiştirmiş mi. Değişirken bozuk bir yayın gibi ikisi arasında gidip gelir. */
    static boolean swapped(float partial) {
        if (mode != Mode.PLAYING) return false;
        boolean to = DreamNetwork.Client.swapped;
        float t = time - swapAt + partial;
        if (t < 0.0F || t >= Dreams.SWAP_TICKS) return to;
        // Başta eskisi arada bir titrer, sona doğru yenisi yerleşir.
        int beat = (int) (t / 1.5F);
        return ((0b11110110100100 >> beat & 1) == 1) == to;
    }

    // ------------------------------------------------------------------ saat

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        for (DreamMsg msg; (msg = DreamNetwork.Client.INBOX.peek()) != null && !talking(mc, msg); ) receive(mc, DreamNetwork.Client.INBOX.poll());
        if (mode == Mode.OFF || mc.isPaused()) return;
        age++;
        while (mc.options.keyDrop.consumeClick()) ;
        while (mc.options.keyInventory.consumeClick()) ;
        while (mc.options.keySwapOffhand.consumeClick()) ;
        while (mc.options.keyChat.consumeClick()) ;
        while (mc.options.keyTogglePerspective.consumeClick()) ;
        while (mc.options.keyCommand.consumeClick()) ;
        mc.options.hideGui = false;
        if (mode != Mode.FALLING) mc.options.setCameraType(CameraType.FIRST_PERSON);
        switch (mode) {
            case FALLING -> {
                if (age > 200) end(mc);
            }
            case LOADING -> {
                if (age % 10 == 0 && inside() && (age > 160 || age >= 40 && seen(mc))) DreamNetwork.sendReady();
                if (age > 600) end(mc);
            }
            case PLAYING -> play(mc);
            case WAKING -> {
                if (air != null) stop(mc);
                boolean home = !inside() && !(mc.screen instanceof ReceivingLevelScreen);
                if (home && opened < 0 && age > 52) opened = age;
                if (opened >= 0 && age > opened + 45 || age > 600) end(mc);
            }
            default -> {}
        }
        // Rüya yarıda kesildiyse (ör. başka bir yere ışınlanma) ekran kilitli kalmasın.
        strayed = (mode == Mode.LOADING || mode == Mode.PLAYING) && !inside() ? strayed + 1 : 0;
        if (strayed > 60) end(mc);
    }

    /** Oyun takılıp mesajlar yığıldıysa yeni söz, önceki tümüyle bitene kadar bekler; iki söz üst üste binmez. */
    private static boolean talking(Minecraft mc, DreamMsg next) {
        return mode == Mode.PLAYING && (next.kind() == Kind.LINE || next.kind() == Kind.SWAP) && voice != null && mc.getSoundManager().isActive(voice)
                && DreamNetwork.Client.INBOX.stream().noneMatch(m -> m.kind() == Kind.LEAVE || m.kind() == Kind.CANCEL);
    }

    /** Manzara çizilmeye hazır mı. */
    private static boolean seen(Minecraft mc) {
        if (mc.screen instanceof ReceivingLevelScreen || !mc.levelRenderer.hasRenderedAllChunks()) return false;
        int far = Math.min(170, (mc.options.getEffectiveRenderDistance() - 2) * 16);
        BlockPos p = mc.player.blockPosition();
        return mc.level.getChunkSource().hasChunk(p.getX() >> 4, p.getZ() - far >> 4);
    }

    private static void receive(Minecraft mc, DreamMsg msg) {
        switch (msg.kind()) {
            case FALL -> {
                if (mode == Mode.OFF) {
                    camera = mc.options.getCameraType();
                    hidGui = mc.options.hideGui;
                }
                to(Mode.FALLING);
                mc.getMusicManager().stopPlaying();
                sound(mc, "fall", 0.8F);
            }
            case CANCEL -> end(mc);
            case ENTER -> {
                to(Mode.LOADING);
                stage(mc, 0);
            }
            case START -> {
                to(Mode.PLAYING);
                time = 0;
                total = Math.max(1, msg.value());
                cutAt = -100;
                alarmAt = blastAt = -1;
                lineAt = -1000;
                swapAt = -100;
                DreamNetwork.Client.swapped = false;
                possessed = possessedO = 0.0F;
                airVolume = 0.0F;
                air = new DossierLoop(event("overlook"), SoundSource.AMBIENT);
                mc.getSoundManager().play(air);
            }
            case LINE -> {
                String[] at = msg.text().split("\\.");
                if (at.length != 2) return;
                segment = at[0];
                line = Integer.parseInt(at[1]);
                lineTicks = msg.value();
                lineAt = time;
                voice = new SimpleSoundInstance(new ResourceLocation(ScpKorku.MODID, "scp990.voice." + msg.text()),
                        SoundSource.VOICE, 1.0F, 1.0F, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
                mc.getSoundManager().play(voice);
            }
            case CUT -> {
                cutAt = time;
                cutTo = msg.value();
                opened = -1;
                sound(mc, "blink", 0.7F);
            }
            case SWAP -> {
                swapAt = time;
                DreamNetwork.Client.swapped = msg.value() == 1;
                sound(mc, "swap", 0.75F);
            }
            case ALARM -> {
                alarmAt = time;
                siren = sound(mc, "siren", 0.55F);
            }
            case BLAST -> {
                blastAt = time;
                if (siren != null) mc.getSoundManager().stop(siren);
                siren = null;
                sound(mc, "blast", 1.0F);
            }
            case LEAVE -> {
                boolean whole = blastAt >= 0;
                to(Mode.WAKING);
                opened = -1;
                stop(mc);
                if (whole) sound(mc, "alarm", 0.6F);
            }
        }
    }

    private static void to(Mode next) {
        mode = next;
        age = 0;
        strayed = 0;
    }

    private static void stage(Minecraft mc, int next) {
        stage = next;
        DreamNetwork.Client.stage = next;
        if (mc.player != null) mc.player.refreshDimensions();
    }

    private static void play(Minecraft mc) {
        time++;
        LocalPlayer p = mc.player;
        if (cutAt >= 0 && opened < 0) {
            int t = time - cutAt;
            if (t == CUT_CLOSED + 1) stage(mc, cutTo);
            // Gözler, sunucu yeri değiştirene kadar kapalı kalır.
            boolean there = cutTo != 1 || p.getZ() - Overlook.originAt(p.getX()).getZ() < 1.5;
            if (t >= CUT_OPEN && there || t > 60) opened = time;
        }
        // Son sahnede şehrin ışıkları ufuktan tepeye doğru söner.
        if (alarmAt >= 0 && (time - alarmAt) % 5 == 0 && time > alarmAt + 10) blackout(mc.level, p, (time - alarmAt) / 5 - 3);
        boolean speaking = time - lineAt < lineTicks;
        float goal = blastAt >= 0 ? 0.0F : speaking ? 0.42F : 0.62F;
        airVolume += Mth.clamp(goal - airVolume, blastAt >= 0 ? -0.2F : -0.03F, 0.012F);
        // Karaltı konuşurken tepe kararır, uğultu pesleşir.
        possessedO = possessed;
        possessed = Mth.approach(possessed, DreamNetwork.Client.swapped ? 1.0F : 0.0F, 0.06F);
        if (air != null) air.set(airVolume, 1.0F - 0.22F * possessed);
        RandomSource r = p.getRandom();
        float ash = progress(0.0F);
        if (r.nextFloat() < 0.25F + ash) {
            mc.level.addParticle(ash > 0.55F ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH, p.getX() + (r.nextDouble() - 0.5) * 18, p.getEyeY() + r.nextDouble() * 6 - 1,
                    p.getZ() - 2 + (r.nextDouble() - 0.6) * 16, 0, 0, 0);
        }
    }

    private static void blackout(ClientLevel level, LocalPlayer p, int wave) {
        if (wave < 0 || wave >= Overlook.WAVES) return;
        BlockPos o = Overlook.originAt(p.getX());
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (Overlook.Lit lit : Overlook.litWindows()) {
            if (lit.wave() != wave) continue;
            at.setWithOffset(o, lit.x(), lit.y(), lit.z());
            if (level.getBlockState(at).is(lit.dark().getBlock())) level.setBlock(at, lit.dark(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static void end(Minecraft mc) {
        if (mode == Mode.OFF) return;
        to(Mode.OFF);
        stop(mc);
        DreamNetwork.Client.stage = -1;
        DreamNetwork.Client.swapped = false;
        alarmAt = blastAt = -1;
        if (camera != null) mc.options.setCameraType(camera);
        camera = null;
        mc.options.hideGui = hidGui;
        if (mc.player != null) mc.player.refreshDimensions();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        DreamNetwork.Client.INBOX.clear();
        end(Minecraft.getInstance());
    }

    // ------------------------------------------------------------------ sesler

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(ScpKorku.MODID, "scp990." + name));
    }

    private static SoundInstance sound(Minecraft mc, String name, float volume) {
        SoundInstance s = SimpleSoundInstance.forLocalAmbience(event(name), 1.0F, volume);
        mc.getSoundManager().play(s);
        return s;
    }

    private static void stop(Minecraft mc) {
        if (air != null) mc.getSoundManager().stop(air);
        if (siren != null) mc.getSoundManager().stop(siren);
        air = null;
        siren = null;
        voice = null;
        mc.getSoundManager().stop(null, SoundSource.VOICE);
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (mode != Mode.OFF && event.getSound() != null && event.getSound().getSource() == SoundSource.MUSIC) event.setSound(null);
    }

    // ------------------------------------------------------------------ kilit

    private static boolean locked() {
        return mode == Mode.LOADING || mode == Mode.PLAYING || mode == Mode.WAKING;
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!locked()) return;
        Input in = event.getInput();
        in.leftImpulse = 0.0F;
        in.forwardImpulse = 0.0F;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (locked()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (locked() && !event.getOverlay().id().getPath().equals("scp990_dream")) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onOutline(RenderHighlightEvent.Block event) {
        if (locked()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (locked()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (locked() && inside()) event.setCanceled(true);
    }

    /** Hafif bir salınım: rüyada başın hiç tam durmaz. Şok dalgası gelince sarsılır. */
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (mode != Mode.PLAYING || !inside()) return;
        float t = time((float) event.getPartialTick()), b = blast((float) event.getPartialTick());
        float shake = b < 0.0F ? 0.0F : b < 6.0F ? 0.5F : b > SHOCK - 14 ? Math.min(1.0F, (b - SHOCK + 14) / 14.0F) * 3.2F : 0.10F + 0.35F * b / SHOCK;
        event.setRoll(event.getRoll() + 0.7F * Mth.sin(t * 0.021F) + shake * Mth.sin(t * 2.9F));
        event.setPitch(event.getPitch() + 0.35F * Mth.sin(t * 0.017F + 1.0F) + shake * 0.6F * Mth.sin(t * 3.7F + 2.0F));
        event.setYaw(event.getYaw() + 0.3F * Mth.sin(t * 0.013F + 2.0F) + shake * 0.5F * Mth.sin(t * 3.1F + 4.0F));
    }

    // ------------------------------------------------------------------ görüntü

    public static void render(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        if (mode == Mode.OFF) return;
        if (Minecraft.getInstance().isPaused()) partial = 0.0F;
        if (mode == Mode.PLAYING) {
            vignette(g, w, h, 0.55F + 0.25F * progress(partial) + 0.35F * Mth.lerp(partial, possessedO, possessed));
            eyelids(g, w, h, partial);
            subtitle(g, w, h, partial);
        }
        cover(g, w, h, partial);
    }

    /** Uyku ve yükleme ekranlarının üstünü de örter. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreen(ScreenEvent.Render.Post event) {
        if (mode != Mode.OFF && (event.getScreen() instanceof InBedChatScreen || event.getScreen() instanceof ReceivingLevelScreen)) {
            cover(event.getGuiGraphics(), event.getScreen().width, event.getScreen().height, event.getPartialTick());
        }
    }

    private static void cover(GuiGraphics g, int w, int h, float partial) {
        float alpha = 0.0F;
        int color = 0;
        switch (mode) {
            case FALLING -> alpha = Mth.clamp((age + partial) / 30.0F, 0.0F, 1.0F);
            case LOADING -> alpha = 1.0F;
            case PLAYING -> {
                float b = blast(partial);
                if (b < 0.0F) alpha = 1.0F - (time + partial) / FADE_IN;
                else {
                    // Önce göz kamaştıran parlama, sonra sessizlik; şok dalgasıyla her şey beyaz.
                    color = 0xFFF6E6;
                    alpha = Math.max(b < 5.0F ? 1.0F : 1.0F - (b - 5.0F) / 26.0F, (b - SHOCK) / 7.0F);
                }
            }
            case WAKING -> {
                float t = age + partial;
                if (blastAt >= 0 && t < 10.0F) {
                    int v = (int) (Mth.clamp(1.0F - t / 10.0F, 0.0F, 1.0F) * 255.0F);
                    color = v << 16 | (int) (v * 0.96F) << 8 | (int) (v * 0.9F);
                }
                alpha = opened >= 0 ? 1.0F - (t - opened) / 40.0F : 1.0F;
            }
            default -> {}
        }
        alpha = Mth.clamp(alpha, 0.0F, 1.0F);
        if (alpha <= 0.004F) return;
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);
        RenderSystem.enableBlend();
        g.fill(0, 0, w, h, (int) (alpha * 255.0F) << 24 | color);
        g.pose().popPose();
        RenderSystem.enableBlend();
    }

    private static void eyelids(GuiGraphics g, int w, int h, float partial) {
        if (cutAt < 0) return;
        float t = time + partial, shut = Mth.clamp((t - cutAt) / CUT_CLOSED, 0.0F, 1.0F);
        if (opened >= 0) shut = Math.min(shut, 1.0F - (t - opened) / 7.0F);
        if (shut <= 0.0F) return;
        shut = shut * shut * (3.0F - 2.0F * shut);
        int lid = Mth.ceil(h * 0.5F * shut);
        RenderSystem.enableBlend();
        for (int i = 0; i < 5; i++) {
            int soft = lid + (int) (i * h * 0.03F * shut);
            int a = i == 0 ? 255 : 120 - i * 22;
            g.fill(0, 0, w, soft, a << 24);
            g.fill(0, h - soft, w, h, a << 24);
        }
        RenderSystem.enableBlend();
    }

    private static void vignette(GuiGraphics g, int w, int h, float k) {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        g.setColor(k * 0.85F, k, k, 1.0F);
        g.blit(VIGNETTE, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void subtitle(GuiGraphics g, int w, int h, float partial) {
        float t = time - lineAt + partial;
        if (t < 6.0F || t > lineTicks + 18) return;
        float alpha = Mth.clamp(Math.min((t - 6.0F) / 6.0F, (lineTicks + 18 - t) / 10.0F), 0.0F, 1.0F);
        int a = (int) (alpha * 255.0F);
        if (a < 8) return;
        Font font = Minecraft.getInstance().font;
        float scale = Mth.clamp(h / 270.0F, 1.0F, 2.0F);
        FormattedText text = Component.translatable("dream.scpkorku." + segment + "." + line).withStyle(s -> s.withFont(TYPEWRITER));
        List<FormattedCharSequence> rows = font.split(text, (int) (Math.min(w * 0.8F, 330.0F * scale) / scale));
        g.pose().pushPose();
        g.pose().translate(w / 2.0F, h * 0.86F - rows.size() * 6.0F * scale, 300.0F);
        g.pose().scale(scale, scale, 1.0F);
        RenderSystem.enableBlend();
        int y = 0;
        for (FormattedCharSequence row : rows) {
            int half = font.width(row) / 2;
            for (int[] d : new int[][]{{1, 1}, {-1, 0}, {1, 0}, {0, -1}}) g.drawString(font, row, -half + d[0], y + d[1], Math.max(8, a * 3 / 5) << 24, false);
            g.drawString(font, row, -half, y, a << 24 | (Voice.shade(segment, line) ? 0xAEB6BE : 0xF2E4CC), false);
            y += 13;
        }
        g.pose().popPose();
        RenderSystem.enableBlend();
    }
}
