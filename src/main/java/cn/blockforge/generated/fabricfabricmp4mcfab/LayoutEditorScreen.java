package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicScreen.msg;

final class LayoutEditorScreen extends Screen {
    private final DisplaySettingsScreen parent;
    private final DisplayConfig target;
    private final DisplayConfig draft;
    private PlayerLayout.Panel panel;
    private PlayerLayout original;
    private DisplayConfig before;
    private static final int NONE = -1, MOVE = 4;
    private int drag = NONE;
    private boolean failed;
    private double left, top, scale, startX, startY;

    LayoutEditorScreen(DisplaySettingsScreen parent, DisplayConfig target, PlayerLayout.Panel panel) {
        super(msg("layout.title"));
        this.parent = parent;
        this.target = target;
        draft = target.copy();
        this.panel = panel;
    }

    @Override protected void init() {
        drag = NONE;
        scale = Math.min(Math.max(1, width - 24.0) / Math.max(1, width),
                Math.max(1, height - 70.0) / Math.max(1, height));
        left = (width - width * scale) / 2;
        top = 25;
        int x = (int) left, span = width - 2 * x;
        addButton("pref_page.player", x, span, 0, () -> select(PlayerLayout.Panel.MAIN)).active = panel != PlayerLayout.Panel.MAIN;
        addButton("pref_page.mini", x, span, 1, () -> select(PlayerLayout.Panel.MINI)).active = panel != PlayerLayout.Panel.MINI;
        addButton("cancel", x, span, 2, this::onClose);
        addButton("layout.apply", x, span, 3, this::apply);
    }

