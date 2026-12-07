package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicScreen.msg;

final class BossMusicScreen extends Screen {
    private final MusicRulesScreen parent;
    private final MusicScreen library;
    private int x, top, span, rows, page;
    private EditBox name, entity;
    private Component feedback;

    BossMusicScreen(MusicRulesScreen parent, MusicScreen library) {
        super(msg("rules.boss"));
        this.parent = parent;
        this.library = library;
    }

    @Override protected void init() {
        var lib = GeneratedMod.LIBRARY;
        var options = BossMusic.options(lib);
        span = Math.min(460, width - 12);
        x = (width - span) / 2;
        rows = Math.max(1, Math.min(8, (height - 146) / 20));
        top = Math.max(2, (height - (rows * 20 + 140)) / 2);
        page = Math.clamp(page, 0, (options.size() - 1) / rows);
        int left = x + 7, available = span - 14, input = available * 3 / 5;
        int action = left + input, actionWidth = available - input, half = actionWidth / 2;
        rule(MusicScenes.BOSS, left, top + 32, available);
        var entityTip = msg("rules.boss_entity_tip");
        entity = field(entity, left, top + 53, input - 3, BossMusic.MAX_ID, msg("rules.boss_entity"), entityTip);
        var openEntity = button(msg("rules.boss_open_id"), action, top + 53, actionWidth, () -> {
            String key = BossMusic.entityKey(entity.getValue());
            if (key != null) open(key);
        });
        openEntity.setTooltip(Tooltip.create(entityTip));
        var bindingTip = msg("rules.boss_bind_tip");
        name = field(name, left, top + 74, input - 3, BossMusic.MAX_NAME, msg("rules.boss_name"), bindingTip);
        var openName = button(msg("rules.boss_open"), action, top + 74, actionWidth, () -> {
            String key = BossMusic.nameKey(name.getValue());
            if (key != null) open(key);
        });
        var bind = button(msg("rules.boss_bind"), action, top + 95, half - 3, () -> changeBinding(false));
        bind.setTooltip(Tooltip.create(bindingTip));
        var unbind = button(msg("rules.boss_unbind"), action + half, top + 95, actionWidth - half, () -> changeBinding(true));
        unbind.setTooltip(Tooltip.create(msg("rules.boss_unbind_tip")));
        Runnable update = () -> {
            String entityRule = BossMusic.entityKey(entity.getValue()), nameRule = BossMusic.nameKey(name.getValue());
            openEntity.active = entityRule != null;
            openName.active = nameRule != null;
            bind.active = nameRule != null && entityRule != null && !entityRule.equals(lib.data.bossEntityBindings.get(nameRule));
            unbind.active = nameRule != null && lib.data.bossEntityBindings.containsKey(nameRule);
        };
        name.setResponder(value -> { feedback = null; update.run(); });
        entity.setResponder(value -> { feedback = null; update.run(); });
        update.run();
        int first = page * rows;
        for (int i = 0; i < rows && first + i < options.size(); i++) {
            rule(options.get(first + i), left, top + 116 + i * 20, available);
        }
        int footer = top + 117 + rows * 20, w = available / 3;
        button(msg("prev_page"), left, footer, w - 3, () -> turn(-1)).active = page > 0;
        button(msg("done"), left + w, footer, w - 3, this::onClose);
        button(msg("next_page"), left + w * 2, footer, available - w * 2, () -> turn(1)).active = first + rows < options.size();
    }

    private EditBox field(EditBox previous, int x, int y, int w, int limit, Component hint, Component tooltip) {
        var field = addRenderableWidget(new EditBox(font, x, y, w, 18, hint));
        field.setMaxLength(limit);
        field.setHint(hint);
        field.setTooltip(Tooltip.create(tooltip));
        if (previous != null) field.setValue(previous.getValue());
        return field;
    }

    private void changeBinding(boolean remove) {
        var lib = GeneratedMod.LIBRARY;
        String nameRule = BossMusic.nameKey(name.getValue()), entityRule = BossMusic.entityKey(entity.getValue());
        if (nameRule == null || !remove && entityRule == null) return;
        boolean saved = lib.change(() -> {
            if (remove) lib.data.bossEntityBindings.remove(nameRule);
            else lib.data.bossEntityBindings.put(nameRule, entityRule);
        });
        feedback = saved ? remove ? msg("rules.boss_unbound") : null : Component.translatable(lib.storageError);
        rebuildWidgets();
    }

    private void rule(String key, int x, int y, int w) {
        int count = MusicScenes.playlist(GeneratedMod.LIBRARY, key).size();
        button(msg("rules.count", BossMusic.label(key), count), x, y, w, () -> open(key));
    }
    private Button button(Component label, int x, int y, int w, Runnable action) {
        String full = label.getString();
        String clipped = MusicScreen.clip(font, full, w - 6);
        var button = addRenderableWidget(Button.builder(Component.literal(clipped), ignored -> action.run()).bounds(x, y, w, 18).build());
        if (!clipped.equals(full)) button.setTooltip(Tooltip.create(label));
        return button;
    }
    private void turn(int delta) { page += delta; rebuildWidgets(); }
    private void open(String rule) { library.openRule(rule); minecraft.setScreen(library); }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xee1e1715, 0xf00d0a09);
        MusicScreen.bevel(g, x, top, span, rows * 20 + 140, 0xff382b26, 0xff96785c, 0xff120c0a);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.centeredText(font, getTitle(), width / 2, top + 6, DisplayConfig.current.accent());
        g.centeredText(font, MusicScreen.clip(font, msg("rules.boss_tip").getString(), span - 14), width / 2, top + 19, 0xffe9d5bb);
        String nameRule = BossMusic.nameKey(name.getValue());
        String current = nameRule == null ? null : GeneratedMod.LIBRARY.data.bossEntityBindings.get(nameRule);
        Component note = feedback != null ? feedback : current == null ? msg("rules.boss_no_binding")
                : msg("rules.boss_bound", BossMusic.label(current));
        int noteWidth = (span - 14) * 3 / 5 - 5;
        g.text(font, MusicScreen.clip(font, note.getString(), noteWidth), x + 7, top + 100, 0xffe9d5bb);
        if (mx >= x + 7 && mx < x + 7 + noteWidth && my >= top + 95 && my < top + 113 && font.width(note) > noteWidth) {
            g.setTooltipForNextFrame(note, mx, my);
        }
        super.extractRenderState(g, mx, my, partial);
    }
    @Override public boolean isPauseScreen() { return parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
