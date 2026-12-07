package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicScreen.msg;

final class MusicRulesScreen extends Screen {
    private final MusicScreen parent;
    private int page, x, span, top, rows;
    private List<Identifier> dimensions = List.of();

    MusicRulesScreen(MusicScreen parent) { super(msg("rules.title")); this.parent = parent; }

    @Override protected void init() {
        span = Math.min(540, width - 12);
        x = (width - span) / 2;
        var ids = new TreeSet<Identifier>();
        ids.addAll(List.of(Level.OVERWORLD.identifier(), Level.NETHER.identifier(), Level.END.identifier()));
        if (minecraft.getConnection() != null) minecraft.getConnection().levels().forEach(key -> ids.add(key.identifier()));
        if (minecraft.level != null) ids.add(minecraft.level.dimension().identifier());
        GeneratedMod.LIBRARY.data.worldPlaylists.keySet().stream().map(MusicScenes::dimensionId).filter(id -> id != null).forEach(ids::add);
        dimensions = new ArrayList<>(ids);
        rows = Math.max(1, Math.min(8, (height - 84) / 21));
        top = Math.max(2, (height - (rows * 21 + 79)) / 2);
        page = Math.clamp(page, 0, (dimensions.size() - 1) / rows);
        button(msg("rules.boss"), x + 7, top + 34, span - 14, () -> minecraft.setScreen(new BossMusicScreen(this, parent)));
        int first = page * rows;
        int labelWidth = (span - 14) * 49 / 100;
        int buttonArea = span - 14 - labelWidth;
        for (int i = 0; i < rows && first + i < dimensions.size(); i++) {
            Identifier id = dimensions.get(first + i);
            for (var period : MusicScenes.Period.values()) {
                String key = MusicScenes.key(id, period);
                int column = period.ordinal();
                int left = x + 7 + labelWidth + buttonArea * column / 3;
                int count = MusicScenes.playlist(GeneratedMod.LIBRARY, key).size();
                button(msg("rules.count", MusicScenes.label(period), count), left, top + 55 + i * 21,
                        buttonArea * (column + 1) / 3 - buttonArea * column / 3 - 3, () -> open(key));
            }
        }
        int footer = top + 56 + rows * 21, w = (span - 14) / 3;
        button(msg("prev_page"), x + 7, footer, w - 3, () -> turnPage(-1)).active = page > 0;
        button(msg("done"), x + 7 + w, footer, w - 3, this::onClose);
        button(msg("next_page"), x + 7 + 2 * w, footer, w - 3, () -> turnPage(1)).active = first + rows < dimensions.size();
    }

    private void turnPage(int step) { page += step; rebuildWidgets(); }
    private void open(String rule) { parent.openRule(rule); onClose(); }
    private Button button(Component title, int x, int y, int w, Runnable action) {
        String full = title.getString();
        String clipped = MusicScreen.clip(font, full, w - 6);
        var button = addRenderableWidget(Button.builder(Component.literal(clipped), ignored -> action.run()).bounds(x, y, w, 18).build());
        if (!full.equals(clipped)) button.setTooltip(Tooltip.create(title));
        return button;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xee1e1715, 0xf00d0a09);
        MusicScreen.bevel(g, x, top, span, rows * 21 + 79, 0xff382b26, 0xff96785c, 0xff120c0a);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.centeredText(font, getTitle(), width / 2, top + 8, DisplayConfig.current.accent());
        g.centeredText(font, MusicScreen.clip(font, msg("rules.tip").getString(), span - 14), width / 2, top + 21, 0xffe9d5bb);
        int limit = (span - 14) * 49 / 100 - 4;
        for (int i = 0; i < rows && page * rows + i < dimensions.size(); i++) {
            String id = dimensions.get(page * rows + i).toString();
            int y = top + 55 + i * 21;
            g.text(font, MusicScreen.clip(font, id, limit), x + 7, y + 5, 0xffe9d5bb);
            if (mx >= x + 7 && mx < x + 7 + limit && my >= y && my < y + 18 && font.width(id) > limit)
                g.setTooltipForNextFrame(Component.literal(id), mx, my);
        }
        super.extractRenderState(g, mx, my, partial);
    }
    @Override public boolean isPauseScreen() { return parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
