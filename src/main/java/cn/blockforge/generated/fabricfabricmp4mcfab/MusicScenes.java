package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.FileFixerProgressScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

final class MusicScenes {
    static final String BOSS = "boss";
    private static final String DIMENSION = "dimension/";
    private static final String LEGACY = "legacy/";
    private static final Identifier OVERWORLD = Identifier.withDefaultNamespace("overworld");
    private static final Identifier NETHER = Identifier.withDefaultNamespace("the_nether");
    enum Period { ANY, DAY, NIGHT }
    enum Phase { WAITING, MENU, WORLD }

    static Phase phase(Minecraft client, Phase previous) {
        var screen = client.screen;
        if (screen instanceof LevelLoadingScreen || screen instanceof ConnectScreen) return Phase.WAITING;
        if (client.level != null) {
            return client.player != null && client.player.level() == client.level ? Phase.WORLD : Phase.WAITING;
        }
        if (!client.isGameLoadFinished() || screen == null || screen instanceof GenericMessageScreen
                || screen instanceof ProgressScreen || screen instanceof FileFixerProgressScreen) return Phase.WAITING;
        // Ordinary title-menu pages keep the same session; they cannot start one on their own.
        if (previous == Phase.MENU || screen instanceof TitleScreen && client.getOverlay() == null) return Phase.MENU;
        return Phase.WAITING;
    }

    record Context(Identifier dimension, Period period, List<String> bosses, List<String> structures) {
        List<String> candidates() {
            if (dimension == null) return List.of(legacy(MusicLibrary.Scene.MENU));
            List<String> keys = new ArrayList<>(bosses);
            keys.addAll(structures);
            if (period != Period.ANY) keys.add(MusicScenes.dimension(dimension, period));
            keys.add(MusicScenes.dimension(dimension, Period.ANY));
            if (dimension.equals(OVERWORLD)) {
                if (period != Period.ANY) keys.add(legacy(period == Period.NIGHT ? MusicLibrary.Scene.NIGHT : MusicLibrary.Scene.DAY));
            } else if (dimension.equals(NETHER)) keys.add(legacy(MusicLibrary.Scene.NETHER));
            return keys;
        }
    }

    static Context current(Minecraft client, boolean allowCues) {
        var level = client.level;
        if (level == null) return new Context(null, Period.ANY, List.of(), List.of());
        var bosses = BossMusic.active(client);
        var dimension = level.dimension().identifier();
        var period = period(level);
        return new Context(dimension, period, bosses, StructureMusic.update(client, dimension, period, allowCues));
    }

    private static Period period(ClientLevel level) {
        var type = level.dimensionType();
        if (type.hasFixedTime()) return Period.ANY;
        if (level.dimension().equals(Level.OVERWORLD)) return classify(level.getOverworldClockTime(), 24000);
        for (var timeline : type.timelines()) {
            var value = timeline.value();
            if (value.attributes().contains(EnvironmentAttributes.SUN_ANGLE) && value.periodTicks().isPresent()) {
                return classify(value.getCurrentTicks(level.clockManager()), value.periodTicks().get());
            }
        }
        if (type.defaultClock().isPresent()) {
            return classify(level.clockManager().getTotalTicks(type.defaultClock().get()), 24000);
        }
        return Period.ANY;
    }

    static Period classify(long ticks, int cycle) {
        double fraction = (double) Math.floorMod(ticks, cycle) / cycle;
        return fraction >= 13000.0 / 24000 && fraction < 23000.0 / 24000 ? Period.NIGHT : Period.DAY;
    }

    static String legacy(MusicLibrary.Scene scene) { return LEGACY + scene.name(); }
    static boolean validLegacy(String rule) {
        for (var scene : MusicLibrary.Scene.values()) if (legacy(scene).equals(rule)) return true;
        return false;
    }
    static boolean shuffled(MusicLibrary lib, String rule) {
        if (rule == null) return lib.data.shuffle;
        return StructureMusic.isRule(rule) ? StructureMusic.shuffled(rule) : lib.data.shuffledScenes.contains(rule);
    }
    static void toggleShuffle(MusicLibrary lib, String rule) {
        if (!lib.data.shuffledScenes.remove(rule)) lib.data.shuffledScenes.add(rule);
    }
    private static MusicLibrary.Scene asLegacy(String rule) {
        return rule != null && rule.startsWith(LEGACY) ? MusicLibrary.Scene.valueOf(rule.substring(LEGACY.length())) : null;
    }
    private static String dimension(Identifier id, Period period) { return DIMENSION + period.name() + "/" + id; }
    static String key(Identifier id, Period period) { return id == null ? BOSS : dimension(id, period); }
    static Identifier dimensionId(String rule) {
        if (rule == null || !rule.startsWith(DIMENSION)) return null;
        int split = rule.indexOf('/', DIMENSION.length());
        if (split < 0 || split + 1 >= rule.length()) return null;
        try { Period.valueOf(rule.substring(DIMENSION.length(), split)); }
        catch (IllegalArgumentException ignored) { return null; }
        Identifier id = Identifier.tryParse(rule.substring(split + 1));
        return id != null && id.toString().equals(rule.substring(split + 1)) ? id : null;
    }
    static boolean validRule(String rule) { return BOSS.equals(rule) || BossMusic.valid(rule) || dimensionId(rule) != null; }
    static List<String> playlist(MusicLibrary lib, String key) {
        var old = asLegacy(key);
        if (StructureMusic.isRule(key)) return StructureMusic.playlist(key);
        return old == null ? lib.data.worldPlaylists.getOrDefault(key, List.of()) : lib.playlist(old);
    }
    static List<String> editPlaylist(MusicLibrary lib, String key) {
        var old = asLegacy(key);
        return old == null ? lib.data.worldPlaylists.computeIfAbsent(key, unused -> new ArrayList<>()) : lib.playlist(old);
    }
    static Component label(String rule) {
        var old = asLegacy(rule);
        if (old != null) return Component.translatable(old.key());
        if (BOSS.equals(rule) || BossMusic.valid(rule)) return BossMusic.label(rule);
        int split = rule.indexOf('/', DIMENSION.length());
        return MusicScreen.msg("rules.label", rule.substring(split + 1), label(Period.valueOf(rule.substring(DIMENSION.length(), split))));
    }
    static Component label(Period period) { return MusicScreen.msg("rules." + period.name().toLowerCase(java.util.Locale.ROOT)); }
}
