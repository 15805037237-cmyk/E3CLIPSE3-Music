package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicScreen.msg;

final class DisplaySettingsScreen extends Screen {
    private final MusicScreen parent;
    private DisplayConfig draft = DisplayConfig.current.copy();
    private int page, x, span, top;
    private Component status;

    DisplaySettingsScreen(MusicScreen parent) { super(msg("settings")); this.parent = parent; }

    @Override protected void init() {
        span = Math.min(468, width - 12);
        x = (width - span) / 2;
        top = Math.max(2, (height - 188) / 2);
        int at = top + 24;
        switch (page) {
            case 0 -> {
                toggle("showVinyl", draft.showVinyl, 0, at, () -> draft.showVinyl = !draft.showVinyl);
                toggle("spinVinyl", draft.spinVinyl, 1, at, () -> draft.spinVinyl = !draft.spinVinyl);
                toggle("showAlbumArt", draft.showAlbumArt, 0, at + 21, () -> draft.showAlbumArt = !draft.showAlbumArt);
                toggle("showImportNotes", draft.showImportNotes, 1, at + 21, () -> draft.showImportNotes = !draft.showImportNotes);
                half(msg("deck_side", msg("RIGHT".equals(draft.turntableSide) ? "right" : "left")), 0, at + 42,
                        () -> draft.turntableSide = "RIGHT".equals(draft.turntableSide) ? "LEFT" : "RIGHT");
                half(msg("pref.playerAnchor", anchorName(draft.playerAnchor)), 1, at + 42, () -> draft.playerAnchor = cycle(draft.playerAnchor));
                adjust("x_offset", draft.playerOffsetX, 0, at + 63, amount -> draft.playerOffsetX = offset(draft.playerOffsetX, amount * 5));
                adjust("y_offset", draft.playerOffsetY, 1, at + 63, amount -> draft.playerOffsetY = offset(draft.playerOffsetY, amount * 5));
                segment(msg("layout.title"), 0, 3, at + 84, () -> layout(PlayerLayout.Panel.MAIN));
                paint("color.panel", draft.panel(), 1, 3, at + 84, rgb -> draft.panelColor = DisplayConfig.hex(rgb));
                paint("color.accent", draft.accent(), 2, 3, at + 84, rgb -> draft.accentColor = DisplayConfig.hex(rgb));
            }
            case 1 -> {
                toggle("showHudTrack", draft.showHudTrack, 0, at, () -> draft.showHudTrack = !draft.showHudTrack);
                toggle("showHudCover", draft.showHudCover, 1, at, () -> draft.showHudCover = !draft.showHudCover);
                toggle("showHudProgress", draft.showHudProgress, 0, at + 21, () -> draft.showHudProgress = !draft.showHudProgress);
                half(msg("pref.miniAnchor", anchorName(draft.miniAnchor)), 1, at + 21, () -> draft.miniAnchor = cycle(draft.miniAnchor));
                adjust("x_offset", draft.miniOffsetX, 0, at + 42, amount -> draft.miniOffsetX = offset(draft.miniOffsetX, amount * 5));
                adjust("y_offset", draft.miniOffsetY, 1, at + 42, amount -> draft.miniOffsetY = offset(draft.miniOffsetY, amount * 5));
                toggle("showMenuButton", draft.showMenuButton, 0, at + 63, () -> draft.showMenuButton = !draft.showMenuButton);
                half(msg("layout.title"), 1, at + 63, () -> layout(PlayerLayout.Panel.MINI));
                segment(msg("pref.showMiniWithoutTimedLyrics", msg(draft.showMiniWithoutTimedLyrics ? "on" : "off")), 0, 1,
                        at + 84, () -> draft.showMiniWithoutTimedLyrics = !draft.showMiniWithoutTimedLyrics);
            }
            case 2 -> {
                toggle("showLyrics", draft.showLyrics, 0, at, () -> draft.showLyrics = !draft.showLyrics);
                toggle("showHudLyrics", draft.showHudLyrics, 1, at, () -> draft.showHudLyrics = !draft.showHudLyrics);
                toggle("lyricBackground", draft.lyricBackground, 0, at + 21, () -> draft.lyricBackground = !draft.lyricBackground);
                half(msg("pref.hudAnchor", anchorName(draft.hudAnchor)), 1, at + 21, () -> draft.hudAnchor = cycle(draft.hudAnchor));
                adjust("x_offset", draft.hudOffsetX, 0, at + 42, amount -> draft.hudOffsetX = offset(draft.hudOffsetX, amount * 5));
                adjust("y_offset", draft.hudOffsetY, 1, at + 42, amount -> draft.hudOffsetY = offset(draft.hudOffsetY, amount * 5));
                adjust("lyric_offset", draft.lyricOffsetMs, 0, at + 63, amount -> draft.lyricOffsetMs = Math.clamp(draft.lyricOffsetMs + amount * 100, -60_000, 60_000));
                half(msg("color.lyric_mode", msg("color." + draft.lyricColorMode)), 1, at + 63,
                        () -> draft.lyricColorMode = "COVER".equals(draft.lyricColorMode) ? "FIXED" : "COVER");
                paint("color.lyric", draft.lyric(null), 0, 2, at + 84, rgb -> draft.lyricColor = DisplayConfig.hex(rgb));
            }
            case 3 -> {
                toggle("soundPhysicsMusic", draft.soundPhysicsMusic, 0, at, () -> draft.soundPhysicsMusic = !draft.soundPhysicsMusic);
                toggle("yieldToDango", draft.yieldToDango, 1, at, () -> draft.yieldToDango = !draft.yieldToDango);
                toggle("showWorldLyrics", draft.showWorldLyrics, 0, at + 21, () -> draft.showWorldLyrics = !draft.showWorldLyrics);
                half(msg("world_effect", msg("effect." + draft.worldLyricEffect)), 1, at + 21,
                        () -> draft.worldLyricEffect = DisplayConfig.LyricEffect.parse(draft.worldLyricEffect).next().name());
                adjust("world_distance", draft.worldLyricDistance, 0, at + 42,
                        amount -> draft.worldLyricDistance = Math.clamp(draft.worldLyricDistance + 2 * amount, 20, 60));
                adjust("world_scale", draft.worldLyricScale, 1, at + 42,
                        amount -> draft.worldLyricScale = Math.clamp(draft.worldLyricScale + 10 * amount, 50, 160));
                half(msg("color.world_mode", msg("color." + draft.worldLyricColorMode)), 0, at + 63,
                        () -> draft.worldLyricColorMode = switch (draft.worldLyricColorMode) {
                            case "FOLLOW" -> "FIXED";
                            case "FIXED" -> "COVER";
                            default -> "FOLLOW";
                        });
                paint("color.world", draft.worldLyric(GeneratedMod.PLAYER.playing()), 1, 2, at + 63, rgb -> {
                    draft.worldLyricColor = DisplayConfig.hex(rgb);
                    draft.worldLyricColorMode = "FIXED";
                });
                toggle("worldLyricMotion", draft.worldLyricMotion, 0, at + 84, () -> draft.worldLyricMotion = !draft.worldLyricMotion);
                toggle("worldLyricTyping", draft.worldLyricTyping, 1, at + 84, () -> draft.worldLyricTyping = !draft.worldLyricTyping);
            }
            default -> throw new IllegalStateException();
        }
        segment(msg("pref_page.player"), 0, 4, at + 105, () -> page = 0).active = page != 0;
        segment(msg("pref_page.mini"), 1, 4, at + 105, () -> page = 1).active = page != 1;
        segment(msg("pref_page.lyrics"), 2, 4, at + 105, () -> page = 2).active = page != 2;
        segment(msg("pref_page.world"), 3, 4, at + 105, () -> page = 3).active = page != 3;
        segment(msg("reload_config"), 0, 3, at + 138, () -> {
            boolean displayOk = DisplayConfig.reload();
            boolean structuresOk = StructureMusic.reload();
            if (displayOk) draft = DisplayConfig.current.copy();
            status = msg(displayOk && structuresOk ? "config_loaded" : "config_read_error");
        });
        segment(msg("cancel"), 1, 3, at + 138, this::onClose);
        segment(msg("save_config"), 2, 3, at + 138, () -> {
            if (DisplayConfig.save(draft)) { MusicHud.miniHidden = false; onClose(); }
            else status = msg("config_write_error");
        });
    }

