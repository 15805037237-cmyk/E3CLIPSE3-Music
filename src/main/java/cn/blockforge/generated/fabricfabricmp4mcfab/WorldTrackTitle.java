package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Projects camera-relative lyrics into the HUD, after the world and its depth are rendered. */
final class WorldTrackTitle {
    private static final FormattedCharSequence STAR = Component.literal("✦").getVisualOrderText();
    private static final FormattedCharSequence DOT = Component.literal("·").getVisualOrderText();
    private static Font font;
    private static String text;
    private static int wrap, widest, visibleEnd = -1;
    private static List<Line> lines = List.of();
    private static List<FormattedCharSequence> visible = List.of();

    private record Line(int start, int end, int width, FormattedCharSequence full) {}

    static void extract(GuiGraphicsExtractor g) {
        var client = Minecraft.getInstance();
        var player = GeneratedMod.PLAYER;
        var config = DisplayConfig.current;
        var track = player.playing();
        if (!config.showWorldLyrics || client.level == null || client.player == null || track == null
                || config.instrumental(track) || !player.hasStarted() || player.paused() || client.options.hideGui) return;
        double elapsed = player.elapsed();
        var frame = player.lyrics().frame(elapsed, config.lyricOffsetMs);
        if (frame == null) return;
        double age = frame.age(), songRemaining = track.seconds() - elapsed, remaining = Math.min(frame.remaining(), songRemaining);
        if (remaining <= 0) return;
        double duration = age + remaining;
        double arrival = smooth(age / Math.min(0.54, duration * 0.46));
        double opacity = smooth(age / Math.min(0.13, duration * 0.18))
                * smooth(remaining / Math.min(0.24, duration * 0.23));
        if (opacity < 0.035) return;

        float w = g.guiWidth(), h = g.guiHeight();
        if (w < 60 || h < 50) return;
        float unit = (float) Math.clamp(Math.min(w / 510, h / 285), 0.55, 2.4);
        float size = unit * config.worldLyricScale / 100f * (32f / config.worldLyricDistance);
        prepare(client.font, frame.text(), Math.max(36, Math.min(200, (int) (w * 0.64f / size))),
                config.worldLyricTyping ? frame.visibleEnd(songRemaining) : frame.text().length());
        if (visible.isEmpty()) return;

        // Consecutive cues use distinct directions. Short motion also works in a tight field of view.
        double angle = (Math.floorMod(track.id().hashCode(), 8) + (long) frame.index() * 3) * Math.PI / 4;
        float dx = config.worldLyricMotion ? (float) Math.cos(angle) : 0;
        float dy = config.worldLyricMotion ? (float) Math.sin(angle) : 0;
        float approach = (float) (1 - arrival);
        float x = w * (0.5f + dx * (0.12f + approach * 0.22f));
        float y = h * (0.34f + dy * (0.10f + approach * 0.16f)) + (float) Math.sin(age * 2) * 1.8f * unit;
        float perspective = size / (1f + approach * 0.86f);
        float yaw = dx * (0.17f + approach * 0.68f);
        float pitch = dy * (0.11f + approach * 0.50f);
        float angleZ = (-dx * 0.14f + dy * 0.07f) * approach;
        float marginX = Math.min(w * 0.47f, (widest / 2f + 7) * perspective + 5);
        float marginY = Math.min(h * 0.46f, (lines.size() * 6f + 8) * perspective + 5);

        int color = config.worldLyric(track);
        int halo = DisplayConfig.blend(color, 0xffffffff, 0.34);
        var effect = DisplayConfig.LyricEffect.parse(config.worldLyricEffect);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(Math.clamp(x, marginX, w - marginX), Math.clamp(y, marginY, h - marginY));
        pose.rotate(angleZ);
        pose.scale(perspective * (float) Math.cos(yaw), perspective * (float) Math.cos(pitch));
        if (effect == DisplayConfig.LyricEffect.SPARKLES) particles(g, age, opacity, halo);
        for (int row = 0; row < visible.size(); row++) {
            var line = lines.get(row);
            var shown = visible.get(row);
            int px = -line.width() / 2, py = row * 12 - (lines.size() - 1) * 6 - 4;
            if (config.lyricBackground) g.fill(px - 3, py - 1, px + font.width(shown) + 3, py + 10, argb(0x100a16, opacity * 0.62));
            int rim = argb(DisplayConfig.blend(color, 0xff080612, 0.73), opacity);
            g.text(font, shown, px + (dx < 0 ? -2 : 2), py + 2, rim, false);
            if (effect != DisplayConfig.LyricEffect.PLAIN) {
                int glow = argb(halo, opacity * 0.24);
                g.text(font, shown, px - 2, py, glow, false);
                g.text(font, shown, px + 2, py, glow, false);
                g.text(font, shown, px, py - 2, glow, false);
                g.text(font, shown, px, py + 2, glow, false);
            }
            g.text(font, shown, px, py, argb(color, opacity), true);
        }
        pose.popMatrix();
    }

    private static void prepare(Font currentFont, String fullText, int maxWidth, int end) {
        if (font != currentFont || !fullText.equals(text) || wrap != maxWidth) {
            font = currentFont;
            text = fullText;
            wrap = maxWidth;
            var layout = new ArrayList<Line>();
            font.getSplitter().splitLines(text, wrap, Style.EMPTY, false, (style, from, to) -> {
                if (layout.size() >= 4) return;
                var chars = Component.literal(text.substring(from, to)).getVisualOrderText();
                layout.add(new Line(from, to, font.width(chars), chars));
            });
            lines = List.copyOf(layout);
            widest = lines.stream().mapToInt(Line::width).max().orElse(0);
            visibleEnd = -1;
        }
        if (end == visibleEnd) return;
        visibleEnd = end;
        var glyphs = new ArrayList<FormattedCharSequence>();
        for (var line : lines) {
            if (line.start() >= end) break;
            glyphs.add(end >= line.end() ? line.full()
                    : Component.literal(text.substring(line.start(), end)).getVisualOrderText());
        }
        visible = List.copyOf(glyphs);
    }

    private static void particles(GuiGraphicsExtractor g, double age, double opacity, int color) {
        for (int i = 0; i < 10; i++) {
            double theta = age * (i % 2 == 0 ? 1.55 : -1.15) + i * 2 * Math.PI / 10;
            double burst = Math.exp(-age * 4) * 12;
            double twinkle = 0.5 + 0.5 * Math.sin(age * 7 + i * 2.4);
            var glyph = i % 3 == 0 ? STAR : DOT;
            int x = (int) (Math.cos(theta) * (widest / 2.0 + 8 + burst));
            int y = (int) (Math.sin(theta) * (5 + lines.size() * 5 + burst * 0.5));
            g.text(font, glyph, x - font.width(glyph) / 2, y - 4, argb(color, opacity * (0.25 + twinkle * 0.55)), false);
        }
    }

    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static int argb(int rgb, double alpha) { return (int) (255 * alpha) << 24 | rgb & 0xffffff; }
}
