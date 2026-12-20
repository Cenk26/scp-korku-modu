package com.scpkorku.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import com.scpkorku.DeathRecord;
import com.scpkorku.ScpKorku;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Cinayet masası görünümlü ölüm ekranı: karanlık bir masada, açılı bakılan bir SCP dosyası.
 * Işığın kaynağı görünmez; ara sıra titrer, bazen 2-3 saniye tamamen söner.
 * Açılışta kapalı dosya masaya fırlar, kapağı açılır, sayfalar çevrilir ({@link #drawOpening}); tıklama ya da boşluk tuşu bunu geçer.
 * Düğmelerin davranışı vanilla ölüm ekranından gelir (bekleme süresi, hardcore, çıkış onayı); burada yalnızca görünüş değişir.
 *
 * <p>Dosya önce düz olarak ayrı bir dokuya çizilir ({@link #drawBoard}), sonra bu doku masaya açılı yatırılır
 * ({@link #drawFile}). "Dosya birimi" = 1920x1080 tasarımdaki piksel; (0,0) dosyanın sırtının ortası.
 */
public class DossierDeathScreen extends DeathScreen {
    private static final ResourceLocation DESK = gui("desk");
    private static final ResourceLocation FOLDER = gui("folder");
    private static final ResourceLocation TAB = gui("tab");
    private static final ResourceLocation CLIP = gui("clip");
    static final ResourceLocation SHADOW = gui("shadow");
    static final ResourceLocation LIGHT = gui("light");
    private static final ResourceLocation COVER = gui("cover");
    private static final ResourceLocation COVER_INSIDE = gui("cover_inside");
    private static final ResourceLocation PAGE_BACK = gui("page_back");
    private static final ResourceLocation[] PAGES = {gui("page_1"), gui("page_2"), gui("page_3")};
    static final ResourceLocation TYPEWRITER = new ResourceLocation(ScpKorku.MODID, "typewriter");
    private static final ResourceLocation TYPEWRITER_TITLE = new ResourceLocation(ScpKorku.MODID, "typewriter_title");

    static final int INK = 0xE6231C16;
    private static final int FADED_INK = 0x80231C16;
    /** Karalanmış kelimelerin işareti: bu renkteki yazının üstü siyah şeritle kapatılır (bkz. {@link #redact}). */
    private static final int REDACTED = 0x15110E;
    static final int RED_INK = 0xFF8A1B16;
    private static final int STAMP_RED = 0xB3201A;

    /** folder.png'nin dosya birimindeki yeri (tools/dossier_scene.html ile aynı). */
    private static final int BOARD_X = -850, BOARD_Y = -520, BOARD_W = 1700, BOARD_H = 1060;
    private static final float BOARD_PIXELS = 2.0F;
    /** Bir yazı tipi biriminin dosya birimi karşılığı. typewriter.json'daki oversample = TEXT * BOARD_PIXELS olmalı ki harfler net çıksın. */
    private static final float TEXT = 8.0F / 3.0F;
    private static final int LINE = 12;

    private static final int PAGE_WIDTH = 638, LEFT_X = -709, RIGHT_X = 74;
    private static final int BUTTON_Y = 345, BUTTON_HEIGHT = 56;
    private static final int TAB_X = -760, TAB_Y = -499, TAB_WIDTH = 190, TAB_HEIGHT = 52;

    // Açılış sahnesi (tick): fırlama, masaya çarpma, kapağın açılması, sayfalar, damga
    private static final int THROW = 12, LAND = 19, COVER_OPEN = 42, COVER_TICKS = 11;
    private static final int PAGE_START = 50, PAGE_GAP = 6, PAGE_TICKS = 10;
    private static final int OPEN_END = PAGE_START + PAGE_GAP * (PAGES.length - 1) + PAGE_TICKS;
    private static final int STAMP_START = OPEN_END + 6, STAMP_LAND = STAMP_START + 4;

    @Nullable
    private final Component cause;
    private final List<PaperButton> paperButtons = new ArrayList<>();
    private final RandomSource random = RandomSource.create();
    /** Masadaki dosyalar: ilki ölümün dosyası, ötekiler oyuncuyu daha önce öldürmüş SCP'ler. */
    private final List<ScpDossier> files;
    private ScpDossier dossier;
    @Nullable
    private RenderTarget board;
    @Nullable
    private DossierLoop hum, music;
    private int drawnState;
    private Matrix4f deskToScreen = new Matrix4f();
    private Matrix3f toScreen = new Matrix3f(), toBoard = new Matrix3f();

    private int age, scene;
    private float light, lightOld, musicLevel = 1.0F;
    private int nextFlicker = 70, flickerLeft, outageLeft, flickersSinceOutage;
    private boolean outageNext;

    public DossierDeathScreen(@Nullable Component cause, boolean hardcore) {
        super(cause, hardcore);
        this.cause = cause;
        this.files = ScpDossier.forDeath(cause, DeathRecord.received());
        this.dossier = files.get(0);
    }

    static ResourceLocation gui(String name) {
        return new ResourceLocation(ScpKorku.MODID, "textures/gui/dossier/" + name + ".png");
    }

    @Override
    protected void init() {
        super.init();
        setupPerspective();
        if (hum == null) {
            minecraft.getMusicManager().stopPlaying();
            minecraft.getSoundManager().play(hum = new DossierLoop(DossierSounds.LIGHT_HUM, SoundSource.MASTER));
            minecraft.getSoundManager().play(music = new DossierLoop(DossierSounds.MUSIC, SoundSource.MUSIC));
        }

        // Vanilla düğmeleri ekrandan al, yerlerine onları çağıran kağıt düğmeleri dosyanın altına koy.
        List<Button> vanilla = new ArrayList<>();
        children().forEach(c -> {
            if (c instanceof Button b) vanilla.add(b);
        });
        vanilla.forEach(this::removeWidget);
        paperButtons.clear();
        for (int i = 0; i < vanilla.size(); i++) {
            paperButtons.add(addRenderableWidget(new PaperButton(i % 2 == 0 ? LEFT_X : RIGHT_X, vanilla.get(i))));
        }

        List<ResourceLocation> smooth = new ArrayList<>(List.of(DESK, FOLDER, TAB, CLIP, SHADOW, LIGHT, COVER, COVER_INSIDE, PAGE_BACK));
        smooth.addAll(List.of(PAGES));
        for (ScpDossier d : files) {
            for (int i = 1; i <= d.photos(); i++) smooth.add(d.photo(i));
        }
        drawnState = 0;
        smooth.forEach(DossierDeathScreen::smoothTexture);
    }

    /** Büyük görsel küçülürken titremesin, büyürken karelenmesin. */
    static void smoothTexture(ResourceLocation texture) {
        Minecraft mc = Minecraft.getInstance();
        mc.getTextureManager().getTexture(texture).setFilter(true, false);
        mc.getTextureManager().bindForSetup(texture);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 4);
        smoothWhenSmall();
    }

    @Override
    public void removed() {
        super.removed();
        if (hum != null) {
            minecraft.getSoundManager().stop(hum);
            minecraft.getSoundManager().stop(music);
            hum = music = null;
        }
        if (board != null) {
            board.destroyBuffers();
            board = null;
        }
    }

    // ------------------------------------------------------------ bakış açısı
    /** Masaya açılı bakış. Açılar tools/dossier_scene.html'deki masa görseliyle aynı olmalı. */
    private void setupPerspective() {
        Matrix4f m = new Matrix4f()
                .mul(new Matrix4f().m23(-1.0F / 1900.0F))
                .translate(-10.0F, -40.0F, 0.0F)
                .rotateX((float) Math.toRadians(33.0))
                .rotateZ((float) Math.toRadians(-8.0))
                .scale(1.03F);
        float scale = Math.min(width / 1920.0F, height / 1080.0F);
        deskToScreen = new Matrix4f().translate(width / 2.0F, height / 2.0F, 0.0F).scale(scale, scale, 1.0F).mul(m);
        Matrix3f flat = new Matrix3f(
                m.m00(), m.m01(), m.m03(),
                m.m10(), m.m11(), m.m13(),
                m.m30(), m.m31(), m.m33());
        toScreen = new Matrix3f(scale, 0, 0, 0, scale, 0, width / 2.0F, height / 2.0F, 1).mul(flat);
        toBoard = new Matrix3f(toScreen).invert();
    }

    private static Vector2f apply(Matrix3f matrix, float x, float y) {
        Vector3f v = matrix.transform(new Vector3f(x, y, 1.0F));
        return new Vector2f(v.x / v.z, v.y / v.z);
    }

    // ------------------------------------------------------------ zaman, ışık, ses
    private boolean isOpen() {
        return scene >= OPEN_END;
    }

    private void skipOpening() {
        scene = OPEN_END;
        play(DossierSounds.PAGE, 1.0F, 0.8F);
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        scene++;
        minecraft.getMusicManager().stopPlaying();
        paperButtons.forEach(PaperButton::sync);

        lightOld = light;
        light = nextLight();

        if (age == 5) play(DossierSounds.LIGHT_ON, 1.0F, 0.8F);
        if (hum != null) {
            hum.set(0.09F * light, 0.94F + 0.06F * light);
            // Müzik dosya masaya düştükten sonra yavaşça yükselir, karanlıkta geri çekilir
            musicLevel = Mth.approach(musicLevel, outageLeft > 0 ? 0.35F : 1.0F, outageLeft > 0 ? 0.05F : 0.01F);
            music.set(0.6F * musicLevel * progress(scene, LAND, LAND + 100), 1.0F);
        }

        if (scene == THROW) play(DossierSounds.THROW, 1.0F, 0.9F);
        if (scene == LAND) {
            play(DossierSounds.LAND, 1.0F, 1.0F);
            flickerLeft = Math.max(flickerLeft, 4); // masa sarsılınca ışık da titrer
        }
        if (scene == COVER_OPEN) play(DossierSounds.COVER, 1.0F, 0.9F);
        for (int i = 0; i < PAGES.length; i++) {
            if (scene == PAGE_START + i * PAGE_GAP) play(DossierSounds.PAGE, 0.92F + random.nextFloat() * 0.16F, 0.8F);
        }
        if (scene == STAMP_LAND - 1) play(DossierSounds.STAMP, 1.0F, 0.9F);
    }

    /** Işık cızırdayarak yanar, soluk yanar, arada titrer. Bazı titremelerin sonunda 2-3 saniye tamamen söner. */
    private float nextLight() {
        if (age < 5) return 0.0F;
        if (age < 7) return 0.7F;
        if (age < 9) return 0.06F;

        // Erişilebilirlik ayarı "şimşek parlamasını gizle" açıksa ani parlama yerine yavaşça kısılıp açılır.
        boolean gentle = minecraft.options.hideLightningFlash().get();
        if (outageLeft > 0) {
            if (--outageLeft == 0) {
                flickerLeft = 5;
                play(DossierSounds.LIGHT_ON, 0.95F + random.nextFloat() * 0.1F, 0.7F);
            }
            return gentle ? Math.max(0.0F, light - 0.08F) : light * 0.3F;
        }
        if (flickerLeft > 0) {
            if (--flickerLeft == 0 && outageNext) {
                outageNext = false;
                outageLeft = 40 + random.nextInt(21);
                play(DossierSounds.LIGHT_OFF, 1.0F, 0.8F);
            }
            if (gentle) return Mth.approach(light, 0.8F, 0.08F);
            return random.nextInt(3) == 0 ? 0.85F : 0.1F + random.nextFloat() * 0.4F;
        }
        if (--nextFlicker <= 0) {
            flickerLeft = 3 + random.nextInt(7);
            nextFlicker = 60 + random.nextInt(110);
            outageNext = flickersSinceOutage >= 4 || random.nextFloat() < 0.22F;
            flickersSinceOutage = outageNext ? 0 : flickersSinceOutage + 1;
            play(DossierSounds.FLICKER, 0.9F + random.nextFloat() * 0.2F, gentle ? 0.25F : 0.6F);
        }
        float steady = 0.95F + 0.05F * Mth.sin(age * 0.21F);
        return gentle ? Mth.approach(light, steady, 0.08F) : steady;
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------ girdi
    private static int tabX(int index) {
        return TAB_X + index * (TAB_WIDTH + 8);
    }

    /** Tek dosya varken sekmeye gerek yok. */
    private boolean hasTabs() {
        return files.size() > 1;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (!isOpen() && (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER)) {
            skipOpening();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOpen()) {
            skipOpening();
            return true;
        }
        if (button == 0 && hasTabs()) {
            Vector2f p = apply(toBoard, (float) mouseX, (float) mouseY);
            if (p.y >= TAB_Y && p.y < TAB_Y + TAB_HEIGHT - 8) {
                for (int i = 0; i < files.size(); i++) {
                    ScpDossier d = files.get(i);
                    if (p.x >= tabX(i) && p.x < tabX(i) + TAB_WIDTH && d != dossier) {
                        dossier = d;
                        play(DossierSounds.PAGE, 1.0F, 0.9F);
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    // ------------------------------------------------------------ çizim
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float time = scene + partialTick;
        g.flush();
        // Dosya yalnızca üstünde bir şey değişince yeniden çizilir (damga inerken, fare düğmenin üstündeyken, sekme değişince)
        int state = 1;
        for (PaperButton b : paperButtons) state = state * 4 + (b.active ? 1 : 0) + (b.hot(mouseX, mouseY) ? 2 : 0);
        state = state * 31 + files.indexOf(dossier);
        if (board == null || state != drawnState || (time >= STAMP_START && scene <= STAMP_LAND + 1)) {
            drawBoard(time, mouseX, mouseY);
            drawnState = state;
        }

        // Dosya çarpınca masa kısa süre sarsılır
        float shake = time < LAND ? 0.0F : height * 0.012F * (float) Math.exp((LAND - time) * 0.45F);
        g.pose().pushPose();
        g.pose().translate(shake * Mth.sin(time * 2.9F), shake * Mth.cos(time * 3.7F), 0.0F);

        // Masa, ekran hangi oranda olursa olsun tamamını kaplar
        float cover = Math.max(width / 1920.0F, height / 1080.0F) * 1.025F; // sarsılınca kenarı görünmesin
        RenderSystem.setShaderColor(0.62F, 0.58F, 0.56F, 1.0F); // ışık dosyaya vurur, masa karanlıkta kalır
        RenderSystem.disableBlend();
        image(g, DESK, width / 2.0F - 960.0F * cover, height / 2.0F - 540.0F * cover, 1920.0F * cover, 1080.0F * cover);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (isOpen()) drawFile(g, new Matrix4f(), BOARD_X, BOARD_X + BOARD_W, 1.0F);
        else drawOpening(g, time);
        g.pose().popPose();

        drawLight(g, Mth.lerp(partialTick, lightOld, light));
    }

    private static float progress(float time, int from, int to) {
        return Mth.clamp((time - from) / (to - from), 0.0F, 1.0F);
    }

    /** Dosyayı, üstündeki her şeyle birlikte düz olarak kendi dokusuna çizer. */
    private void drawBoard(float time, int mouseX, int mouseY) {
        board = paintInto(board, BOARD_X, BOARD_Y, BOARD_W, BOARD_H, BOARD_PIXELS, g -> {
            if (hasTabs()) drawTabs(g);
            paint(g, FOLDER, BOARD_X, BOARD_Y, BOARD_W, BOARD_H);
            drawLeftPage(g, time);
            drawRightPage(g);
            paperButtons.forEach(b -> b.draw(g, font, mouseX, mouseY));
        });
    }

    /**
     * Verilen çizimi ayrı bir dokuya yapar; (x, y, w, h) dokunun dosya birimindeki yeridir.
     *
     * @param target önceki doku; null ise oluşturulur. Ekran kapanınca {@code destroyBuffers} çağrılmalı
     */
    static RenderTarget paintInto(@Nullable RenderTarget target, int x, int y, int w, int h, float pixels, Consumer<GuiGraphics> drawing) {
        Minecraft mc = Minecraft.getInstance();
        if (target == null) {
            target = new TextureTarget((int) (w * pixels), (int) (h * pixels), false, Minecraft.ON_OSX);
            target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        }
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(x, x + w, y + h, y, 1000.0F, 3000.0F), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        view.translate(0.0F, 0.0F, -2000.0F);
        RenderSystem.applyModelViewMatrix();

        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        drawing.accept(g);
        g.flush();

        view.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        mc.getMainRenderTarget().bindWrite(true);

        // Küçülürken yazılar titremesin diye dokunun ara boylarını üret
        RenderSystem.bindTexture(target.getColorTextureId());
        smoothWhenSmall();
        return target;
    }

    /** Bağlı dokunun küçültülmüş boylarını üretir. */
    private static void smoothWhenSmall() {
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.6F);
    }

    // ------------------------------------------------------------ açılış sahnesi
    private static float smooth(float p) {
        return p * p * (3.0F - 2.0F * p);
    }

    /** Kapalı dosya kameranın yanından masaya fırlar, kapağı açılır, sayfalar sola çevrilir ve asıl dosya ortaya çıkar. */
    private void drawOpening(GuiGraphics g, float time) {
        if (time < THROW) return;
        float fly = progress(time, THROW, LAND), rest = 1.0F - fly;
        float settle = 1.0F - progress(time, LAND, LAND + 7);
        settle *= settle;
        float up = 300.0F * rest + 260.0F * Mth.sin(fly * Mth.PI) + (time < LAND ? 0.0F : 26.0F * Math.abs(Mth.sin((time - LAND) * 0.9F)) * settle * settle);
        float center = -395.0F * (1.0F - smooth(progress(time, COVER_OPEN - 3, COVER_OPEN + COVER_TICKS)));

        Matrix4f file = new Matrix4f()
                .translate(center + 700.0F * rest - 34.0F * settle, 1300.0F * rest - 46.0F * settle, up)
                .translate(395.0F, 10.0F, 0.0F)
                .rotateZ((float) Math.toRadians(70.0F * rest - 5.0F * settle))
                .rotateX((float) Math.toRadians(-32.0F * rest))
                .translate(-395.0F, -10.0F, 0.0F);

        // Masaya düşen gölge: dosya yükseldikçe büyür ve solar
        float spread = 30.0F + up * 0.35F;
        Matrix4f ground = new Matrix4f().translate(center + 700.0F * rest - 34.0F * settle, 1300.0F * rest - 46.0F * settle + up * 0.2F, 0.0F);
        shadow(g, ground, -spread, -455.0F - spread * 0.5F, 790.0F + spread, 475.0F + spread * 1.4F, 0.9F / (1.0F + up * 0.004F));

        float cover = smooth(progress(time, COVER_OPEN, COVER_OPEN + COVER_TICKS));
        float lift = 1.0F - progress(time, COVER_OPEN, OPEN_END); // kapalıyken kağıt yığınının kalınlığı
        drawFile(g, file, 0, BOARD_X + BOARD_W, 1.0F);

        float[] turn = new float[PAGES.length];
        for (int i = 0; i < PAGES.length; i++) {
            turn[i] = smooth(progress(time, PAGE_START + i * PAGE_GAP, PAGE_START + i * PAGE_GAP + PAGE_TICKS));
        }
        // Sağda duranlar alttan üste, sola geçenler geçiş sırasıyla çizilir
        for (int i = PAGES.length - 1; i >= 0; i--) {
            if (turn[i] < 0.5F) drawPage(g, file, i, turn[i], lift);
        }
        if (cover < 0.5F) drawCover(g, file, cover, lift);
        else drawCover(g, file, cover, 0.0F);
        for (int i = 0; i < PAGES.length; i++) {
            // Son sayfa yatarken altındaki sol taraf asıl dosyaya dönüşür
            float blend = i == PAGES.length - 1 ? progress(time, OPEN_END - 3, OPEN_END) : 0.0F;
            if (blend > 0.0F) drawFile(g, file, BOARD_X, 0, blend);
            if (turn[i] >= 0.5F) drawPage(g, file, i, turn[i], 0.0F);
        }
    }

    private void drawCover(GuiGraphics g, Matrix4f file, float turn, float lift) {
        Matrix4f at = new Matrix4f(file).translate(0.0F, 0.0F, 15.0F * lift);
        leafShadow(g, file, turn, 790.0F);
        leaf(g, at, COVER, COVER_INSIDE, turn, 0.0F, -15, 805, -470, 490, false);
    }

    private void drawPage(GuiGraphics g, Matrix4f file, int index, float turn, float lift) {
        Matrix4f at = new Matrix4f(file).translate(0.0F, 0.0F, lift * 3.5F * (PAGES.length - index));
        if (turn > 0.0F) leafShadow(g, file, turn, 760.0F);
        boolean last = index == PAGES.length - 1; // son sayfanın arkası asıl dosyanın sol sayfası
        leaf(g, at, PAGES[index], last ? null : PAGE_BACK, turn, 1.0F, 0, 780, -445, 455, true);
    }

    private void leafShadow(GuiGraphics g, Matrix4f file, float turn, float size) {
        float reach = Mth.cos(turn * Mth.PI) * size, strength = Mth.sin(turn * Mth.PI) * 0.75F;
        if (strength < 0.02F) return;
        float side = turn < 0.5F ? 1.0F : -1.0F, edge = side * (Math.abs(reach) + 150.0F * strength);
        shadow(g, file, Math.min(0.0F, edge), -450.0F, Math.max(0.0F, edge), 500.0F, strength);
    }

    /**
     * Sırttan dönen bir yaprak çizer (kapak ya da sayfa).
     *
     * @param back null ise arkasında asıl dosyanın sol sayfası görünür
     * @param turn 0 = sağda yatıyor, 1 = sola çevrilmiş
     * @param curl kağıdın bükülmesi; kapak için 0
     */
    private void leaf(GuiGraphics g, Matrix4f at, ResourceLocation front, @Nullable ResourceLocation back, float turn, float curl,
                      int x0, int x1, int y0, int y1, boolean paper) {
        int strips = 26, rows = 8;
        float step = (x1 - x0) / (float) strips;
        // Yaprağın kesiti: önce uç kalkar, sonra uç geride kalır
        float[] px = new float[strips + 1], pz = new float[strips + 1], angle = new float[strips];
        px[0] = x0 * Mth.cos(turn * Mth.PI);
        pz[0] = 0.0F;
        for (int i = 0; i < strips; i++) {
            float along = (i + 0.5F) / strips;
            float bend = curl * 1.5F * Mth.sin(turn * Mth.PI) * Mth.cos(turn * Mth.PI * 0.9F) * (along - 0.35F);
            angle[i] = Mth.clamp(turn * Mth.PI + bend, 0.0F, Mth.PI);
            px[i + 1] = px[i] + Mth.cos(angle[i]) * step;
            pz[i + 1] = pz[i] + Mth.sin(angle[i]) * step;
        }
        Vector2f[][] p = new Vector2f[rows + 1][strips + 1];
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c <= strips; c++) p[r][c] = project(at, px[c], Mth.lerp(r / (float) rows, y0, y1), pz[c]);
        }
        for (int pass = 0; pass < 2; pass++) {
            boolean facing = pass == 0;
            BufferBuilder buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f pose = g.pose().last().pose();
            for (int c = 0; c < strips; c++) {
                int light = (int) (255 * (0.50F + 0.50F * Math.abs(Mth.cos(angle[c]))));
                for (int r = 0; r < rows; r++) {
                    Vector2f a = p[r][c], b = p[r][c + 1], d = p[r + 1][c];
                    boolean isFront = (b.x - a.x) * (d.y - a.y) - (b.y - a.y) * (d.x - a.x) > 0.0F;
                    if (isFront != facing) continue;
                    int[][] corners = {{r + 1, c}, {r + 1, c + 1}, {r, c + 1}, {r, c}};
                    if (!isFront) corners = new int[][]{{r + 1, c + 1}, {r + 1, c}, {r, c}, {r, c + 1}};
                    for (int[] k : corners) {
                        float u = k[1] / (float) strips, v = k[0] / (float) rows;
                        if (!isFront && back == null) {
                            // asıl dosya dokusunda aynı yere denk gelen nokta
                            u = (-(x0 + (x1 - x0) * u) - BOARD_X) / BOARD_W;
                            v = 1.0F - (Mth.lerp(v, y0, y1) - BOARD_Y) / BOARD_H;
                        } else if (!isFront && !paper) {
                            u = 1.0F - u;
                        } else if (!isFront) {
                            u = 786.0F / 780.0F - u; // sayfa görselde 28 ile 758 arasında
                        }
                        Vector2f q = p[k[0]][k[1]];
                        buffer.vertex(pose, q.x, q.y, 0.0F).uv(u, v).color(light, light, light, 255).endVertex();
                    }
                }
            }
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            if (facing) RenderSystem.setShaderTexture(0, front);
            else if (back != null) RenderSystem.setShaderTexture(0, back);
            else RenderSystem.setShaderTexture(0, board.getColorTextureId());
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            BufferUploader.drawWithShader(buffer.end());
        }
    }

    private Vector2f project(Matrix4f at, float x, float y, float z) {
        Vector4f v = deskToScreen.transform(at.transform(new Vector4f(x, y, z, 1.0F)));
        float w = Math.max(0.05F, v.w);
        return new Vector2f(v.x / w, v.y / w);
    }

    private void shadow(GuiGraphics g, Matrix4f at, float x0, float y0, float x1, float y1, float strength) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, SHADOW);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Math.min(1.0F, strength * 1.4F));
        flat(g, at, x0, y0, x1, y1, 0.0F, 0.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Asıl dosyanın x0 ile x1 arasındaki dikey dilimini masaya yatırır. */
    private void drawFile(GuiGraphics g, Matrix4f at, int x0, int x1, float alpha) {
        RenderSystem.setShaderTexture(0, board.getColorTextureId());
        RenderSystem.setShaderColor(alpha, alpha, alpha, alpha);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
        flat(g, at, x0, BOARD_Y, x1, BOARD_Y + BOARD_H,
                (x0 - BOARD_X) / (float) BOARD_W, 1.0F, (x1 - BOARD_X) / (float) BOARD_W, 0.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
    }

    /** Masaya paralel bir dikdörtgen. Küçük karelere bölünür ki perspektif bozulmasın. */
    private void flat(GuiGraphics g, Matrix4f at, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1) {
        int cols = 30, rows = 22;
        Vector2f[][] p = new Vector2f[rows + 1][cols + 1];
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c <= cols; c++) {
                p[r][c] = project(at, Mth.lerp(c / (float) cols, x0, x1), Mth.lerp(r / (float) rows, y0, y1), 0.0F);
            }
        }
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int[][] corners = {{r + 1, c}, {r + 1, c + 1}, {r, c + 1}, {r, c}};
                for (int[] k : corners) {
                    Vector2f q = p[k[0]][k[1]];
                    buffer.vertex(pose, q.x, q.y, 0.0F)
                            .uv(Mth.lerp(k[1] / (float) cols, u0, u1), Mth.lerp(k[0] / (float) rows, v0, v1)).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(buffer.end());
    }
    static void image(GuiGraphics g, ResourceLocation texture, float x, float y, float w, float h) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(pose, x, y + h, 0.0F).uv(0.0F, 1.0F).endVertex();
        buffer.vertex(pose, x + w, y + h, 0.0F).uv(1.0F, 1.0F).endVertex();
        buffer.vertex(pose, x + w, y, 0.0F).uv(1.0F, 0.0F).endVertex();
        buffer.vertex(pose, x, y, 0.0F).uv(0.0F, 0.0F).endVertex();
        BufferUploader.drawWithShader(buffer.end());
    }

    /** Dosya dokusuna görsel çizer; dokunun saydamlığını da doğru tutar. */
    static void paint(GuiGraphics g, ResourceLocation texture, float x, float y, float w, float h) {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
        image(g, texture, x, y, w, h);
        RenderSystem.defaultBlendFunc();
    }

    private void drawTabs(GuiGraphics g) {
        for (int i = 0; i < files.size(); i++) {
            ScpDossier d = files.get(i);
            float c = d == dossier ? 1.0F : 0.55F;
            RenderSystem.setShaderColor(c, c, c, 1.0F);
            paint(g, TAB, tabX(i), TAB_Y, TAB_WIDTH, TAB_HEIGHT);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            Component number = typed(d.tab(), TYPEWRITER);
            text(g, number.getVisualOrderText(), tabX(i) + (TAB_WIDTH - font.width(number) * TEXT) / 2, TAB_Y + 14, TEXT, INK);
        }
    }

    /** Sol sayfa: fotoğraflar ve kurbanın bilgileri. */
    private void drawLeftPage(GuiGraphics g, float time) {
        if (dossier.photos() >= 2) drawPhoto(g, dossier.photo(2), -570, -312, 330, -7.0F, true);
        if (dossier.photos() >= 3) drawPhoto(g, dossier.photo(3), -245, -50, 320, 6.0F, false);
        drawPhoto(g, dossier.photo(1), -390, -185, 500, -2.5F, true);

        List<Component> lines = new ArrayList<>();
        lines.add(field("victim", minecraft.player == null ? Component.empty() : minecraft.player.getDisplayName()));
        if (cause != null) lines.add(field("cause", cause));
        drawFitted(g, lines, LEFT_X, 112, PAGE_WIDTH, BUTTON_Y - 112 - 12, 12);

        // "ÖLDÜ" damgası fotoğrafın köşesine iner
        if (time >= STAMP_START) {
            float p = progress(time, STAMP_START, STAMP_LAND);
            drawStamp(g, Component.translatable("dossier.scpkorku.stamp"), -200, 5, -13.0F, 4.7F, 6, 1.0F + (1.0F - p) * 1.6F, p);
        }
    }

    /** Beyaz çerçeveli, gölgeli, 4:3 fotoğraf baskısı. */
    private void drawPhoto(GuiGraphics g, ResourceLocation photo, int cx, int cy, int w, float angle, boolean clip) {
        int border = 11;
        int imageW = w - border * 2, imageH = imageW * 3 / 4, h = imageH + border * 2;
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        paint(g, SHADOW, -w / 2.0F - 14, -h / 2.0F - 8, w + 32, h + 34);
        g.fill(-w / 2, -h / 2, w / 2, h / 2, 0xFFDDD4C0);
        paint(g, photo, -imageW / 2.0F, -imageH / 2.0F, imageW, imageH);
        if (clip) paint(g, CLIP, -w / 2.0F + 40, -h / 2.0F - 26, 26, 74);
        pose.popPose();
    }

    /** Sağ sayfa: SCP'nin bilgileri ya da doğal ölümün raporu. */
    private void drawRightPage(GuiGraphics g) {
        Component number = typed(dossier.title(), TYPEWRITER_TITLE);
        float titleScale = Math.min(TEXT * 2.0F, 395.0F / font.width(number)); // uzun başlık damgaya değmesin
        text(g, number.getVisualOrderText(), RIGHT_X, -343 - 8 * titleScale, titleScale, INK);
        if (dossier == files.get(0)) {
            drawStamp(g, Component.translatable("dossier.scpkorku.responsible"), 575, -355, 5.0F, 2.3F, 4, 1.0F, 1.0F);
        }
        text(g, typed(dossier.text("name"), TYPEWRITER).getVisualOrderText(), RIGHT_X, -322, TEXT, INK);
        g.fill(RIGHT_X, -288, RIGHT_X + PAGE_WIDTH, -285, INK);

        List<Component> lines = dossier.isNatural() ? List.of(
                field("findings", dossier.text("findings")),
                field("anomaly", Component.translatable("dossier.scpkorku.natural.anomaly")),
                field("conclusion", Component.translatable("dossier.scpkorku.natural.conclusion"))) : List.of(
                field("class", dossier.text("class")),
                field("description", known("description")),
                field("containment", known("containment")),
                field("effect", known("effect")));
        drawFitted(g, lines, RIGHT_X, -262, PAGE_WIDTH, BUTTON_Y + 262 - 20, 18);
    }

    /** Dosyanın bu bölümü; oyuncular kanıtını bulmadıysa karalanmış hali (kullanıcının kararı). */
    private Component known(String part) {
        Component text = dossier.text(part);
        return dossier.isHidden(part) ? redact(text) : text;
    }

    // ------------------------------------------------------------ yazı
    /** Metni sansürler: kısa kelimeler (ve, bir, 20) okunur kalır, gerisinin üstü çizilir. */
    static Component redact(Component text) {
        MutableComponent out = Component.empty();
        for (String word : text.getString().split("(?<=\\s)|(?=\\s)")) {
            boolean open = word.isBlank() || word.length() <= 3;
            out.append(open ? Component.literal(word) : Component.literal(word).withStyle(s -> s.withColor(REDACTED)));
        }
        return out;
    }

    /** Satırdaki işaretli kelimelerin üstünü keçeli kalemle kapatır. */
    private static void drawRedaction(GuiGraphics g, FormattedCharSequence line) {
        StringSplitter measure = Minecraft.getInstance().font.getSplitter();
        TextColor mark = TextColor.fromRgb(REDACTED);
        float[] x = {0.0F}, from = {-1.0F};
        List<float[]> bars = new ArrayList<>();
        line.accept((index, style, code) -> {
            if (mark.equals(style.getColor())) {
                if (from[0] < 0.0F) from[0] = x[0];
            } else if (from[0] >= 0.0F) {
                bars.add(new float[]{from[0], x[0]});
                from[0] = -1.0F;
            }
            x[0] += measure.stringWidth(FormattedCharSequence.forward(Character.toString(code), style));
            return true;
        });
        if (from[0] >= 0.0F) bars.add(new float[]{from[0], x[0]});
        if (bars.isEmpty()) return;
        g.pose().pushPose();
        g.pose().scale(0.1F, 0.1F, 1.0F);
        for (float[] b : bars) g.fill((int) (b[0] * 10) - 5, -16, (int) (b[1] * 10) + 3, 92, 0xFF000000 | REDACTED);
        g.pose().popPose();
    }

    static Component typed(Component text, ResourceLocation typeface) {
        return Component.empty().withStyle(s -> s.withFont(typeface)).append(text);
    }

    /** "Başlık: değer" biçiminde satır; başlık koyu kırmızı. */
    private static Component field(String key, Component value) {
        return typed(Component.translatable("dossier.scpkorku.field." + key).withStyle(s -> s.withColor(RED_INK & 0xFFFFFF))
                .append(" ")
                .append(Component.empty().withStyle(s -> s.withColor(INK & 0xFFFFFF)).append(value)), TYPEWRITER);
    }

    static void text(GuiGraphics g, FormattedCharSequence line, float x, float y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(Minecraft.getInstance().font, line, 0, 0, color, false);
        drawRedaction(g, line);
        g.pose().popPose();
    }

    /** Metni yazar; alana sığmazsa küçültür. */
    static void drawFitted(GuiGraphics g, List<Component> paragraphs, int x, int y, int w, int h, int gap) {
        float scale = TEXT;
        List<List<FormattedCharSequence>> wrapped = List.of();
        for (float shrink = 1.0F; shrink >= 0.4F; shrink -= 0.1F) {
            scale = TEXT * shrink;
            int wrapWidth = (int) (w / scale);
            wrapped = paragraphs.stream().map(p -> Minecraft.getInstance().font.split(p, wrapWidth)).toList();
            int lineCount = wrapped.stream().mapToInt(List::size).sum();
            if (lineCount * LINE * scale + gap * (paragraphs.size() - 1) <= h) break;
        }
        float ty = y;
        for (List<FormattedCharSequence> paragraph : wrapped) {
            for (FormattedCharSequence line : paragraph) {
                text(g, line, x, ty, scale, INK);
                ty += LINE * scale;
            }
            ty += gap;
        }
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int thickness, int color) {
        g.fill(x, y, x + w, y + thickness, color);
        g.fill(x, y + h - thickness, x + w, y + h, color);
        g.fill(x, y + thickness, x + thickness, y + h - thickness, color);
        g.fill(x + w - thickness, y + thickness, x + w, y + h - thickness, color);
    }

    static void drawStamp(GuiGraphics g, Component label, int cx, int cy, float angle, float textScale, int border, float zoom, float alpha) {
        int color = (Math.max(8, (int) (alpha * 235)) << 24) | STAMP_RED;
        Component stamp = typed(label, TYPEWRITER_TITLE);
        Font font = Minecraft.getInstance().font;
        int w = (int) (font.width(stamp) * textScale) + border * 7, h = (int) (13 * textScale) + border * 2;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0F);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        g.pose().scale(zoom, zoom, 1.0F);
        outline(g, -w / 2, -h / 2, w, h, border, color);
        text(g, stamp.getVisualOrderText(), -font.width(stamp) * textScale / 2.0F, -3.2F * textScale, textScale, color);
        g.pose().popPose();
    }

    /** Görünmeyen lambanın ışığı: sahne ışık haritasıyla çarpılır, ışık sönünce neredeyse simsiyah kalır. */
    private void drawLight(GuiGraphics g, float brightness) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(SourceFactor.DST_COLOR, DestFactor.ZERO);
        RenderSystem.setShaderColor(Mth.lerp(brightness, 0.030F, 1.0F), Mth.lerp(brightness, 0.036F, 1.0F),
                Mth.lerp(brightness, 0.060F, 1.0F), 1.0F);
        image(g, LIGHT, 0.0F, 0.0F, width, height);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
    }

    /** Sayfanın altındaki daktilo düğmesi; basılınca vanilla düğmeyi çalıştırır. */
    private class PaperButton extends Button {
        private final int boardX;
        private final Button vanilla;

        PaperButton(int boardX, Button vanilla) {
            super(0, 0, 1, 1, vanilla.getMessage(), b -> vanilla.onPress(), DEFAULT_NARRATION);
            this.boardX = boardX;
            this.vanilla = vanilla;
            // Klavye ve ekran okuyucu için ekrandaki yaklaşık yeri
            Vector2f a = apply(toScreen, boardX, BUTTON_Y), b = apply(toScreen, boardX + PAGE_WIDTH, BUTTON_Y + BUTTON_HEIGHT);
            setX((int) Math.min(a.x, b.x));
            setY((int) Math.min(a.y, b.y));
            this.width = (int) Math.max(1, Math.abs(b.x - a.x));
            this.height = (int) Math.max(1, Math.abs(b.y - a.y));
            sync();
        }

        void sync() {
            active = vanilla.active;
        }

        private boolean over(double mouseX, double mouseY) {
            Vector2f p = apply(toBoard, (float) mouseX, (float) mouseY);
            return p.x >= boardX && p.x < boardX + PAGE_WIDTH && p.y >= BUTTON_Y && p.y < BUTTON_Y + BUTTON_HEIGHT;
        }

        @Override
        protected boolean clicked(double mouseX, double mouseY) {
            return active && visible && isOpen() && over(mouseX, mouseY);
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            play(DossierSounds.KEY, 1.0F, 0.8F);
        }

        @Override
        public boolean isMouseOver(double mouseX, double mouseY) {
            return clicked(mouseX, mouseY);
        }

        boolean hot(int mouseX, int mouseY) {
            return active && isOpen() && (isFocused() || over(mouseX, mouseY));
        }

        void draw(GuiGraphics g, Font font, int mouseX, int mouseY) {
            boolean hot = hot(mouseX, mouseY);
            int color = !active ? FADED_INK : hot ? RED_INK : INK;
            g.fill(boardX, BUTTON_Y, boardX + PAGE_WIDTH, BUTTON_Y + BUTTON_HEIGHT, hot ? 0x50FFF5D7 : 0x28FFF5D7);
            outline(g, boardX, BUTTON_Y, PAGE_WIDTH, BUTTON_HEIGHT, 3, color);
            Component label = typed(getMessage(), TYPEWRITER);
            int w = (int) (font.width(label) * TEXT), x = boardX + (PAGE_WIDTH - w) / 2;
            text(g, label.getVisualOrderText(), x, BUTTON_Y + 17, TEXT, color);
            if (hot) g.fill(x, BUTTON_Y + 43, x + w, BUTTON_Y + 45, color);
        }
    }
}
