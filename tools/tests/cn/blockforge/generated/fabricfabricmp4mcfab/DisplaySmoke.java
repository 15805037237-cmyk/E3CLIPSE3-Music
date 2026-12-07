package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/** Run against the built jar in a temporary game directory, without opening a window. */
class DisplaySmoke {
    public static void main(String[] args) throws Exception {
        var loader = FabricLoader.getInstance();
        call(loader.getClass(), loader, "setGameDir", new Class<?>[]{Path.class}, Path.of(args[0]));
        var cfg = type("DisplayConfig");
        var layout = type("PlayerLayout");
        var panels = type("PlayerLayout$Panel");
        var track = type("MusicLibrary$Track");

        Object song = construct(track, new Class<?>[]{String.class, String.class, double.class, boolean.class, boolean.class, String.class, String.class},
                "demo", "Test", 30.0, true, false, null, null);
        Path configFile = Path.of(args[0], "config", "custom-music", "player-ui.json");
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile, "{\"lyricColor\":\"#FFEEDD\",\"showHudCover\":false}");
        check((boolean) call(cfg, null, "reload", new Class<?>[0]), "Legacy config did not load");
        Object base = field(cfg, "current").get(null);
        int oldColor = (int) call(cfg, base, "worldLyric", new Class<?>[]{track}, song);
        check(oldColor == 0xffffeedd && !field(cfg, "showMiniWithoutTimedLyrics").getBoolean(base), "Unexpected defaults on upgrade");
        Object draft = call(cfg, base, "copy", new Class<?>[0]);
        field(cfg, "showHudCover").setBoolean(draft, true);
        Object committed = call(cfg, base, "copy", new Class<?>[0]);

        Class<?>[] screen = {cfg, int.class, int.class};
        for (Object panel : panels.getEnumConstants()) {
            Object before = call(cfg, draft, "copy", new Class<?>[0]);
            Object original = call(panels, panel, "layout", screen, before, 800, 600);
            Class<?>[] move = {cfg, cfg, layout, int.class, int.class, int.class, int.class};
            call(panels, panel, "move", move, draft, before, original, 30, 40, 800, 600);
            Object moved = call(panels, panel, "layout", screen, draft, 800, 600);
            check(edge(layout, moved, "x") == edge(layout, original, "x") + 30
                    && edge(layout, moved, "y") == edge(layout, original, "y") + 40
                    && edge(layout, moved, "w") == edge(layout, original, "w")
                    && edge(layout, moved, "h") == edge(layout, original, "h"), "Move changed size or lost offsets");
            before = call(cfg, draft, "copy", new Class<?>[0]);
            Class<?>[] resize = {cfg, cfg, layout, int.class, int.class, int.class, int.class, int.class};
            call(panels, panel, "resize", resize, draft, before, moved, 3, 20, 15, 800, 600);
            Object resized = call(panels, panel, "layout", screen, draft, 800, 600);
            check(edge(layout, resized, "x") == edge(layout, moved, "x")
                    && edge(layout, resized, "y") == edge(layout, moved, "y")
                    && edge(layout, resized, "w") == edge(layout, moved, "w") + 20
                    && edge(layout, resized, "h") == edge(layout, moved, "h") + 15, "Resize lost its fixed corner");
            call(panels, panel, "copyGeometry", new Class<?>[]{cfg, cfg}, draft, committed);
        }
        field(cfg, "worldLyricColorMode").set(committed, "FIXED");
        field(cfg, "worldLyricColor").set(committed, "#224466");
        field(cfg, "trackWorldLyricColors").set(committed, Map.of("demo", "#42C2EE"));
        field(cfg, "instrumentalTracks").set(committed, Set.of("demo"));
        check((boolean) call(cfg, null, "save", new Class<?>[]{cfg}, call(cfg, committed, "copy", new Class<?>[0])), "Display save failed");
        check((boolean) call(cfg, null, "reload", new Class<?>[0]), "Display reload failed");
        Object reloaded = field(cfg, "current").get(null);
        for (Object panel : panels.getEnumConstants()) {
            check(call(panels, panel, "layout", screen, draft, 800, 600)
                    .equals(call(panels, panel, "layout", screen, reloaded, 800, 600)), "Reload changed panel geometry");
        }
        check(!field(cfg, "showHudCover").getBoolean(reloaded), "Layout saved an unrelated draft edit");
        check((boolean) call(cfg, reloaded, "instrumental", new Class<?>[]{track}, song), "Instrumental override was lost");
        check((int) call(cfg, reloaded, "worldLyric", new Class<?>[]{track}, song) == 0xff42c2ee, "Track override did not win");
        check((int) call(cfg, reloaded, "worldLyric", new Class<?>[]{track}, (Object) null) == 0xff224466, "World color was not independent");
        check((int) call(cfg, reloaded, "lyric", new Class<?>[]{track}, song) == oldColor, "World color changed normal lyrics");

        var lyrics = type("Lyrics");
        for (String raw : new String[]{"", "[ti:Title]\n[ar:Artist]", "[00:10.00]\n[00:15.00]", "[00:15.00]\nPlain lyrics"}) {
            var parsed = call(lyrics, null, "parse", new Class<?>[]{String.class}, raw);
            check(!(boolean) call(lyrics, parsed, "timed", new Class<?>[0]), "Missing timed text treated as a lyric");
            check(call(lyrics, parsed, "frame", new Class<?>[]{double.class, int.class}, 20.0, 0) == null, "Missing timed text supplied a frame");
        }
        System.out.println("显示回归检查通过：两种布局移动与缩放、保存重读、独立配色、纯音乐标记和空歌词时间轴。");
    }

    private static Class<?> type(String name) throws Exception {
        return Class.forName("cn.blockforge.generated.fabricfabricmp4mcfab." + name);
    }
    private static Field field(Class<?> type, String name) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
    private static Object call(Class<?> type, Object target, String name, Class<?>[] signature, Object... args) throws Exception {
        var method = type.getDeclaredMethod(name, signature);
        method.setAccessible(true);
        return method.invoke(target, args);
    }
    private static Object construct(Class<?> type, Class<?>[] signature, Object... args) throws Exception {
        var ctor = type.getDeclaredConstructor(signature);
        ctor.setAccessible(true);
        return ctor.newInstance(args);
    }
    private static int edge(Class<?> type, Object bounds, String name) throws Exception {
        return (int) call(type, bounds, name, new Class<?>[0]);
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
