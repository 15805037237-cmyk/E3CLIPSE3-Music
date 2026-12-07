package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicScreen.msg;

final class TrackDisplayScreen extends Screen {
    private final MusicScreen parent;
    private final MusicLibrary.Track track;
    private int x, y, span;
    private boolean failed;

    TrackDisplayScreen(MusicScreen parent, MusicLibrary.Track track) {
        super(Component.literal(track.title()));
        this.parent = parent;
        this.track = track;
    }

    @Override protected void init() {
        span = Math.min(300, width - 12);
        x = (width - span) / 2;
        y = Math.max(2, (height - 132) / 2);
        button(msg("track_instrumental", msg(DisplayConfig.current.instrumental(track) ? "on" : "off")), 25, () -> {
            var next = DisplayConfig.current.copy();
            if (!next.instrumentalTracks.remove(track.id())) next.instrumentalTracks.add(track.id());
            failed = !DisplayConfig.save(next);
            rebuildWidgets();
        });
        button(msg("color.track"), 46, () -> editColor(false));
        button(msg("color.track_world"), 67, () -> editColor(true));
        button(msg("done"), 105, this::onClose);
    }

    private void button(Component caption, int offset, Runnable action) {
        var label = Component.literal(MusicScreen.clip(font, caption.getString(), span - 22));
        var button = addRenderableWidget(Button.builder(label, ignored -> action.run())
                .bounds(x + 8, y + offset, span - 16, 18).build());
        button.setTooltip(Tooltip.create(caption));
    }

    private void editColor(boolean world) {
        var config = DisplayConfig.current;
        minecraft.setScreen(new ColorPickerScreen(this, msg(world ? "color.track_world_title" : "color.track_title", track.title()),
                world ? config.worldLyric(track) : config.lyric(track),
                rgb -> saveColor(world, DisplayConfig.hex(rgb)), () -> saveColor(world, null)));
    }

    private boolean saveColor(boolean world, String color) {
        var next = DisplayConfig.current.copy();
        var colors = world ? next.trackWorldLyricColors : next.trackLyricColors;
        if (color == null) colors.remove(track.id());
        else colors.put(track.id(), color);
        failed = false;
        return DisplayConfig.save(next);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        var cfg = DisplayConfig.current;
        g.fillGradient(0, 0, width, height, 0xff241d19, 0xff110d0c);
        MusicScreen.bevel(g, x, y, span, 132, cfg.panel(), DisplayConfig.blend(cfg.panel(), 0xffffffff, 0.29), 0xff110d0c);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        var cfg = DisplayConfig.current;
        g.centeredText(font, MusicScreen.clip(font, getTitle().getString(), span - 16), width / 2, y + 10, cfg.accent());
        g.centeredText(font, MusicScreen.clip(font, msg(failed ? "config_write_error" : "track_display_hint").getString(), span - 16),
                width / 2, y + 91, 0xffe9d5bb);
        super.extractRenderState(g, mx, my, partial);
    }

    @Override public boolean isPauseScreen() { return parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
