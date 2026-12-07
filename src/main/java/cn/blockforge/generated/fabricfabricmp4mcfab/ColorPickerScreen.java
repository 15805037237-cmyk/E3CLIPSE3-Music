package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.awt.Color;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicScreen.msg;

final class ColorPickerScreen extends Screen {
    private final Screen parent;
    private final IntPredicate apply;
    private final BooleanSupplier reset;
    private final int original;
    private float hue, saturation, brightness;
    private int left, top, span, plane, tall, drag;
    private boolean failed;

    ColorPickerScreen(Screen parent, Component title, int color, IntPredicate apply, BooleanSupplier reset) {
        super(title);
        this.parent = parent;
        this.apply = apply;
        this.reset = reset;
        original = color;
        float[] hsv = Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        hue = hsv[0]; saturation = hsv[1]; brightness = hsv[2];
    }

    @Override protected void init() {
        drag = 0;
        span = Math.min(288, width - 12);
        tall = Math.min(108, height - 86);
        plane = span - 33;
        left = (width - span) / 2;
        top = (height - tall - 76) / 2;
        int n = reset == null ? 2 : 3;
        addButton("cancel", 0, n, this::onClose);
        if (reset != null) addButton("color.clear_track", 1, n, () -> finish(reset.getAsBoolean()));
        addButton("color.apply", n - 1, n, () -> finish(apply.test(color())));
    }

    private void addButton(String key, int index, int n, Runnable action) {
        int from = index * span / n, to = (index + 1) * span / n;
        var caption = msg(key);
        var btn = Button.builder(Component.literal(MusicScreen.clip(font, caption.getString(), to - from - 8)), ignored -> action.run())
                .bounds(left + from, top + tall + 54, to - from - 3, 18).build();
        btn.setTooltip(net.minecraft.client.gui.components.Tooltip.create(caption));
        addRenderableWidget(btn);
    }
    private int color() { return Color.HSBtoRGB(hue, saturation, brightness); }
    private void finish(boolean ok) { if (ok) onClose(); else failed = true; }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, 0xff201916, 0xff0e0b0a);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        g.centeredText(font, MusicScreen.clip(font, getTitle().getString(), span), width / 2, top + 1, 0xfff6ebdc);
        int py = top + 17, hx = left + plane + 8;
        for (int column = 0; column < 64; column++) {
            int x = left + plane * column / 64, right = left + plane * (column + 1) / 64;
            g.fillGradient(x, py, right, py + tall, Color.HSBtoRGB(hue, column / 63f, 1), 0xff000000);
        }
        for (int row = 0; row < 6; row++) {
            int y = py + tall * row / 6, end = py + tall * (row + 1) / 6;
            g.fillGradient(hx, y, left + span, end, Color.HSBtoRGB(row / 6f, 1, 1), Color.HSBtoRGB((row + 1) / 6f, 1, 1));
        }
        int px = left + Math.round(saturation * (plane - 1)), cy = py + Math.round((1 - brightness) * (tall - 1));
        MusicScreen.bevel(g, px - 4, cy - 4, 9, 9, color(), 0xffffffff, 0xff000000);
        int hy = py + Math.round(hue * (tall - 1));
        g.fill(hx - 3, hy - 1, left + span + 2, hy + 2, 0xff111111);
        g.fill(hx - 2, hy, left + span + 1, hy + 1, 0xffffffff);
        int swatch = py + tall + 5;
        MusicScreen.bevel(g, left, swatch, 22, 13, original, 0xffeee5d6, 0xff130e0b);
        MusicScreen.bevel(g, left + 25, swatch, 22, 13, color(), 0xffeee5d6, 0xff130e0b);
        g.text(font, DisplayConfig.hex(color()), left + 52, swatch + 2, 0xfff6ebdc);
        g.centeredText(font, MusicScreen.clip(font, msg(failed ? "config_write_error" : "color.hint").getString(), span),
                width / 2, top + tall + 42, 0xffcec0ae);
        super.extractRenderState(g, mouseX, mouseY, partial);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0 && event.y() >= top + 17 && event.y() < top + 17 + tall) {
            if (event.x() >= left && event.x() < left + plane) drag = 1;
            if (event.x() >= left + plane + 8 && event.x() < left + span) drag = 2;
            if (drag != 0) { pick(event); return true; }
        }
        return super.mouseClicked(event, doubled);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0 && drag != 0) { pick(event); return true; }
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0 && drag != 0) { pick(event); drag = 0; return true; }
        return super.mouseReleased(event);
    }
    private void pick(MouseButtonEvent event) {
        float vertical = (float) Math.clamp((event.y() - top - 17) / Math.max(1, tall - 1), 0, 1);
        if (drag == 2) hue = Math.min(0.9999f, vertical);
        else {
            saturation = (float) Math.clamp((event.x() - left) / Math.max(1, plane - 1), 0, 1);
            brightness = 1 - vertical;
        }
    }
    @Override public boolean isPauseScreen() { return parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