    private void select(PlayerLayout.Panel next) { panel = next; rebuildWidgets(); }
    private Button addButton(String key, int x, int span, int index, Runnable action) {
        int from = span * index / 4, to = span * (index + 1) / 4;
        return addRenderableWidget(Button.builder(Component.literal(MusicScreen.clip(font, msg(key).getString(), to - from - 8)), ignored -> action.run())
                .bounds(x + from, height - 23, to - from - 3, 18).build());
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xff241d19, 0xff110d0c);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.centeredText(font, getTitle(), width / 2, 8, draft.accent());
        var r = panel.layout(draft, width, height);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) left, (float) top);
        pose.scale((float) scale, (float) scale);
        g.fillGradient(0, 0, width, height, 0xff332c34, 0xff21212a);
        for (int x = 0; x < width; x += 24) g.fill(x, 0, x + 1, height, 0x33888595);
        for (int y = 0; y < height; y += 24) g.fill(0, y, width, y + 1, 0x33888595);
        if (panel == PlayerLayout.Panel.MAIN) drawMain(g, r);
        else MusicHud.drawMini(g, minecraft, draft, r, null, true);
        pose.popMatrix();
        int x = screenX(r.x()), y = screenY(r.y()), right = screenX(r.x() + r.w()), bottom = screenY(r.y() + r.h());
        int hover = hit(r, mx, my);
        int border = hover == MOVE || drag == MOVE ? draft.accent() : 0xddffffff;
        g.fill(x, y, right, y + 1, border);
        g.fill(x, bottom - 1, right, bottom, border);
        g.fill(x, y, x + 1, bottom, border);
        g.fill(right - 1, y, right, bottom, border);
        for (int i = 0; i < 4; i++) {
            int hx = (i & 1) == 0 ? x : right, hy = (i & 2) == 0 ? y : bottom;
            MusicScreen.bevel(g, hx - 3, hy - 3, 7, 7, i == hover || i == drag ? draft.accent() : 0xffded7cd, 0xffffffff, 0xff171219);
        }
        String hint = failed ? msg("config_write_error").getString() : msg("layout.hint", r.w(), r.h()).getString();
        g.centeredText(font, MusicScreen.clip(font, hint, width - 12), width / 2, height - 37, 0xffe0d3c1);
        super.extractRenderState(g, mx, my, partial);
    }

    private void drawMain(GuiGraphicsExtractor g, PlayerLayout r) {
        int x = r.x(), y = r.y(), right = x + r.w(), bottom = y + r.h();
        MusicScreen.panel(g, x, y, r.w(), r.h(), draft);
        g.text(font, getTitle(), x + 10, y + 11, draft.accent());
        int deck = draft.showVinyl ? Math.min(r.w() * 43 / 100, 218) : 0;
        boolean rightDeck = "RIGHT".equals(draft.turntableSide);
        if (deck > 0) {
            int deckX = rightDeck ? right - deck - 9 : x + 9;
            int side = Math.max(10, Math.min(deck - 18, r.h() - 125));
            AlbumTextures.sprite(g, AlbumTextures.VINYL, deckX + (deck - side) / 2, y + 48 + (r.h() - 111 - side) / 2, side, 64);
        }
        int textX = x + 14 + (rightDeck || deck == 0 ? 0 : deck + 8);
        int textW = Math.max(0, r.w() - deck - 32);
        g.text(font, MusicScreen.clip(font, msg("layout.sample").getString(), textW), textX, y + 56, draft.accent());
        if (draft.showLyrics && r.h() > 148) {
            var track = GeneratedMod.PLAYER.playing();
            int color = draft.lyric(track);
            g.text(font, MusicScreen.clip(font, msg("layout.lyric_sample").getString(), textW), textX, y + 75, color);
        }
        g.fill(x + 9, bottom - 47, right - 9, bottom - 44, 0xff120f0e);
        g.fill(x + 9, bottom - 47, x + r.w() / 2, bottom - 44, draft.accent());
        for (int i = 0; i < 3; i++) {
            int bx = x + 9 + (r.w() - 18) * i / 3;
            int bw = x + 9 + (r.w() - 18) * (i + 1) / 3 - bx - 3;
            MusicScreen.bevel(g, bx, bottom - 26, bw, 18, 0xff3a3330, 0xff7f7063, 0xff171413);
            g.centeredText(font, i == 0 ? "◀" : i == 1 ? "Ⅱ" : "▶", bx + bw / 2, bottom - 21, 0xffe9d5bb);
        }
    }

    private int screenX(int x) { return (int) Math.round(left + x * scale); }
    private int screenY(int y) { return (int) Math.round(top + y * scale); }
    private int hit(PlayerLayout r, double x, double y) {
        int best = -1;
        double distance = 37;
        for (int i = 0; i < 4; i++) {
            double dx = x - screenX(r.x() + ((i & 1) == 0 ? 0 : r.w()));
            double dy = y - screenY(r.y() + ((i & 2) == 0 ? 0 : r.h()));
            if (dx * dx + dy * dy < distance) { best = i; distance = dx * dx + dy * dy; }
        }
        if (best != NONE) return best;
        return x >= screenX(r.x()) && x < screenX(r.x() + r.w())
                && y >= screenY(r.y()) && y < screenY(r.y() + r.h()) ? MOVE : NONE;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            var bounds = panel.layout(draft, width, height);
            drag = hit(bounds, event.x(), event.y());
            if (drag != NONE) {
                original = bounds; before = draft.copy(); startX = event.x(); startY = event.y();
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0 && drag != NONE) { translateDrag(event); return true; }
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0 && drag != NONE) { translateDrag(event); drag = NONE; return true; }
        return super.mouseReleased(event);
    }
    private void translateDrag(MouseButtonEvent event) {
        int dx = (int) Math.round((event.x() - startX) / scale);
        int dy = (int) Math.round((event.y() - startY) / scale);
        if (drag == MOVE) panel.move(draft, before, original, dx, dy, width, height);
        else panel.resize(draft, before, original, drag, dx, dy, width, height);
    }
    private void apply() {
        var next = DisplayConfig.current.copy();
        for (var edited : PlayerLayout.Panel.values()) edited.copyGeometry(draft, next);
        if (!DisplayConfig.save(next)) { failed = true; return; }
        for (var edited : PlayerLayout.Panel.values()) edited.copyGeometry(next, target);
        parent.layoutSaved();
        onClose();
    }
    @Override public boolean isPauseScreen() { return parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
