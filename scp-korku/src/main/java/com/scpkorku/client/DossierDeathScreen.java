package com.scpkorku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Cinayet masası görünümlü ölüm ekranı: soluk, ara sıra titreyen bir lambanın altında SCP dosyaları.
 * Düğmelerin davranışı vanilla ölüm ekranından gelir (bekleme süresi, hardcore, çıkış onayı); burada yalnızca görünüş değişir.
 */
public class DossierDeathScreen extends DeathScreen {
    private static final ResourceLocation DESK = gui("desk");
    private static final ResourceLocation PAPER = gui("paper");
    private static final ResourceLocation FOLDER = gui("folder");
    private static final ResourceLocation LIGHT = gui("light");
    private static final ResourceLocation LAMP = gui("lamp");
    private static final ResourceLocation LAMP_GLOW = gui("lamp_glow");
    private static final ResourceLocation COFFEE = gui("coffee_ring");
    private static final ResourceLocation CLIP = gui("paper_clip");

    private static final int INK = 0xFF2A2420;
    private static final int FADED_INK = 0xFF6B5D4A;
    private static final int RED_INK = 0xFF9C1B1B;

    private static final int FOLDER_START = 10, FOLDER_LAND = 18, STAMP_START = 26, STAMP_LAND = 30;
    private static final int TAB_WIDTH = 56, TAB_HEIGHT = 12;

    @Nullable
    private final Component cause;
    private final List<PaperButton> paperButtons = new ArrayList<>();
    private final RandomSource random = RandomSource.create();
    private ScpDossier dossier;

    private int age;
    private float light, lightOld;
    private int nextFlicker = 70, flickerLeft;

    private int fx, fy, fw, fh;

    public DossierDeathScreen(@Nullable Component cause, boolean hardcore) {
        super(cause, hardcore);
        this.cause = cause;
        this.dossier = ScpDossier.ALL.stream().filter(d -> d.killed(cause)).findFirst()
                .orElseGet(() -> ScpDossier.ALL.get(random.nextInt(ScpDossier.ALL.size())));
    }

    private static ResourceLocation gui(String name) {
        return new ResourceLocation(ScpKorku.MODID, "textures/gui/dossier/" + name + ".png");
    }

    @Override
    protected void init() {
        super.init();
        fw = Math.min(width - 20, 420);
        fh = Math.min(height - 46, 240);
        fx = (width - fw) / 2;
        fy = 38 + (height - 46 - fh) / 2;

        // Vanilla düğmeleri ekrandan al, yerlerine onları çağıran kağıt düğmeleri dosyanın altına koy.
        List<Button> vanilla = new ArrayList<>();
        children().forEach(c -> {
            if (c instanceof Button b) vanilla.add(b);
        });
        vanilla.forEach(this::removeWidget);
        paperButtons.clear();
        int gap = 8;
        int bw = (fw - 12 - gap * (vanilla.size() - 1)) / Math.max(1, vanilla.size());
        for (int i = 0; i < vanilla.size(); i++) {
            PaperButton b = new PaperButton(fx + 6 + i * (bw + gap), fy + fh - 23, bw, 17, vanilla.get(i));
            paperButtons.add(addRenderableWidget(b));
        }

        for (ResourceLocation smooth : List.of(LIGHT, LAMP_GLOW)) {
            minecraft.getTextureManager().getTexture(smooth).setFilter(true, false);
        }
        for (ScpDossier d : ScpDossier.ALL) {
            minecraft.getTextureManager().getTexture(d.photo()).setFilter(true, false);
        }
    }

    // ------------------------------------------------------------ zaman, ışık, ses
    @Override
    public void tick() {
        super.tick();
        age++;
        paperButtons.forEach(PaperButton::sync);

        lightOld = light;
        light = nextLight();

        if (age == 5) play(SoundEvents.LEVER_CLICK, 0.6F, 0.5F);
        if (age == FOLDER_START) play(SoundEvents.BOOK_PAGE_TURN, 0.7F, 1.0F);
        if (age == FOLDER_LAND) play(SoundEvents.BOOK_PUT, 0.6F, 1.0F);
        if (age == STAMP_LAND) play(SoundEvents.WOOD_PLACE, 0.5F, 0.9F);
    }

