package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static cn.blockforge.generated.fabricfabricmp4mcfab.ClientMusicShare.msg;
import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicNet.*;

final class MusicShareScreen extends Screen {
    private final Screen parent;
    private final MusicLibrary.Track local;
    private MusicNet.Track sending;
    private UUID selected;
    private int x, y, w, h, revision, first, peoplePage, shownPage = -1;
    private boolean dirty;

    MusicShareScreen(Screen parent, MusicLibrary.Track local) {
        super(msg(local == null ? "tab" : "upload")); this.parent = parent; this.local = local;
    }

    @Override protected void init() {
        dirty = false;
        revision = ClientMusicShare.revision;
        w = Math.min(470, width - 12); h = Math.min(340, height - 10);
        x = (width - w) / 2; y = (height - h) / 2;
        group(MusicScreen.msg("done"), 2, 3, 7, this::onClose);
        if (sending != null) initPeople();
        else if (local != null) initUpload();
        else initLibrary();
    }

    private void initLibrary() {
        group(pref("receive_share", SHARES), 0, 2, 27, () -> ClientMusicShare.toggle(minecraft, SHARES));
        group(pref("receive_listen", LISTENS), 1, 2, 27, () -> ClientMusicShare.toggle(minecraft, LISTENS));
        var incoming = ClientMusicShare.pending;
        if (incoming != null) {
            group(msg(incoming.mode() == LISTEN ? "join_listen" : "save_share"), 0, 2, 57, () -> ClientMusicShare.answer(true)).active = !ClientMusicShare.busy();
            group(msg("decline"), 1, 2, 57, () -> ClientMusicShare.answer(false));
        }
        int top = incoming == null ? 60 : 79;
        int room = Math.max(1, (h - 71 - top) / 17);
        var rows = ClientMusicShare.rows;
        if (shownPage != ClientMusicShare.page) { first = 0; shownPage = ClientMusicShare.page; }
        first = Math.clamp(first, 0, Math.max(0, rows.size() - room));
        for (int n = 0; n < room && n + first < rows.size(); n++) {
            var row = rows.get(n + first);
            Track track = row.track();
            Component label = Component.literal((track.id().equals(selected) ? "› " : "♪ ") + track.title() + "  ·  "
                    + MusicScreen.duration(track.ms() / 1000.0) + "  ·  " + msg(row.published() ? "public_label" : "private_label").getString());
            group(label, 0, 1, top + n * 17, () -> {
                selected = track.id(); ClientMusicShare.selected = track; dirty = true;
            });
        }
        var row = rows.stream().filter(r -> r.track().id().equals(selected)).findFirst().orElse(null);
        group(msg("play"), 0, 3, h - 62, () -> ClientMusicShare.get(row.track())).active = row != null && !ClientMusicShare.busy();
        group(msg("send"), 1, 3, h - 62, () -> showPeople(row.track())).active = row != null && ClientMusicShare.has(SHARES) && !ClientMusicShare.busy();
        group(msg("remove"), 2, 3, h - 62, () -> confirmRemove(row.track())).active = row != null && row.owned();
        group(MusicScreen.msg("prev_page"), 0, 3, h - 42, () -> {
            if (first > 0) { first = Math.max(0, first - room); dirty = true; }
            else ClientMusicShare.page(ClientMusicShare.page - 1);
        }).active = first > 0 || ClientMusicShare.page > 0;
        group(msg("refresh"), 1, 3, h - 42, () -> ClientMusicShare.page(ClientMusicShare.page)).active = ClientMusicShare.has(ENABLED);
        group(MusicScreen.msg("next_page"), 2, 3, h - 42, () -> {
            if (first + room < rows.size()) { first = Math.min(rows.size() - room, first + room); dirty = true; }
            else ClientMusicShare.page(ClientMusicShare.page + 1);
        }).active = first + room < rows.size() || ClientMusicShare.count > (ClientMusicShare.page + 1) * PAGE;
    }

    private void initUpload() {
        boolean enabled = ClientMusicShare.uploadable(local);
        group(msg("upload_public"), 0, 2, 62, () -> confirmUpload(true)).active = enabled && ClientMusicShare.has(LIBRARY_ON);
        group(msg("upload_private"), 1, 2, 62, () -> confirmUpload(false)).active = enabled && (ClientMusicShare.has(SHARES) || ClientMusicShare.has(LISTENS));
        var alias = ClientMusicShare.alias(local);
        group(msg("send_uploaded"), 0, 1, 86, () -> showPeople(alias)).active = alias != null && ClientMusicShare.has(SHARES) && !ClientMusicShare.busy();
    }

