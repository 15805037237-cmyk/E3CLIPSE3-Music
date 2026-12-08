package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;

final class MusicScreen extends Screen {
    private static final MusicLibrary LIB = GeneratedMod.LIBRARY;
    private static final MusicPlayer PLAYER = GeneratedMod.PLAYER;
    private static final int INK = 0xfff6ebdc, MUTED = 0xffcec0ae, DEPTH = 0xff191616;
    private static final int ROW = 19;
    private final Screen parent;
    private final AlbumTextures circle = new AlbumTextures("disc", true);
    private final Map<String, AlbumTextures> jackets = new HashMap<>();
    private final List<MusicLibrary.Track> visible = new ArrayList<>();
    private boolean library;
    private String scene, adding;
    private final TrackSelection selected = new TrackSelection();
    private int offset, total, rowCount, lyricScroll;
    private int x, y, w, h, bar, body, deckX, deckW, rightX, rightW;
    private long revision;
    private int shareRevision;
    private boolean dirty;
    private int successSerial = GeneratedMod.successSerial;
    private long noteStart;
    private Button pause;
    private Object dragTrack;
    private double dragSeconds;

    MusicScreen(Screen parent) { super(msg("title")); this.parent = parent; }

    @Override protected void init() {
        dirty = false;
        revision = LIB.revision;
        shareRevision = ClientMusicShare.revision;
        var config = DisplayConfig.current;
        var bounds = PlayerLayout.Panel.MAIN.layout(config, width, height);
        w = bounds.w(); h = bounds.h(); x = bounds.x(); y = bounds.y();
        body = y + 48;
        bar = y + h - 50;
        deckW = config.showVinyl ? Math.min(w * 43 / 100, 218) : 0;
        boolean right = "RIGHT".equals(config.turntableSide);
        deckX = right ? x + w - 9 - deckW : x + 9;
        rightX = x + 9 + (right || deckW == 0 ? 0 : deckW + 8);
        rightW = w - 18 - (deckW == 0 ? 0 : deckW + 8);
        button(msg("settings"), x + w - 114, y + 7, 60, 17, () -> minecraft.setScreen(new DisplaySettingsScreen(this)));
        button(msg("done"), x + w - 51, y + 7, 43, 17, this::onClose);
        group(msg("player_tab"), 0, 3, y + 27, () -> { library = false; dirty = true; }).active = library;
        group(msg("library"), 1, 3, y + 27, () -> { library = true; dirty = true; }).active = !library;
        group(ClientMusicShare.msg(ClientMusicShare.pending == null ? "tab" : "tab_pending"), 2, 3, y + 27,
                () -> minecraft.setScreen(new MusicShareScreen(this, null)));
        visible.clear();
        if (library) initLibrary();
        else clearJackets();
        var data = LIB.data;
        group(state("replace", data.replace), 0, 3, bar + 10, () -> edit(() -> data.replace = !data.replace)).setTooltip(Tooltip.create(msg("replace_tip")));
        group(state("shuffle", data.shuffle), 1, 3, bar + 10, () -> edit(() -> data.shuffle = !data.shuffle)).setTooltip(Tooltip.create(msg("shuffle_tip")));
        group(state("repeat", data.repeat), 2, 3, bar + 10, () -> edit(() -> data.repeat = !data.repeat)).setTooltip(Tooltip.create(msg("repeat_tip")));
        group(msg("previous"), 0, 3, bar + 29, PLAYER::previous).active = data.replace;
        pause = group(pauseLabel(), 1, 3, bar + 29, PLAYER::togglePause);
        pause.active = data.replace;
        group(msg("skip"), 2, 3, bar + 29, PLAYER::next).active = data.replace;
    }

    private Component pauseLabel() { return msg(PLAYER.playing() == null ? "start_play" : PLAYER.paused() ? "resume" : "pause"); }

