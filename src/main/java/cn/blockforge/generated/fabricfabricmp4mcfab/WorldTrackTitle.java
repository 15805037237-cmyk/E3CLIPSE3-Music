package cn.blockforge.generated.fabricfabricmp4mcfab;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Depth-tested, client-only lyrics tracked by the playback position. */
final class WorldTrackTitle {
    private static final int FULL_LIGHT = 0x00f000f0;
    private static final FormattedCharSequence STAR = Component.literal("✦").getVisualOrderText();
    private static final FormattedCharSequence DOT = Component.literal("·").getVisualOrderText();
    private static ClientLevel world;
    private static Object voice;
    private static Font font;
    private static String text;
    private static List<Line> lines = List.of();
    private static int widest;
    private static Vec3 anchor;
    private static int anchoredCue;
    private static double previousTime;

    private record Line(FormattedCharSequence text, int width) {}

    static void submit(LevelRenderContext context) {
        var client = Minecraft.getInstance();
        var player = GeneratedMod.PLAYER;
        var config = DisplayConfig.current;
        var track = player.playing();
        var camera = context.levelState().cameraRenderState;
        if (world != client.level || voice != player.seekTarget()) {
            world = client.level;
            voice = player.seekTarget();
            anchor = null;
        }
        if (!config.showWorldLyrics || world == null || track == null || config.instrumental(track) || player.paused() || !player.hasStarted()
                || !camera.initialized || camera.isPanoramicMode || client.options.hideGui) {
            anchor = null;
            return;
        }
        double elapsed = player.elapsed();
        var frame = player.lyrics().frame(elapsed, config.lyricOffsetMs);
        if (frame == null) { anchor = null; return; }
        var forward = Vec3.directionFromRotation(camera.xRot, camera.yRot);
        if (anchor == null || frame.index() != anchoredCue || Math.abs(elapsed - previousTime) > 0.75
                || anchor.distanceToSqr(camera.pos) > 64 || anchor.distanceToSqr(camera.pos) < 0.64
                || anchor.subtract(camera.pos).normalize().dot(forward) < 0.65) {
            anchoredCue = frame.index();
            anchor = camera.pos.add(forward.scale(config.worldLyricDistance / 10.0)).add(0, 0.27, 0);
        }
        previousTime = elapsed;
        if (!frame.text().equals(text) || font != client.font) {
            text = frame.text();
            font = client.font;
            lines = font.split(Component.literal(text), 160).stream().limit(4).map(l -> new Line(l, font.width(l))).toList();
            widest = lines.stream().mapToInt(Line::width).max().orElse(0);
        }
        double age = frame.age(), remaining = Math.min(frame.remaining(), track.seconds() - elapsed);
        double duration = age + remaining;
        double start = smooth(age / Math.min(0.23, Math.max(0.001, duration * 0.32)));
        double end = smooth(remaining / Math.min(0.27, Math.max(0.001, duration * 0.32)));
        double opacity = start * end;
        if (opacity < 0.035) return;
        var effect = DisplayConfig.LyricEffect.parse(config.worldLyricEffect);
        boolean sparkles = effect == DisplayConfig.LyricEffect.SPARKLES;
        int color = config.worldLyric(track);
        int halo = DisplayConfig.blend(color, 0xffffffff, 0.34);
        var pose = context.poseStack();
        var relative = anchor.subtract(camera.pos);
        pose.pushPose();
        pose.translate(relative.x, relative.y + Math.sin(age * 2.2) * 0.028 - (1 - start) * 0.14 + (1 - end) * 0.1, relative.z);
        pose.mulPose(camera.orientation);
        if (sparkles) {
            pose.mulPose(Axis.YP.rotationDegrees((float) ((1 - start) * 19 + 3 * Math.sin(age * 1.5))));
            pose.mulPose(Axis.ZP.rotationDegrees((float) ((1 - start) * 5 + Math.sin(age * 2) * 1.1)));
        }
        float scale = (float) (0.014 * config.worldLyricScale / 100 * (0.78 + start * 0.22 + (sparkles ? Math.sin(Math.PI * start) * 0.12 : 0)));
        pose.scale(scale, -scale, scale);
        var collector = context.submitNodeCollector();
        if (sparkles) particles(collector, pose, age, opacity, halo);
        int row = 0;
        for (var line : lines) {
            float x = -line.width() / 2f;
            float y = (row++ - (lines.size() - 1) / 2f) * 12;
            if (effect != DisplayConfig.LyricEffect.PLAIN) {
                pose.pushPose();
                pose.translate(0, 0, -0.55);
                float radius = (float) (1.05 + Math.sin(age * 5) * 0.24 + (1 - start));
                int glow = argb(halo, opacity * (0.16 + 0.12 * (1 - start)));
                for (int i = 0; i < 8; i++) {
                    double angle = i * Math.PI / 4;
                    draw(collector, pose, x + radius * (float) Math.cos(angle), y + radius * (float) Math.sin(angle), line.text(), glow, 0, false);
                }
                pose.popPose();
            }
            draw(collector, pose, x, y, line.text(), 0xff000000 | color, config.lyricBackground ? argb(0, opacity * 0.25) : 0, true);
        }
        pose.popPose();
    }

    private static void particles(OrderedSubmitNodeCollector collector, PoseStack pose, double age, double opacity, int color) {
        int n = 12;
        for (int i = 0; i < n; i++) {
            double theta = age * (i % 2 == 0 ? 1.55 : -1.15) + i * 2 * Math.PI / n;
            double burst = Math.exp(-age * 4) * 12;
            double twinkle = 0.5 + 0.5 * Math.sin(age * 7 + i * 2.4);
            var glyph = i % 3 == 0 ? STAR : DOT;
            pose.pushPose();
            pose.translate(Math.cos(theta) * (widest / 2.0 + 8 + burst), Math.sin(theta) * (7 + lines.size() * 5 + burst * 0.5), 5 * Math.sin(theta + i));
            float size = (float) (0.6 + twinkle * 0.4);
            pose.scale(size, size, size);
            draw(collector, pose, -font.width(glyph) / 2f, -4, glyph, argb(color, opacity * (0.25 + twinkle * 0.55)), 0, false);
            pose.popPose();
        }
    }

    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static int argb(int rgb, double alpha) { return (int) (255 * alpha) << 24 | rgb & 0xffffff; }
    private static void draw(OrderedSubmitNodeCollector collector, PoseStack pose, float x, float y,
                             FormattedCharSequence text, int color, int background, boolean shadow) {
        if ((color >>> 24) < 8) return;
        collector.submitText(pose, x, y, text, shadow, Font.DisplayMode.NORMAL, FULL_LIGHT, color, background, 0);
    }
}