    private void confirmUpload(boolean published) {
        minecraft.setScreen(new ConfirmScreen(ok -> {
            minecraft.setScreen(this);
            if (ok) ClientMusicShare.upload(minecraft, local, published);
        }, msg("upload"), msg(published ? "confirm_public" : "confirm_private", local.title())));
    }
    private void confirmRemove(Track track) {
        minecraft.setScreen(new ConfirmScreen(ok -> {
            minecraft.setScreen(this);
            if (ok) { selected = null; ClientMusicShare.remove(track); }
        }, msg("remove"), msg("confirm_remove", track.title())));
    }
    private record Person(UUID id, String name) {}
    private List<Person> people() {
        var handler = minecraft.getConnection();
        if (handler == null || minecraft.player == null) return List.of();
        UUID self = minecraft.player.getUUID();
        return handler.getOnlinePlayers().stream().map(p -> p.getProfile())
                .filter(p -> !self.equals(p.id())).map(p -> new Person(p.id(), p.name()))
                .sorted(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }
    private void showPeople(Track track) { sending = track; peoplePage = 0; dirty = true; }
    private void initPeople() {
        group(msg("back"), 0, 3, 7, () -> { sending = null; dirty = true; });
        var players = people();
        int room = Math.max(1, (h - 83) / 18);
        peoplePage = Math.clamp(peoplePage, 0, Math.max(0, (players.size() - 1) / room));
        for (int i = 0; i < room && peoplePage * room + i < players.size(); i++) {
            var person = players.get(peoplePage * room + i);
            group(Component.literal(person.name()), 0, 1, 35 + i * 18, () -> {
                ClientMusicShare.offer(minecraft, sending, person.id(), SHARE);
                sending = null; dirty = true;
            });
        }
        group(MusicScreen.msg("prev_page"), 0, 3, h - 42, () -> { peoplePage--; dirty = true; }).active = peoplePage > 0;
        group(msg("refresh"), 1, 3, h - 42, () -> dirty = true);
        group(MusicScreen.msg("next_page"), 2, 3, h - 42, () -> { peoplePage++; dirty = true; }).active = (peoplePage + 1) * room < players.size();
    }

    private Component pref(String key, int which) { return msg(key, MusicScreen.msg(ClientMusicShare.pref(which) ? "on" : "off")); }
    private Button group(Component text, int col, int cols, int top, Runnable run) {
        int space = w - 18, left = x + 9 + space * col / cols;
        int wide = x + 9 + space * (col + 1) / cols - left - (col == cols - 1 ? 0 : 3);
        var label = MusicScreen.clip(font, text.getString(), wide - 6);
        var b = addRenderableWidget(Button.builder(Component.literal(label), ignored -> {
            if (!dirty && revision == ClientMusicShare.revision) run.run();
        }).bounds(left, y + top, wide, 16).build());
        if (!label.equals(text.getString())) b.setTooltip(Tooltip.create(text));
        return b;
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, 0xdc181313, 0xf50d0a0a);
        MusicScreen.bevel(g, x, y, w, h, 0xff342929, 0xff91775f, 0xff170f0e);
        g.fillGradient(x + 3, y + 3, x + w - 3, y + 24, 0xff654638, 0xff3c2a26);
        g.fill(x + 4, y + 24, x + w - 4, y + 25, DisplayConfig.current.accent());
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (sending == null) line(g, getTitle(), 11, w * 2 / 3 - 25, true);
        if (sending != null) {
            if (people().isEmpty()) line(g, msg("no_players"), 38, w - 20, false);
        } else if (local != null) {
            line(g, Component.literal(local.title()), 32, w - 20, true);
            line(g, msg("limits", ClientMusicShare.maxBytes / ServerMusicConfig.MIB, ClientMusicShare.maxSeconds), 47, w - 20, false);
        } else {
            var invite = ClientMusicShare.pending;
            if (invite != null) line(g, msg(invite.mode() == LISTEN ? "listen_question" : "share_question", invite.sender(), invite.track().title()), 46, w - 20, true);
            else line(g, msg("listen_hint"), 47, w - 20, false);
        }
        line(g, ClientMusicShare.status, h - 19, w - 20, true);
        if (font.width(ClientMusicShare.status) > w - 20 && mx >= x + 10 && mx < x + w && my >= y + h - 20 && my < y + h)
            g.setTooltipForNextFrame(ClientMusicShare.status, mx, my);
        super.extractRenderState(g, mx, my, partial);
    }
    private void line(GuiGraphicsExtractor g, Component text, int top, int max, boolean accent) {
        g.text(font, MusicScreen.clip(font, text.getString(), max), x + 10, y + top, accent ? DisplayConfig.current.accent() : 0xffcec0ae);
    }
    @Override public void tick() { if (dirty || revision != ClientMusicShare.revision) rebuildWidgets(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