    private void initLibrary() {
        group(msg("all_tracks"), 0, 6, body, () -> openList(null, null)).active = scene != null || adding != null;
        for (var value : MusicLibrary.Scene.values()) {
            String key = MusicScenes.legacy(value);
            group(Component.translatable(value.key()), value.ordinal() + 1, 6, body, () -> openList(key, null)).active = !key.equals(scene);
        }
        group(msg("rules.title"), 5, 6, body, () -> minecraft.setScreen(new MusicRulesScreen(this)));
        List<String> assigned = scene == null ? List.of() : MusicScenes.playlist(LIB, scene);
        List<MusicLibrary.Track> tracks = scene == null ? LIB.data.tracks : assigned.stream().map(LIB::track).filter(t -> t != null).toList();
        total = tracks.size();
        boolean compact = h < 185;
        int controls = bar - (compact ? 22 : 42);
        rowCount = Math.max(0, (controls - body - (compact ? 18 : 20)) / (compact ? 16 : ROW));
        offset = Math.clamp(offset, 0, Math.max(0, total - rowCount));
        selected.retain(tracks.stream().map(MusicLibrary.Track::id).collect(java.util.stream.Collectors.toSet()));
        var needed = new HashSet<String>();
        for (int i = 0; i < rowCount && offset + i < total; i++) {
            var track = tracks.get(offset + i);
            needed.add(track.id());
            visible.add(track);
            String badge = track.enabled() ? "" : " · " + msg("off").getString();
            var name = (selected.contains(track.id()) ? "✓ " : "") + track.title();
            int index = offset + i;
            var row = button(Component.literal(clip(font, name, w - 107) + "  " + duration(track.seconds()) + badge),
                    x + 28, trackY(i), w - 57, compact ? 15 : 17, () -> select(tracks, index));
            row.setTooltip(Tooltip.create(Component.literal(track.title() + " · " + duration(track.seconds())).append("\n").append(msg("range_tip"))));
            var copyId = button(Component.literal("ID"), x + w - 27, trackY(i), 18, compact ? 15 : 17,
                    () -> minecraft.keyboardHandler.setClipboard(track.id()));
            copyId.setTooltip(Tooltip.create(msg("copy_track_id", track.id())));
        }
        jackets.entrySet().removeIf(entry -> {
            if (needed.contains(entry.getKey())) return false;
            entry.getValue().clear(minecraft);
            return true;
        });
        var chosen = tracks.stream().filter(t -> selected.contains(t.id())).toList();
        var track = chosen.size() == 1 ? chosen.getFirst() : null;
        if (scene != null) {
            int index = track == null ? -1 : assigned.indexOf(track.id());
            group(msg("add_tracks"), 0, 6, controls, () -> openList(null, scene));
            group(msg("remove_from"), 1, 6, controls, () -> edit(() -> assigned.removeIf(selected::contains))).active = !chosen.isEmpty();
            group(msg("up"), 2, 6, controls, () -> swap(assigned, index, index - 1)).active = index > 0;
            group(msg("down"), 3, 6, controls, () -> swap(assigned, index, index + 1)).active = index >= 0 && index + 1 < assigned.size();
            addPlay(track, 4, 6, controls);
            group(state("scene_shuffle", MusicScenes.shuffled(LIB, scene)), 5, 6, controls,
                    () -> edit(() -> MusicScenes.toggleShuffle(LIB, scene))).setTooltip(Tooltip.create(msg("scene_shuffle_tip")));
        } else if (adding != null) {
            var target = new HashSet<>(MusicScenes.playlist(LIB, adding));
            var additions = chosen.stream().map(MusicLibrary.Track::id).filter(id -> !target.contains(id)).toList();
            group(msg("back_list"), 0, 2, controls, () -> openList(adding, null));
            group(msg(!chosen.isEmpty() && additions.isEmpty() ? "already_added" : "add_selected"), 1, 2, controls,
                    () -> edit(() -> MusicScenes.editPlaylist(LIB, adding).addAll(additions))).active = !additions.isEmpty();
        } else {
            int columns = ClientMusicShare.has(MusicNet.ENABLED) ? 5 : 4;
            boolean enable = chosen.stream().anyMatch(t -> !t.enabled());
            addPlay(track, 0, columns, controls);
            group(msg(enable || chosen.isEmpty() ? "enable" : "disable"), 1, columns, controls, () -> edit(() ->
                    LIB.data.tracks.replaceAll(t -> selected.contains(t.id()) ? t.withEnabled(enable) : t))).active = !chosen.isEmpty();
            group(msg("delete"), 2, columns, controls, () -> confirmDelete(chosen)).active = !chosen.isEmpty();
            group(msg("track_display"), 3, columns, controls, () -> minecraft.setScreen(new TrackDisplayScreen(this, track))).active = track != null;
            if (columns == 5) group(ClientMusicShare.msg("upload"), 4, columns, controls,
                    () -> minecraft.setScreen(new MusicShareScreen(this, track))).active = track != null;
        }
        if (!compact) {
            group(msg("prev_page"), 0, 2, bar - 21, () -> scroll(-rowCount)).active = offset > 0;
            group(msg("next_page"), 1, 2, bar - 21, () -> scroll(rowCount)).active = rowCount > 0 && offset + rowCount < total;
        }
    }