    void layoutSaved() { status = msg("layout.saved"); }
    private void layout(PlayerLayout.Panel panel) { minecraft.setScreen(new LayoutEditorScreen(this, draft, panel)); }
    private void paint(String key, int current, int index, int columns, int at, java.util.function.IntConsumer change) {
        segment(msg(key), index, columns, at, () -> minecraft.setScreen(new ColorPickerScreen(this, msg(key), current, rgb -> {
            change.accept(rgb);
            return true;
        }, null)));
    }

    private static int offset(int value, int amount) { return (int) Math.clamp((long) value + amount, -2000, 2000); }
    private static String cycle(String key) {
        var values = DisplayConfig.Anchor.values();
        var now = DisplayConfig.Anchor.parse(key, DisplayConfig.Anchor.CENTER);
        return values[(now.ordinal() + 1) % values.length].name();
    }
    private static Component anchorName(String key) { return msg("anchor." + key); }
    private void toggle(String key, boolean value, int index, int y, Runnable callback) {
        half(msg("pref." + key, msg(value ? "on" : "off")), index, y, callback);
    }
    private void half(Component caption, int i, int y, Runnable r) { segment(caption, i, 2, y, r); }
    private Button segment(Component caption, int i, int n, int y, Runnable r) {
        int space = span - 12, left = x + 6 + i * space / n;
        return button(caption, left, y, (i + 1) * space / n - i * space / n - 3, r);
    }
    private void adjust(String label, int value, int i, int y, java.util.function.IntConsumer change) {
        int space = (span - 12) / 2, left = x + 6 + i * space;
        button(Component.literal("−"), left, y, 20, () -> change.accept(-1));
        button(msg(label, value), left + 22, y, space - 47, () -> {}).active = false;
        button(Component.literal("+"), left + space - 23, y, 20, () -> change.accept(1));
    }
    private Button button(Component caption, int x, int y, int w, Runnable r) {
        String shortText = MusicScreen.clip(font, caption.getString(), w - 5);
        var button = addRenderableWidget(Button.builder(Component.literal(shortText), ignored -> {
            r.run();
            if (minecraft.screen == this) rebuildWidgets();
        }).bounds(x, y, w, 18).build());
        if (!shortText.equals(caption.getString())) button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(caption));
        return button;
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xee1e1715, 0xf00d0a09);
        MusicScreen.bevel(g, x, top, span, 184, draft.panel(), DisplayConfig.blend(draft.panel(), 0xffffffff, 0.29), 0xff120c0a);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.centeredText(font, getTitle(), width / 2, top + 8, draft.accent());
        g.centeredText(font, MusicScreen.clip(font, (status == null ? msg("config_hint") : status).getString(), span - 12),
                width / 2, top + 149, 0xffe9d5bb);
        super.extractRenderState(g, mx, my, partial);
    }
    @Override public boolean isPauseScreen() { return parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
