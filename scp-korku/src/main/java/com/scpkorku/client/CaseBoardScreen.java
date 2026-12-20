package com.scpkorku.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.scpkorku.casefile.CaseFiles;
import com.scpkorku.casefile.ScpCase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Vaka panosu: SCP'lerin muhafaza ağacı. Solda vakaların fotoğrafları; seçilenin dalı kırmızı iplerle sağa uzanır:
 * kanıtlar, muhafaza prosedürü, gözetim. Bilinmeyen her şey karartılmıştır. Görünüşü ve yazısı ölüm ekranındaki
 * dosyayla ortaktır ({@link DossierDeathScreen}); bu ekran yalnızca {@link CaseFiles} kaydını gösterir.
 * İlk bulunduğunda panoda tesisin notundan başka bir şey yoktur; bir SCP'nin fotoğrafı ancak izi bulununca asılır.
 *
 * <p>Birim = 1920x1080 tasarımdaki piksel, (0,0) ekranın ortası. Pano değişince bir dokuya çizilir, her karede o gösterilir.
 */
public class CaseBoardScreen extends Screen {
    private static final ResourceLocation BOARD = DossierDeathScreen.gui("board"), NOTE = DossierDeathScreen.gui("note"),
            PIN = DossierDeathScreen.gui("pin");

    private static final int PHOTO_X = -690, PHOTO_W = 300, PHOTO_H = 230, PHOTO_TOP = -305, PHOTO_GAP = 292;
    private static final int CLUE_X = -170, CLUE_W = 470, CLUE_H = 236, CLUE_TOP = -255, CLUE_GAP = 264;
    private static final int PLAN_X = 480, PLAN_Y = -165, PLAN_W = 600, PLAN_H = 400;
    private static final int WATCH_X = 480, WATCH_Y = 240, WATCH_W = 600, WATCH_H = 280;
    private static final int TITLE_X = 150, TITLE_Y = -440;

    /** Tesisi bırakanların uğraştığı SCP: notu baştan beri panodadır. */
    private static final String FACILITY_CASE = "scp575";

    /** Kapatılıp açılınca aynı dal açık kalır. */
    private static String selected = FACILITY_CASE;

    @Nullable
    private RenderTarget canvas;
    private int drawnState;

    private CaseBoardScreen() {
        super(Component.translatable("block.scpkorku.case_board"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new CaseBoardScreen());
    }

    @Override
    protected void init() {
        List<ResourceLocation> smooth = new ArrayList<>(List.of(BOARD, NOTE, PIN, DossierDeathScreen.SHADOW, DossierDeathScreen.LIGHT));
        ScpCase.ALL.forEach(c -> smooth.add(dossier(c).photo(1)));
        smooth.forEach(DossierDeathScreen::smoothTexture);
        drawnState = 0;
        if (canvas == null) page();
    }

    @Override
    public void removed() {
        if (canvas != null) canvas.destroyBuffers();
        canvas = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void page() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(DossierSounds.PAGE, 1.0F, 0.8F));
    }

    /** Panoda fotoğrafı asılı vakalar. */
    private static List<ScpCase> cases() {
        if (CaseFiles.boardEmpty()) return List.of();
        return ScpCase.ALL.stream().filter(c -> c.id().equals(FACILITY_CASE) || !CaseFiles.known(c.id()).blank()).toList();
    }