    private int trackY(int index) { return h < 185 ? body + 18 + index * 16 : body + 20 + index * ROW; }

    private void addPlay(MusicLibrary.Track track, int index, int count, int at) {
        group(msg("play_selected"), index, count, at, () -> { PLAYER.play(track); library = false; dirty = true; })
                .active = track != null && track.enabled() && LIB.data.replace;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, 0xdc181313, 0xf50d0a0a);
        panel(g, x, y, w, h, DisplayConfig.current);
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, DisplayConfig config) {
        int color = config.panel(), bar = y + h - 50;
        bevel(g, x, y, w, h, color, DisplayConfig.blend(color, 0xffffffff, 0.29), DisplayConfig.blend(color, 0xff000000, 0.57));
        g.fillGradient(x + 3, y + 3, x + w - 3, y + 26, DisplayConfig.blend(color, config.accent(), 0.23), color);
        g.fill(x + 4, y + 25, x + w - 4, y + 26, config.accent());
        bevel(g, x + 5, bar - 1, w - 10, y + h - bar - 3, DisplayConfig.blend(color, 0xff000000, 0.25),
                DisplayConfig.blend(color, config.accent(), 0.32), DisplayConfig.blend(color, 0xff000000, 0.68));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        var config = DisplayConfig.current;
        AlbumTextures.sprite(g, AlbumTextures.VINYL, x + 8, y + 6, 18, 64);
        boolean showStatus = library && (GeneratedMod.progress != null || LIB.storageError != null || GeneratedMod.importStatus != null && scene == null && adding == null);
        String active = scene == null ? adding : scene;
        Component heading = showStatus ? status() : library && active != null ? MusicScenes.label(active) : getTitle();
        g.text(font, clip(font, heading.getString(), w - 146), x + 30, y + 12, config.accent());
        if (showStatus && mouseX >= x + 30 && mouseX < x + w - 114 && mouseY >= y + 6 && mouseY < y + 25)
            g.setTooltipForNextFrame(heading, mouseX, mouseY);
        var track = PLAYER.playing();
        if (library) extractLibrary(g, config);
        else extractPlayer(g, track, config);
        int start = x + 9, end = x + w - 9;
        g.fill(start, bar + 3, end, bar + 6, 0xff120f0e);
        if (track != null) {
            boolean dragging = dragTrack != null && dragTrack == PLAYER.seekTarget();
            double at = dragging ? dragSeconds : PLAYER.elapsed();
            int reach = start + (int) ((end - start) * at / track.seconds());
            if (reach > start) g.fill(start, bar + 3, reach, bar + 6, config.accent());
            g.fill(reach - 2, bar + 1, reach + 2, bar + 8, config.accent());
            if (dragging || overProgress(mouseX, mouseY)) {
                double preview = dragging ? at : hoverSeconds(mouseX, track);
                g.setTooltipForNextFrame(msg("seek_preview", duration(preview), duration(track.seconds())), mouseX, mouseY);
            }
        }
        Component status = status();
        if (mouseX >= start && mouseX <= end && mouseY >= bar - 11 && mouseY < bar - 1 && font.width(status) > w - 20 && !library)
            g.setTooltipForNextFrame(status, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, partial);
        float t = (System.nanoTime() - noteStart) / 1_300_000_000f;
        if (noteStart != 0 && t < 1 && config.showImportNotes) for (int i = 0; i < 8; i++) {
            int alpha = Math.max(5, (int) ((1 - t) * 255)) << 24;
            g.text(font, i % 2 == 0 ? "♪" : "♫", x + w / 2 + (int) ((i - 3.5) * 21 * t),
                    bar - 16 - (int) ((62 - 5 * (i % 3)) * t), alpha | (config.accent() & 0xffffff));
        }
    }

    private void extractPlayer(GuiGraphicsExtractor g, MusicLibrary.Track track, DisplayConfig config) {
        int base = body, contentEnd = bar - 13;
        if (deckW > 0) drawDeck(g, track, config, base, contentEnd);
        else circle.clear(minecraft);
        bevel(g, rightX, base, rightW, contentEnd - base, DEPTH, 0xff776353, 0xff110e0d);
        int textX = rightX + 8, textWidth = rightW - 16;
        Component title = track == null ? msg(PLAYER.yielding() ? "dango_playing" : "now_vanilla") : Component.literal(track.title());
        g.text(font, clip(font, title.getString(), textWidth), textX, base + 8, config.accent());
        int detail = base + 21;
        if (track != null) {
            if (track.artist() != null && !track.artist().isBlank()) {
                line(g, msg("artist_line", track.artist()), textX, detail, textWidth, MUTED);
                detail += 11;
            }
            if (track.album() != null && !track.album().isBlank() && detail + 20 < contentEnd) {
                line(g, msg("album_line", track.album()), textX, detail, textWidth, MUTED);
                detail += 11;
            }
            if (detail + 11 < contentEnd) line(g, Component.literal(duration(PLAYER.elapsed()) + " / " + duration(track.seconds())), textX, detail, textWidth, MUTED);
        } else if (detail + 10 < contentEnd) line(g, msg("player_idle"), textX, detail, textWidth, MUTED);
        int start = detail + 15;
        if (config.showLyrics && track != null && !config.instrumental(track) && !PLAYER.paused() && PLAYER.hasStarted()
                && PLAYER.lyrics().size() > 0 && contentEnd - start >= 15) drawLyrics(g, config, track, start, contentEnd);
        g.text(font, clip(font, status().getString(), w - 20), x + 10, bar - 11, MUTED);
    }

    private void drawDeck(GuiGraphicsExtractor g, MusicLibrary.Track track, DisplayConfig config, int top, int bottom) {
        int deckH = bottom - top;
        bevel(g, deckX, top, deckW, deckH, 0xff51362b, 0xffb18b60, 0xff211613);
        for (int line = top + 5; line < bottom - 2; line += 9)
            g.fill(deckX + 2, line, deckX + deckW - 2, line + 1, 0xff473026);
        int size = Math.max(14, Math.min(deckW - 18, deckH - 18));
        int cx = deckX + deckW / 2, cy = top + deckH / 2;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        if (config.spinVinyl && track != null) pose.rotate((float) (PLAYER.elapsed() * Math.PI * 2 / 8 % (Math.PI * 2)));
        AlbumTextures.sprite(g, AlbumTextures.VINYL, -size / 2, -size / 2, size, 64);
        int label = Math.max(6, size * 50 / 100);
        label -= label % 2;
        circle.draw(g, minecraft, track, config.showAlbumArt, -label / 2, -label / 2, label);
        g.fill(-1, -1, 1, 1, 0xff37302b);
        pose.popMatrix();
        int pivotX = deckX + deckW - 12, pivotY = top + 11;
        g.fill(pivotX - 5, pivotY - 5, pivotX + 5, pivotY + 5, 0xff211b18);
        g.fill(pivotX - 3, pivotY - 3, pivotX + 3, pivotY + 3, 0xffbaad99);
        pose.pushMatrix();
        pose.translate(pivotX, pivotY);
        pose.rotate(track != null && !PLAYER.paused() ? 0.59f : 0.10f);
        int arm = Math.max(7, Math.min(deckH - 16, size * 39 / 100));
        g.fill(-1, 1, 3, arm, 0xffd8cabb);
        g.fill(1, 1, 3, arm, 0xff87796c);
        g.fill(-3, arm - 3, 4, arm + 3, 0xff302824);
        g.fill(-2, arm - 2, 3, arm, config.accent());
        pose.popMatrix();
        g.fill(deckX + 5, bottom - 8, deckX + 8, bottom - 5, track == null || PLAYER.paused() ? 0xff8e7a60 : config.accent());
    }

    private void drawLyrics(GuiGraphicsExtractor g, DisplayConfig config, MusicLibrary.Track track, int start, int end) {
        int room = end - start - 2;
        int max = room / 13;
        var lyrics = PLAYER.lyrics();
        var frame = lyrics.timed() ? lyrics.frame(PLAYER.elapsed(), config.lyricOffsetMs) : null;
        if (max == 0 || lyrics.timed() && frame == null) return;
        int current = frame == null ? -1 : frame.index();
        if (config.lyricBackground) g.fill(rightX + 3, start - 3, rightX + rightW - 3, end - 3, 0xff120f0f);
        int color = config.lyric(track);
        int first = lyrics.timed() ? Math.max(-1, current - max / 2) : Math.clamp(lyricScroll, 0, Math.max(0, lyrics.size() - max));
        for (int i = 0; i < max; i++) {
            int index = first + i;
            var text = lyrics.line(index);
            if (!text.isBlank()) g.centeredText(font, clip(font, text, rightW - 14), rightX + rightW / 2,
                    start + i * 13, index == current || !lyrics.timed() ? color : MUTED);
        }
    }

    private void extractLibrary(GuiGraphicsExtractor g, DisplayConfig config) {
        circle.clear(minecraft);
        int edge = h < 185 ? 15 : 17;
        for (int i = 0; i < visible.size(); i++) {
            var track = visible.get(i);
            int at = trackY(i);
            bevel(g, x + 9, at, edge, edge, DEPTH, 0xff171010, selected.contains(track.id()) ? config.accent() : 0xff826854);
            AlbumTextures.sprite(g, AlbumTextures.VINYL, x + 10, at + 1, edge - 2, 64);
            if (config.showAlbumArt && track.artwork()) jackets.computeIfAbsent(track.id(), id -> new AlbumTextures("row/" + id, false))
                    .draw(g, minecraft, track, true, x + 10, at + 1, edge - 2);
        }
        if (total == 0 && bar - 41 - body >= 29) g.centeredText(font, clip(font,
                (scene == null ? status() : msg("empty_list")).getString(), w - 20), x + w / 2, body + 22, MUTED);
    }

    private Component status() {
        var progress = GeneratedMod.progress;
        return LIB.storageError != null ? Component.translatable(LIB.storageError)
                : progress != null ? progress.total() == 0 ? msg("scanning") : msg("importing", progress.current(), progress.total())
                : GeneratedMod.importStatus != null ? GeneratedMod.importStatus
                : adding != null && library ? msg("select_for", MusicScenes.label(adding)) : msg("drop_hint");
    }

    @Override public void tick() {
        if (successSerial != GeneratedMod.successSerial) { successSerial = GeneratedMod.successSerial; noteStart = System.nanoTime(); }
        if (dirty || LIB.revision != revision || ClientMusicShare.revision != shareRevision) rebuildWidgets();
        if (pause != null) {
            pause.setMessage(pauseLabel());
            pause.active = LIB.data.replace || PLAYER.playing() != null;
        }
    }

    private boolean overProgress(double mx, double my) {
        return mx >= x + 9 && mx <= x + w - 9 && my >= bar && my < bar + 9;
    }
    private double hoverSeconds(double mx, MusicLibrary.Track track) {
        return Math.clamp((mx - x - 9) / Math.max(1, w - 18), 0, 1) * track.seconds();
    }
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        var track = PLAYER.playing();
        if (event.button() == 0 && track != null && overProgress(event.x(), event.y())) {
            dragTrack = PLAYER.seekTarget();
            dragSeconds = hoverSeconds(event.x(), track);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0 && dragTrack != null) {
            if (dragTrack == PLAYER.seekTarget()) dragSeconds = hoverSeconds(event.x(), PLAYER.playing());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (event.button() == 0 && dragTrack != null) {
            if (dragTrack == PLAYER.seekTarget()) PLAYER.seek(dragTrack, hoverSeconds(event.x(), PLAYER.playing()));
            dragTrack = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (my >= body && my < bar - 12 && mx >= x && mx < x + w && vertical != 0) {
            if (library && rowCount > 0 && total > rowCount) { scroll(vertical > 0 ? -1 : 1); return true; }
            if (!library && mx >= rightX && mx < rightX + rightW && !PLAYER.lyrics().timed() && PLAYER.lyrics().size() > 0) {
                lyricScroll = Math.clamp(lyricScroll + (vertical > 0 ? -1 : 1), 0, PLAYER.lyrics().size() - 1);
                return true;
            }
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override public void onFilesDrop(List<Path> paths) { GeneratedMod.importFiles(minecraft, paths); }
    @Override public boolean isPauseScreen() { return parent != null && parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void removed() { circle.clear(minecraft); clearJackets(); }
    private void clearJackets() {
        jackets.values().forEach(texture -> texture.clear(minecraft));
        jackets.clear();
    }

    void openRule(String key) { library = true; openList(key, null); }
    private void openList(String next, String target) {
        scene = next; adding = target; selected.clear(); offset = 0; dirty = true;
    }
    private void select(List<MusicLibrary.Track> tracks, int index) {
        selected.click(tracks, MusicLibrary.Track::id, index, minecraft.hasShiftDown(), minecraft.hasControlDown());
        dirty = true;
    }
    private void confirmDelete(List<MusicLibrary.Track> tracks) {
        var ids = tracks.stream().map(MusicLibrary.Track::id).collect(java.util.stream.Collectors.toSet());
        var warning = tracks.size() == 1 ? msg("delete_confirm", tracks.getFirst().title()) : msg("delete_many", tracks.size());
        minecraft.setScreen(new ConfirmScreen(ok -> {
            if (ok && LIB.change(() -> {
                LIB.data.tracks.removeIf(t -> ids.contains(t.id()));
                LIB.data.playlists.values().forEach(list -> list.removeIf(ids::contains));
                LIB.data.worldPlaylists.values().forEach(list -> list.removeIf(ids::contains));
            })) tracks.forEach(PLAYER::deleteLater);
            minecraft.setScreen(this);
        }, msg("delete"), warning));
    }
    private void swap(List<String> tracks, int from, int to) {
        edit(() -> Collections.swap(tracks, from, to));
        if (to < offset) scroll(to - offset);
        else if (to >= offset + rowCount) scroll(to - offset - rowCount + 1);
    }
    private void scroll(int delta) { offset = Math.clamp(offset + delta, 0, Math.max(0, total - rowCount)); dirty = true; }
    private void edit(Runnable change) { LIB.change(change); dirty = true; }
    private Button group(Component label, int index, int count, int at, Runnable action) {
        int start = x + 9, space = w - 18;
        int left = start + space * index / count;
        int wide = start + space * (index + 1) / count - left - (index + 1 == count ? 0 : 3);
        return button(label, left, at, wide, 17, action);
    }
    private Button button(Component text, int left, int top, int wide, int high, Runnable action) {
        String label = clip(font, text.getString(), wide - 6);
        var button = addRenderableWidget(Button.builder(Component.literal(label), ignored -> {
            if (!dirty && revision == LIB.revision) action.run();
        }).bounds(left, top, wide, high).build());
        if (!label.equals(text.getString())) button.setTooltip(Tooltip.create(text));
        return button;
    }
    static void bevel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int light, int dark) {
        if (w < 2 || h < 2) return;
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w - 1, y + 1, light);
        g.fill(x, y + 1, x + 1, y + h - 1, light);
        g.fill(x + 1, y + h - 1, x + w, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h - 1, dark);
    }
    private void line(GuiGraphicsExtractor g, Component text, int x, int y, int w, int color) { g.text(font, clip(font, text.getString(), w), x, y, color); }
    static String clip(Font font, String text, int pixels) {
        if (pixels < font.width("…")) return "";
        return font.width(text) <= pixels ? text : font.plainSubstrByWidth(text, pixels - font.width("…")) + "…";
    }
    static String duration(double seconds) {
        long s = (long) seconds;
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }
    static Component msg(String key, Object... args) { return Component.translatable("custommusic." + key, args); }
    private static Component state(String key, boolean on) { return msg(key, msg(on ? "on" : "off")); }
}
