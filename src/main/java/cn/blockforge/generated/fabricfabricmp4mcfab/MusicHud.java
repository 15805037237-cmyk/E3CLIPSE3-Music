package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class MusicHud {
    private static final AlbumTextures COVER = new AlbumTextures("mini", false);
    static boolean miniHidden;

    static void drawMini(GuiGraphicsExtractor g, Minecraft client, DisplayConfig config, PlayerLayout bounds,
                         MusicLibrary.Track track, boolean preview) {
        int x = bounds.x(), y = bounds.y(), w = bounds.w(), h = bounds.h();
        int color = config.panel();
        MusicScreen.bevel(g, x, y, w, h, color & 0xffffff | 0xe6000000,
                DisplayConfig.blend(color, 0xffffffff, 0.3), DisplayConfig.blend(color, 0xff000000, 0.6));
        int middle = y + (h - (config.showHudProgress ? 3 : 0)) / 2;
        int text = x + 5;
        if (config.showHudCover) {
            int side = Math.min(h - 8, Math.min(38, w / 4));
            int coverY = middle - side / 2;
            g.fill(x + 3, coverY, x + 3 + side, coverY + side, 0xff150f0e);
            AlbumTextures.sprite(g, AlbumTextures.VINYL, x + 3, coverY, side, 64);
            if (!preview) COVER.draw(g, client, track, config.showAlbumArt, x + 3, coverY, side);
            text = x + side + 7;
        } else if (!preview) COVER.clear(client);
        var player = GeneratedMod.PLAYER;
        String title = preview ? MusicScreen.msg("layout.sample").getString() : track.title();
        g.text(client.font, MusicScreen.clip(client.font, title, x + w - text - 20), text, middle - 4, 0xfff8ebde);
        g.text(client.font, !preview && player.paused() ? "Ⅱ" : "▶", x + w - 14, middle - 4, config.accent());
        if (config.showHudProgress) {
            int reach = (int) ((w - 8) * (preview ? 0.57 : Math.clamp(player.elapsed() / track.seconds(), 0, 1)));
            g.fill(x + 4, y + h - 5, x + w - 4, y + h - 3, 0xff100d0d);
            if (reach > 0) g.fill(x + 4, y + h - 5, x + 4 + reach, y + h - 3, config.accent());
        }
    }

    static void extract(GuiGraphicsExtractor g) {
        var client = Minecraft.getInstance();
        var player = GeneratedMod.PLAYER;
        var track = player.playing();
        if (client.level == null || client.screen != null || track == null) { COVER.clear(client); return; }
        var config = DisplayConfig.current;
        int screenW = g.guiWidth(), screenH = g.guiHeight();
        var lyrics = player.lyrics();
        boolean instrumental = config.instrumental(track);
        if (config.showHudTrack && !miniHidden && (config.showMiniWithoutTimedLyrics || !instrumental && lyrics.timed())) {
            var bounds = PlayerLayout.Panel.MINI.layout(config, screenW, screenH);
            if (bounds.w() >= 64) drawMini(g, client, config, bounds, track, false);
            else COVER.clear(client);
        } else COVER.clear(client);
        if (config.showHudLyrics && !instrumental && !player.paused() && player.hasStarted()) {
            var frame = lyrics.frame(player.elapsed(), config.lyricOffsetMs);
            if (frame == null) return;
            String line = frame.text();
            line = MusicScreen.clip(client.font, line, Math.min(460, screenW - 16));
            int w = client.font.width(line) + 8;
            var anchor = DisplayConfig.Anchor.parse(config.hudAnchor, DisplayConfig.Anchor.BOTTOM_CENTER);
            int x = anchor.x(screenW, w, 4, config.hudOffsetX), y = anchor.y(screenH, 15, 4, config.hudOffsetY);
            if (config.lyricBackground) g.fill(x, y, x + w, y + 15, 0xbb171313);
            g.centeredText(client.font, line, x + w / 2, y + 4, config.lyric(track));
        }
    }
}