    private static ScpDossier dossier(ScpCase c) {
        return ScpDossier.ALL.stream().filter(d -> d.id().equals(c.id())).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------ girdi
    private float scale() {
        return Math.min(width / 1920.0F, height / 1080.0F);
    }

    private static int photoY(int index) {
        return PHOTO_TOP + index * PHOTO_GAP;
    }

    /** Farenin altındaki vaka; yoksa -1. */
    private int caseAt(double mouseX, double mouseY) {
        double x = (mouseX - width / 2.0) / scale(), y = (mouseY - height / 2.0) / scale();
        for (int i = 0; i < cases().size(); i++) {
            if (Math.abs(x - PHOTO_X) < PHOTO_W / 2.0 && y > photoY(i) - PHOTO_H / 2.0 && y < photoY(i) + PHOTO_H / 2.0 + 48) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int i = caseAt(mouseX, mouseY);
        if (button == 0 && i >= 0 && !cases().get(i).id().equals(selected)) {
            selected = cases().get(i).id();
            page();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (minecraft.options.keyInventory.matches(key, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    // ------------------------------------------------------------ çizim
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.flush();
        int hover = caseAt(mouseX, mouseY), state = 31 * (hover + 2) + selected.hashCode();
        for (ScpCase c : ScpCase.ALL) state = state * 31 + CaseFiles.known(c.id()).hashCode();
        if (canvas == null || state != drawnState) {
            canvas = DossierDeathScreen.paintInto(canvas, -960, -540, 1920, 1080, 2.0F, b -> drawBoard(b, hover));
            drawnState = state;
        }
        g.fill(0, 0, width, height, 0xFF000000);
        g.flush();
        float s = scale();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, canvas.getColorTextureId());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        float x0 = width / 2.0F - 960 * s, y0 = height / 2.0F - 540 * s, x1 = x0 + 1920 * s, y1 = y0 + 1080 * s;
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(pose, x0, y1, 0.0F).uv(0.0F, 0.0F).endVertex();
        buffer.vertex(pose, x1, y1, 0.0F).uv(1.0F, 0.0F).endVertex();
        buffer.vertex(pose, x1, y0, 0.0F).uv(1.0F, 1.0F).endVertex();
        buffer.vertex(pose, x0, y0, 0.0F).uv(0.0F, 1.0F).endVertex();
        BufferUploader.drawWithShader(buffer.end());

        // Ölüm ekranındaki görünmeyen lambanın aynısı, biraz daha aydınlık
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(SourceFactor.DST_COLOR, DestFactor.ZERO);
        DossierDeathScreen.image(g, DossierDeathScreen.LIGHT, -width * 0.1F, -height * 0.12F, width * 1.2F, height * 1.24F);
        RenderSystem.defaultBlendFunc();
    }

    private void drawBoard(GuiGraphics g, int hover) {
        DossierDeathScreen.paint(g, BOARD, -960, -540, 1920, 1080);
        List<ScpCase> cases = cases();
        if (cases.isEmpty()) {
            note(g, 40, -30, 700, 470, -1.6F, List.of(heading(Component.translatable("case.scpkorku.facility_note")),
                    text(ScpCase.byId(FACILITY_CASE), "lead")), 26);
            pin(g, 40, -240);
            return;
        }

        note(g, TITLE_X, TITLE_Y, 760, 104, -0.6F, List.of(Component.translatable("case.scpkorku.title"),
                Component.translatable("case.scpkorku.clearance", CaseFiles.clearance(), ScpCase.ALL.size())), 2);
        pin(g, TITLE_X, TITLE_Y - 40);

        int index = 0;
        for (int i = 0; i < cases.size(); i++) if (cases.get(i).id().equals(selected)) index = i;
        for (int i = 0; i < cases.size(); i++) drawPhoto(g, cases.get(i), i, index == i || hover == i);

        ScpCase c = cases.get(index);
        CaseFiles.State s = CaseFiles.known(c.id());
        List<int[]> ropes = new ArrayList<>(), pins = new ArrayList<>();
        // İpler köşeden köşeye gider ki yazıların üstünden geçmesin
        int[] photoPin = photoPin(index), planPin = {PLAN_X - PLAN_W / 2 + 18, PLAN_Y - PLAN_H / 2 + 18};
        pins.add(planPin);

        boolean anyClue = false;
        for (int i = 0; i < c.clues().size(); i++) {
            String clue = c.clues().get(i).id();
            boolean found = s.clues().contains(clue);
            if (!found && !s.opened()) continue; // karşılaşılmadan neyin aranacağı bilinmez
            anyClue = true;
            int y = CLUE_TOP + i * CLUE_GAP;
            Component answer = text(c, clue + ".a");
            note(g, CLUE_X, y, CLUE_W, CLUE_H, i % 2 == 0 ? -1.4F : 1.1F,
                    List.of(heading(text(c, clue + ".q")), found ? answer : DossierDeathScreen.redact(answer)), 18);
            int top = y - CLUE_H / 2 + 18;
            int[] in = {CLUE_X - CLUE_W / 2 + 16, top}, out = {CLUE_X + CLUE_W / 2 - 16, top};
            pins.add(in);
            ropes.add(new int[]{photoPin[0], photoPin[1], in[0], in[1]});
            if (found) {
                pins.add(out);
                ropes.add(new int[]{out[0], out[1], planPin[0], planPin[1]});
            }
        }
        if (!anyClue) ropes.add(new int[]{photoPin[0], photoPin[1], planPin[0], planPin[1]});

        if (!s.opened()) {
            note(g, PLAN_X, PLAN_Y, PLAN_W, PLAN_H, 0.8F, List.of(heading(Component.translatable(
                    c.id().equals(FACILITY_CASE) ? "case.scpkorku.facility_note" : "case.scpkorku.lead")), text(c, "lead")), 24);
        } else if (c.clues().isEmpty()) {
            note(g, PLAN_X, PLAN_Y, PLAN_W, PLAN_H, 0.8F, List.of(heading(Component.translatable("case.scpkorku.procedure")),
                    Component.translatable("case.scpkorku.pending")), 24);
        } else {
            long missing = c.clues().stream().filter(clue -> !s.clues().contains(clue.id())).count();
            Component plan = text(c, "procedure");
            List<Component> lines = new ArrayList<>(List.of(heading(Component.translatable("case.scpkorku.procedure")),
                    missing == 0 ? plan : DossierDeathScreen.redact(plan)));
            if (missing > 0) lines.add(heading(Component.translatable("case.scpkorku.missing", missing)));
            note(g, PLAN_X, PLAN_Y, PLAN_W, PLAN_H, 0.8F, lines, 20);

            int[] watchPin = {WATCH_X - WATCH_W / 2 + 18, WATCH_Y - WATCH_H / 2 + 22};
            pins.add(watchPin);
            Component watch = text(c, s.escaped() ? "escaped" : "held");
            note(g, WATCH_X, WATCH_Y, WATCH_W, WATCH_H, -1.2F, List.of(heading(Component.translatable("case.scpkorku.watch")),
                    s.contained() ? watch : DossierDeathScreen.redact(watch)), 18);
            if (s.contained()) {
                ropes.add(new int[]{planPin[0], planPin[1], watchPin[0], watchPin[1]});
                DossierDeathScreen.drawStamp(g, Component.translatable(s.escaped() ? "case.scpkorku.stamp_escaped" : "case.scpkorku.stamp_held"),
                        WATCH_X + 80, WATCH_Y + 88, -4.0F, 3.4F, 5, 1.0F, 1.0F);
            }
        }
        g.flush();
        ropes.forEach(r -> rope(g, r[0], r[1], r[2], r[3]));
        pins.forEach(p -> pin(g, p[0], p[1]));
        for (int i = 0; i < cases.size(); i++) pin(g, photoPin(i)[0], photoPin(i)[1]);
    }

    private static int[] photoPin(int index) {
        return new int[]{PHOTO_X + PHOTO_W / 2 - 14, photoY(index) - PHOTO_H / 2 + 10};
    }

    private static Component text(ScpCase c, String part) {
        return Component.translatable("case.scpkorku." + c.id() + "." + part);
    }

    private static Component heading(Component text) {
        return Component.empty().withStyle(st -> st.withColor(DossierDeathScreen.RED_INK & 0xFFFFFF)).append(text);
    }

    /** Vakanın fotoğrafı ve altındaki etiketi. Karşılaşılmadıysa fotoğraf kapkara, numara karalı. */
    private void drawPhoto(GuiGraphics g, ScpCase c, int index, boolean bright) {
        CaseFiles.State s = CaseFiles.known(c.id());
        int y = photoY(index);
        float light = bright ? 1.0F : 0.5F, angle = index % 2 == 0 ? -2.0F : 1.6F;
        g.pose().pushPose();
        g.pose().translate(PHOTO_X, y, 0.0F);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        int w = PHOTO_W, h = PHOTO_H + 46; // altında yazı payı olan şipşak fotoğraf
        DossierDeathScreen.paint(g, DossierDeathScreen.SHADOW, -w / 2.0F - 14, -PHOTO_H / 2.0F - 8, w + 32, h + 34);
        int paper = (int) (0xDD * light) << 16 | (int) (0xD4 * light) << 8 | (int) (0xC0 * light);
        g.fill(-w / 2, -PHOTO_H / 2, w / 2, -PHOTO_H / 2 + h, 0xFF000000 | paper);
        g.flush();
        int x0 = -w / 2 + 12, y0 = -PHOTO_H / 2 + 12, iw = w - 24, ih = iw * 3 / 4;
        if (s.opened()) {
            RenderSystem.setShaderColor(light, light, light, 1.0F);
            DossierDeathScreen.paint(g, dossier(c).photo(1), x0, y0, iw, ih);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            g.fill(x0, y0, x0 + iw, y0 + ih, 0xFF0B0A09);
        }
        Component label = DossierDeathScreen.typed(Component.literal(s.opened() ? c.number() : "SCP-"), DossierDeathScreen.TYPEWRITER);
        float size = 3.0F;
        int bar = s.opened() ? 0 : 66;
        float lx = -(font.width(label) * size + bar) / 2.0F;
        int ly = -PHOTO_H / 2 + h - 38;
        DossierDeathScreen.text(g, label.getVisualOrderText(), lx, ly, size, DossierDeathScreen.INK);
        if (bar > 0) {
            int bx = (int) (lx + font.width(label) * size);
            g.fill(bx, ly + 1, bx + bar, ly + 28, 0xFF15110E);
        }
        if (s.contained()) {
            // Koyu fotoğrafın üstünde okunsun diye damga küçük bir kağıda basılır
            g.pose().translate(48.0F, 52.0F, 0.0F);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-9.0F));
            DossierDeathScreen.paint(g, NOTE, -98, -34, 196, 68);
            DossierDeathScreen.drawStamp(g, Component.translatable(s.escaped() ? "case.scpkorku.stamp_escaped" : "case.scpkorku.stamp_done"),
                    0, 0, 0.0F, 2.6F, 4, 1.0F, 1.0F);
        }
        g.flush();
        g.pose().popPose();
    }

    private void note(GuiGraphics g, int cx, int cy, int w, int h, float angle, List<Component> lines, int gap) {
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0F);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        DossierDeathScreen.paint(g, DossierDeathScreen.SHADOW, -w / 2.0F - 14, -h / 2.0F - 6, w + 34, h + 32);
        DossierDeathScreen.paint(g, NOTE, -w / 2.0F, -h / 2.0F, w, h);
        int top = h < 150 ? 22 : 38;
        DossierDeathScreen.drawFitted(g, lines.stream().map(l -> DossierDeathScreen.typed(l, DossierDeathScreen.TYPEWRITER)).toList(),
                -w / 2 + 30, -h / 2 + top, w - 60, h - top - 18, gap);
        g.flush();
        g.pose().popPose();
    }

    private static void pin(GuiGraphics g, int x, int y) {
        DossierDeathScreen.paint(g, PIN, x - 18, y - 22, 48, 48);
    }

    /** İki raptiye arasında hafifçe sarkan kırmızı ip ve gölgesi. */
    private static void rope(GuiGraphics g, float x0, float y0, float x1, float y1) {
        float length = Mth.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0));
        strand(g, x0 + 5, y0 + 9, x1 + 5, y1 + 9, length * 0.06F, 3.0F, 0x70000000);
        strand(g, x0, y0, x1, y1, length * 0.05F, 2.6F, 0xFF7E1511);
        strand(g, x0, y0 - 0.9F, x1, y1 - 0.9F, length * 0.05F, 0.9F, 0xFFB9372E);
    }

    private static void strand(GuiGraphics g, float x0, float y0, float x1, float y1, float sag, float half, int color) {
        int parts = 24;
        float length = Math.max(1.0F, Mth.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)));
        float nx = -(y1 - y0) / length * half, ny = (x1 - x0) / length * half;
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= parts; i++) {
            float t = i / (float) parts;
            float x = Mth.lerp(t, x0, x1), y = Mth.lerp(t, y0, y1) + sag * 4.0F * t * (1.0F - t);
            buffer.vertex(pose, x + nx, y + ny, 0.0F).color(color).endVertex();
            buffer.vertex(pose, x - nx, y - ny, 0.0F).color(color).endVertex();
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
    }
}