    /** Lamba önce cızırdayarak yanar; sonra soluk yanar ve arada bir titrer. */
    private float nextLight() {
        if (age < 5) return 0.0F;
        if (age < 7) return 0.7F;
        if (age < 9) return 0.08F;

        // Erişilebilirlik ayarı "şimşek parlamasını gizle" açıksa titreme çok hafif olur.
        boolean gentle = minecraft.options.hideLightningFlash().get();
        if (flickerLeft > 0) {
            flickerLeft--;
            if (gentle) return 0.82F;
            return random.nextInt(3) == 0 ? 0.85F : 0.12F + random.nextFloat() * 0.4F;
        }
        if (--nextFlicker <= 0) {
            flickerLeft = 3 + random.nextInt(7);
            nextFlicker = 70 + random.nextInt(170);
            if (!gentle) play(SoundEvents.REDSTONE_TORCH_BURNOUT, 1.9F, 0.06F);
        }
        return 0.95F + 0.05F * Mth.sin(age * 0.21F);
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------ girdi
    private int tabX(int index) {
        return fx + 8 + index * (TAB_WIDTH + 3);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && age >= FOLDER_LAND && mouseY >= fy - TAB_HEIGHT && mouseY < fy) {
            for (int i = 0; i < ScpDossier.ALL.size(); i++) {
                ScpDossier d = ScpDossier.ALL.get(i);
                if (mouseX >= tabX(i) && mouseX < tabX(i) + TAB_WIDTH && d != dossier) {
                    dossier = d;
                    play(SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    // ------------------------------------------------------------ çizim
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float time = age + partialTick;
        PoseStack pose = g.pose();

        g.blit(DESK, 0, 0, 0.0F, 0.0F, width, height, 256, 256);
        drawClosedFile(g, fx + 26, fy + 34, -7.0F);
        drawClosedFile(g, fx + fw - 120, fy + 14, 5.0F);

        float slide = 1.0F - progress(time, FOLDER_START, FOLDER_LAND);
        pose.pushPose();
        pose.translate(0.0F, slide * slide * slide * height, 0.0F);
        drawFolder(g);
        drawLeftPage(g, fx + 6, fy + 6, (fw - 15) / 2, fh - 34, time);
        drawRightPage(g, fx + fw - 6 - (fw - 15) / 2, fy + 6, (fw - 15) / 2, fh - 34);
        for (PaperButton b : paperButtons) {
            b.render(g, mouseX, mouseY, partialTick);
        }
        pose.popPose();

        drawLight(g, time, Mth.lerp(partialTick, lightOld, light));
    }

    private static float progress(float time, int from, int to) {
        return Mth.clamp((time - from) / (to - from), 0.0F, 1.0F);
    }

    private static void texture(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(texture, x, y, w, h, 0.0F, 0.0F, 1, 1, 1, 1);
    }

    /** Döşenen kağıt dokusuyla, gölgeli ve kenarlıklı bir yüzey. */
    private static void sheet(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int border) {
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x55000000);
        g.blit(texture, x, y, 0.0F, 0.0F, w, h, 128, 128);
        g.renderOutline(x, y, w, h, border);
    }

    /** Masada kapalı duran, altta kalmış dosyalar (yalnızca süs). */
    private void drawClosedFile(GuiGraphics g, int x, int y, float angle) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x + 50, y + 70, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        g.setColor(0.62F, 0.62F, 0.62F, 1.0F);
        sheet(g, FOLDER, -76, -92, 152, 184, 0xFF3A2A16);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
    }

    private void drawFolder(GuiGraphics g) {
        for (int i = 0; i < ScpDossier.ALL.size(); i++) {
            ScpDossier d = ScpDossier.ALL.get(i);
            float c = d == dossier ? 1.0F : 0.6F;
            g.setColor(c, c, c, 1.0F);
            sheet(g, FOLDER, tabX(i), fy - TAB_HEIGHT, TAB_WIDTH, TAB_HEIGHT + 4, 0xFF5A4120);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            g.drawString(font, d.number(), tabX(i) + (TAB_WIDTH - font.width(d.number())) / 2, fy - TAB_HEIGHT + 3, INK, false);
        }
        sheet(g, FOLDER, fx, fy, fw, fh, 0xFF5A4120);
        g.fill(fx + fw / 2 - 1, fy + 1, fx + fw / 2 + 1, fy + fh - 1, 0x50000000);
    }

    /** Sol sayfa: fotoğraf ve kurbanın bilgileri. */
    private void drawLeftPage(GuiGraphics g, int x, int y, int w, int h, float time) {
        sheet(g, PAPER, x, y, w, h, 0xFF8C7C5C);
        PoseStack pose = g.pose();

        int captionHeight = 12, linesHeight = 48;
        int photoH = Math.min(h - 18 - captionHeight - linesHeight, (w - 24) * 3 / 4);
        int photoW = photoH * 4 / 3;
        int cx = x + w / 2, cy = y + 10 + photoH / 2;

        pose.pushPose();
        pose.translate(cx, cy, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(-2.0F));
        g.fill(-photoW / 2 - 2, -photoH / 2 - 2, photoW / 2 + 6, photoH / 2 + 6, 0x40000000);
        g.fill(-photoW / 2 - 4, -photoH / 2 - 4, photoW / 2 + 4, photoH / 2 + 4, 0xFFE9E4D6);
        texture(g, dossier.photo(), -photoW / 2, -photoH / 2, photoW, photoH);
        texture(g, CLIP, -photoW / 2 + 10, -photoH / 2 - 11, 8, 20);
        pose.popPose();

        int ty = cy + photoH / 2 + 9;
        smallCentered(g, dossier.text("caption"), cx, ty, w - 10, FADED_INK);
        ty += captionHeight;
        g.fill(x + 8, ty - 3, x + w - 8, ty - 2, 0x606B5D4A);

        List<Component> lines = new ArrayList<>();
        lines.add(field("victim", minecraft.player == null ? Component.empty() : minecraft.player.getDisplayName()));
        if (cause != null) lines.add(field("cause", cause));
        lines.add(field("score", Component.literal(String.valueOf(minecraft.player == null ? 0 : minecraft.player.getScore()))));
        drawFitted(g, lines, x + 8, ty + 1, w - 16, y + h - ty - 4, 0);

        // "ÖLDÜ" damgası fotoğrafın köşesine iner
        if (time >= STAMP_START) {
            float p = progress(time, STAMP_START, STAMP_LAND);
            Component stamp = Component.translatable("dossier.scpkorku.stamp");
            float stampWidth = font.width(stamp) + 10;
            float scale = Math.min(2.0F, w * 0.5F / stampWidth);
            drawStamp(g, stamp, x + w - 8 - (int) (stampWidth * scale / 2), cy + photoH / 2 - 8,
                    -13.0F, scale * (1.0F + (1.0F - p) * 1.6F), p);
        }
    }

    /** Sağ sayfa: SCP'nin bilgileri. */
    private void drawRightPage(GuiGraphics g, int x, int y, int w, int h) {
        sheet(g, PAPER, x, y, w, h, 0xFF8C7C5C);
        texture(g, COFFEE, x + w - 56, y + h - 54, 48, 48);
        PoseStack pose = g.pose();

        pose.pushPose();
        pose.translate(x + 8, y + 7, 0.0F);
        pose.scale(2.0F, 2.0F, 1.0F);
        g.drawString(font, dossier.number(), 0, 0, INK, false);
        pose.popPose();
        if (dossier.killed(cause)) {
            // Başlığın yanına; sayfa darsa sağ alt köşeye basılır
            Component stamp = Component.translatable("dossier.scpkorku.responsible");
            int stampWidth = font.width(stamp) + 10;
            boolean fits = 8 + font.width(dossier.number()) * 2 + 6 + stampWidth + 4 <= w;
            drawStamp(g, stamp, x + w - 4 - stampWidth / 2, fits ? y + 16 : y + h - 18, 4.0F, 1.0F, 1.0F);
        }

        Component name = dossier.text("name").copy().withStyle(ChatFormatting.BOLD);
        g.drawString(font, name, x + 8, y + 25, INK, false);
        g.fill(x + 8, y + 35, x + w - 8, y + 36, INK);

        List<Component> lines = List.of(
                field("class", dossier.text("class")),
                field("description", dossier.text("description")),
                field("containment", dossier.text("containment")),
                field("effect", dossier.text("effect")));
        drawFitted(g, lines, x + 8, y + 40, w - 16, h - 43, 3);
    }

    /** "Başlık: değer" biçiminde satır; başlık koyu kırmızı. */
    private static Component field(String key, Component value) {
        return Component.translatable("dossier.scpkorku.field." + key).withStyle(s -> s.withColor(RED_INK & 0xFFFFFF))
                .append(Component.literal(" "))
                .append(Component.empty().withStyle(s -> s.withColor(INK & 0xFFFFFF)).append(value));
    }

    /** Metni alana sığan en büyük boyda yazar. Boylar, harfler net kalsın diye tam ekran pikseline denk gelir. */
    private void drawFitted(GuiGraphics g, List<Component> paragraphs, int x, int y, int w, int h, int gap) {
        int guiScale = Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
        float scale = 1.0F;
        List<List<FormattedCharSequence>> wrapped = List.of();
        for (int step = guiScale; step >= 1; step--) {
            scale = (float) step / guiScale;
            int wrapWidth = (int) (w / scale);
            wrapped = paragraphs.stream().map(p -> font.split(p, wrapWidth)).toList();
            int lineCount = wrapped.stream().mapToInt(List::size).sum();
            if (lineCount * 9 * scale + gap * (paragraphs.size() - 1) <= h) break;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        float ty = 0.0F;
        for (List<FormattedCharSequence> paragraph : wrapped) {
            for (FormattedCharSequence line : paragraph) {
                g.drawString(font, line, 0, Math.round(ty), INK, false);
                ty += 9.0F;
            }
            ty += gap / scale;
        }
        g.pose().popPose();
    }

    private void smallCentered(GuiGraphics g, Component text, int cx, int y, int maxWidth, int color) {
        int guiScale = Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
        float scale = 1.0F;
        for (int step = guiScale; step >= 1 && font.width(text) * scale > maxWidth; step--) {
            scale = (float) step / guiScale;
        }
        g.pose().pushPose();
        g.pose().translate(cx - font.width(text) * scale / 2.0F, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private void drawStamp(GuiGraphics g, Component stamp, int cx, int cy, float angle, float scale, float alpha) {
        int color = (Math.max(8, (int) (alpha * 215)) << 24) | (RED_INK & 0xFFFFFF);
        int tw = font.width(stamp);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0F);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        g.pose().scale(scale, scale, 1.0F);
        g.renderOutline(-tw / 2 - 5, -10, tw + 10, 18, color); // üstte Ö, Ü, İ noktalarına yer var
        g.renderOutline(-tw / 2 - 4, -9, tw + 8, 16, color);
        g.drawString(font, stamp, -tw / 2, -4, color, false);
        g.pose().popPose();
    }

    /** Masaya düşen ışık, kenarlardaki karanlık ve yukarıdan sarkan lamba. */
    private void drawLight(GuiGraphics g, float time, float brightness) {
        float sway = Mth.sin(time * 0.045F);
        int dx = Math.round(sway * 5.0F);
        texture(g, LIGHT, dx - 10, 0, width + 20, height);
        int dark = (int) ((1.0F - brightness) * 235.0F);
        if (dark > 0) g.fill(0, 0, width, height, dark << 24);

        g.pose().pushPose();
        g.pose().translate(width / 2.0F, -4.0F, 0.0F);
        g.pose().mulPose(Axis.ZP.rotationDegrees(-sway * 2.5F));
        float shade = 0.45F + 0.55F * brightness;
        g.setColor(shade, shade, shade, 1.0F);
        texture(g, LAMP, -32, 0, 64, 32);
        g.setColor(1.0F, 1.0F, 1.0F, brightness);
        texture(g, LAMP_GLOW, -32, 0, 64, 32);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.pose().popPose();
    }

    /** Dosyanın altındaki kağıt şerit düğme; basılınca vanilla düğmeyi çalıştırır. */
    private static class PaperButton extends Button {
        private final Button vanilla;

        PaperButton(int x, int y, int w, int h, Button vanilla) {
            super(x, y, w, h, vanilla.getMessage(), b -> vanilla.onPress(), DEFAULT_NARRATION);
            this.vanilla = vanilla;
            sync();
        }

        void sync() {
            active = vanilla.active;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hot = active && isHoveredOrFocused();
            sheet(g, PAPER, getX(), getY(), getWidth(), getHeight(), hot ? RED_INK : 0xFF5A4120);
            int color = !active ? 0xFF9A8C74 : hot ? RED_INK : INK;
            var font = Minecraft.getInstance().font;
            int tx = getX() + (getWidth() - font.width(getMessage())) / 2;
            int ty = getY() + (getHeight() - 8) / 2;
            g.drawString(font, getMessage(), tx, ty, color, false);
            if (hot) g.fill(tx, ty + 9, tx + font.width(getMessage()), ty + 10, RED_INK);
        }
    }
}
