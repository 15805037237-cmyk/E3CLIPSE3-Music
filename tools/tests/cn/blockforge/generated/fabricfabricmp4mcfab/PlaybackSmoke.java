package cn.blockforge.generated.fabricfabricmp4mcfab;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.floats.FloatConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Run the built mod's decoder and rule order in Java source mode, without opening a window. */
class PlaybackSmoke {
    public static void main(String[] args) throws Exception {
        var loader = FabricLoader.getInstance();
        call(loader.getClass(), loader, "setGameDir", new Class<?>[]{Path.class}, Path.of("").toAbsolutePath());
        String id = "e759e06f-244c-4241-b20b-156ed843d847";
        Path file = (Path) call(type("MusicLibrary"), null, "soundPath", new Class<?>[]{String.class}, id);
        Files.createDirectories(file.getParent());
        boolean rulesOnly = args.length > 0 && args[0].equals("--rules-only");
        if (!rulesOnly) {
            Files.copy(Path.of(args[0]), file);
            var full = decode(sound(id, 0));
            for (double at : new double[]{0.317, 2.007}) {
                var seek = decode(sound(id, at));
                int index = (int) Math.round(48000 * at) * 2;
                check(seek.size() == full.size() - index, "Stereo seek length mismatch at " + at);
                for (int i = 0; i < seek.size(); i++) {
                    if (seek.getFloat(i) != full.getFloat(index + i)) throw new AssertionError("Sample mismatch at " + (index + i));
                }
            }
            var closing = sound(id, 1);
            try (var abandoned = open(closing)) {
                call(type("LocalMusicSound"), closing, "cancel", new Class<?>[0]);
                check(!abandoned.attach(), "Cancelled stream still attaches");
            }
        }
        var dim = Identifier.parse("example:deep/forest");
        var period = type("MusicScenes$Period");
        Object[] periods = period.getEnumConstants();
        var context = type("MusicScenes$Context");
        var argsForContext = new Class<?>[]{Identifier.class, period, List.class, List.class};
        var bosses = type("BossMusic");
        String dragon = "boss/translation/entity.minecraft.ender_dragon";
        String wither = "boss/translation/entity.minecraft.wither";
        String custom = (String) call(bosses, null, "nameKey", new Class<?>[]{String.class}, "深林守卫");
        String guardian = (String) call(bosses, null, "entityKey", new Class<?>[]{String.class}, "example:forest_guardian");
        String knight = "boss/entity/example:knight";
        check(guardian.equals("boss/entity/example:forest_guardian"), "Modded registry ID not accepted");
        for (String bad : List.of("example:", "example:Invalid", "guardian", ":guardian", "example:two words")) {
            check(call(bosses, null, "entityKey", new Class<?>[]{String.class}, bad) == null, "Accepted malformed ID: " + bad);
        }
        check(field(bosses, "BUILT_IN").get(null).equals(List.of("boss/entity/minecraft:ender_dragon", "boss/entity/minecraft:wither")), "Built-in bosses not distinct");
        var resolve = new Class<?>[]{Component.class, String.class, java.util.Map.class, java.util.Map.class};
        var types = java.util.Map.of("entity.example.forest_guardian", guardian, "entity.example.knight", knight);
        var firstBoss = Component.translatable("entity.example.forest_guardian");
        var secondBoss = Component.translatable("entity.example.knight");
        check(((List<?>) call(bosses, null, "rulesForBar", resolve, firstBoss, null, java.util.Map.of(), types)).getFirst().equals(guardian), "Guardian translation not identified");
        check(((List<?>) call(bosses, null, "rulesForBar", resolve, secondBoss, null, java.util.Map.of(), types)).getFirst().equals(knight), "Knight translation not identified");
        var literal = Component.literal("深林守卫");
        check(call(bosses, null, "rulesForBar", resolve, literal, null, java.util.Map.of(), types).equals(List.of(custom)), "Unknown title should keep its fallback");
        check(call(bosses, null, "rulesForBar", resolve, literal, null, java.util.Map.of(custom, guardian), types).equals(List.of(guardian, custom)), "Manual ID binding precedence");
        check(call(bosses, null, "rulesForBar", resolve, literal, knight, java.util.Map.of(custom, guardian), types).equals(List.of(knight, custom)), "Direct entity identity must beat a shared title binding");
        checkSelection();
        var day = make(context, argsForContext, dim, periods[1], List.of(guardian, dragon, custom, "boss"), List.of());
        var night = make(context, argsForContext, dim, periods[2], List.of(), List.of());
        var fixed = make(context, argsForContext, dim, periods[0], List.of(), List.of());
        check(call(context, day, "candidates", new Class<?>[0]).equals(List.of(guardian, dragon, custom, "boss", "dimension/DAY/example:deep/forest", "dimension/ANY/example:deep/forest")), "Specific boss and fallback priority");
        check(call(context, night, "candidates", new Class<?>[0]).equals(List.of("dimension/NIGHT/example:deep/forest", "dimension/ANY/example:deep/forest")), "Night priority");
        check(call(context, fixed, "candidates", new Class<?>[0]).equals(List.of("dimension/ANY/example:deep/forest")), "Fixed-time fallback");
        var scenes = type("MusicScenes");
        check(call(scenes, null, "classify", new Class<?>[]{long.class, int.class}, 13_000L, 24_000) == periods[2], "Night boundary");
        check(call(scenes, null, "classify", new Class<?>[]{long.class, int.class}, 46_000L, 48_000) == periods[1], "Custom clock boundary");
        var lib = type("MusicLibrary");
        var library = make(lib, new Class<?>[0]);
        String otherId = "581a54f5-a878-4da3-b718-989d95ce936d";
        Files.writeString(file.getParent().getParent().resolve("library.json"), """
                {"tracks":[{"id":"%s","title":"测试歌曲","seconds":3.2,"enabled":true},
                           {"id":"%s","title":"第二首测试歌曲","seconds":3.2,"enabled":true}],
                 "playlists":{"DAY":["%s"]},"worldPlaylists":{"dimension/DAY/example:deep/forest":["%s"],"%s":["%s"],"%s":["%s"]},
                 "bossEntityBindings":{"boss/name/invalid":"boss/entity/example:"}}
                """.formatted(id, otherId, id, id, dragon, id, custom, id));
        call(lib, library, "load", new Class<?>[0]);
        var bindings = bindings(lib, library);
        check(bindings.isEmpty(), "Invalid boss binding survived loading");
        var sceneArgs = new Class<?>[]{lib, String.class};
        String dayKey = "dimension/DAY/example:deep/forest";
        check(!(boolean) call(scenes, null, "shuffled", sceneArgs, library, dayKey), "Old scenes must remain ordered");
        check(save(lib, library, () -> toggleShuffle(scenes, sceneArgs, library, dayKey)), "Could not save scene shuffle");
        checkShuffle();
        var playlistArgs = new Class<?>[]{lib, String.class};
        var guardianList = editPlaylist(scenes, playlistArgs, library, guardian);
        var knightList = editPlaylist(scenes, playlistArgs, library, knight);
        check(save(lib, library, () -> {
            bindings.put(custom, guardian);
            guardianList.add(otherId);
            knightList.add(id);
        }), "Could not save a new binding and separate boss playlists");
        var reopened = make(lib, new Class<?>[0]);
        call(lib, reopened, "load", new Class<?>[0]);
        check((boolean) call(scenes, null, "shuffled", sceneArgs, reopened, dayKey), "Day shuffle did not persist");
        for (String other : List.of("legacy/DAY", "dimension/NIGHT/example:deep/forest", guardian))
            check(!(boolean) call(scenes, null, "shuffled", sceneArgs, reopened, other), "Shuffle leaked into " + other);
        for (String rule : List.of("legacy/DAY", "dimension/DAY/example:deep/forest", dragon, custom, knight))
            check(call(scenes, null, "playlist", playlistArgs, reopened, rule).equals(List.of(id)), "Could not reload " + rule);
        check(call(scenes, null, "playlist", playlistArgs, reopened, guardian).equals(List.of(otherId)), "Different boss types must keep independent playlists");
        check(bindings(lib, reopened).equals(java.util.Map.of(custom, guardian)), "New manual binding did not survive reloading");
        check(call(bosses, null, "rulesForBar", resolve, literal, null, bindings(lib, reopened), types).equals(List.of(guardian, custom)), "Saved binding does not resolve the bar");
        var reopenedBindings = bindings(lib, reopened);
        check(save(lib, reopened, () -> {
            reopenedBindings.remove(custom);
            toggleShuffle(scenes, sceneArgs, reopened, dayKey);
        }), "Could not remove a boss binding and turn off shuffle");
        var afterRemoval = make(lib, new Class<?>[0]);
        call(lib, afterRemoval, "load", new Class<?>[0]);
        check(bindings(lib, afterRemoval).isEmpty(), "Removed binding returned after reloading");
        check(!(boolean) call(scenes, null, "shuffled", sceneArgs, afterRemoval, dayKey), "Shuffle did not stay off after reload");
        check(call(scenes, null, "playlist", playlistArgs, afterRemoval, guardian).equals(List.of(otherId)), "Unbinding must not delete a boss playlist");
        checkTyping();
        if (rulesOnly) {
            System.out.println("自动验证通过：首领 ID、手动绑定与歌单重读、Ctrl 和 Shift 混合选曲、场景随机、普通与增强歌词逐字时间。");
            return;
        }
        var playerType = type("MusicPlayer");
        var player = make(playerType, new Class<?>[]{lib}, reopened);
        Object track = call(lib, reopened, "track", new Class<?>[]{String.class}, id);
        var lyricsType = type("Lyrics");
        Object lyrics = call(lyricsType, null, "parse", new Class<?>[]{String.class},
                "[00:00.20]第一句\n[00:01.00]第二句\n[00:01.60]\n[00:02.00]第三句");
        var notice = call(lyricsType, null, "parse", new Class<?>[]{String.class}, "[00:00.00]纯音乐，请欣赏");
        check(!(boolean) call(lyricsType, notice, "timed", new Class<?>[0]), "Instrumental notice must not be treated as sung lyrics");
        var frameArgs = new Class<?>[]{double.class, int.class};
        check(call(lyricsType, lyrics, "frame", frameArgs, 0.10, 0) == null, "Lyrics begin too early");
        var second = call(lyricsType, lyrics, "frame", frameArgs, 0.90, 200);
        check("第二句".equals(call(second.getClass(), second, "text", new Class<?>[0])), "Lyric shift/jump selected wrong line");
        check(call(lyricsType, lyrics, "frame", frameArgs, 1.8, 0) == null, "Blank cue must hide lyrics");
        var voiceType = type("MusicPlayer$Voice");
        var voice = make(voiceType, new Class<?>[]{track.getClass(), double.class, double.class, boolean.class, lyricsType}, track, 0.7, 0.12, false, lyrics);
        field(playerType, "current").set(player, voice);
        var voiceSound = field(voiceType, "sound").get(voice);
        field(voiceSound.getClass(), "audibleAt").setLong(voiceSound, System.nanoTime() - 900_000_000L);
        call(playerType, player, "togglePause", new Class<?>[0]);
        double pausedAt = (double) call(playerType, player, "elapsed", new Class<?>[0]);
        check(pausedAt >= 1.59 && pausedAt < 2.0, "Unexpected paused position");
        call(playerType, player, "beforeAudioReload", new Class<?>[0]);
        call(playerType, player, "beforeAudioReload", new Class<?>[0]);
        check(pausedAt == (double) call(playerType, player, "elapsed", new Class<?>[0]), "Reload lost paused position");
        check((boolean) call(playerType, player, "paused", new Class<?>[0]), "Reload cleared pause");
        check(!(boolean) call(playerType, player, "hasStarted", new Class<?>[0]), "Lyrics visible during audio rebuild");
        check(field(voiceSound.getClass(), "cancelled").getBoolean(voiceSound), "Old stream survived reload checkpoint");

        Files.writeString(file.getParent().getParent().resolve("structures.json"), """
                {"rules":[{"id":"vault","structure":"example:vault","period":"NIGHT","priority":20,
                "tracks":["%s"],"shuffle":true,"physicalReverb":true,"enterSound":"minecraft:block.note_block.chime"}]}
                """.formatted(id));
        var structures = type("StructureMusic");
        check((boolean) call(structures, null, "reload", new Class<?>[0]), "Structure rules failed to load");
        check(call(structures, null, "playlist", new Class<?>[]{String.class}, "structure/vault").equals(List.of(id)), "Structure playlist resolution");
        check((boolean) call(scenes, null, "shuffled", sceneArgs, reopened, "structure/vault"), "Structure shuffle override missing");
        check((boolean) call(structures, null, "reverb", new Class<?>[]{String.class, boolean.class}, "structure/vault", false), "Rule reverb override");
        var rules = (List<?>) field(structures, "rules").get(null);
        var entry = rules.getFirst();
        var matchArgs = new Class<?>[]{Identifier.class, period, java.util.Set.class};
        var present = java.util.Set.of(Identifier.parse("example:vault"));
        check((boolean) call(entry.getClass(), entry, "matches", matchArgs, dim, periods[2], present), "Structure/period should match");
        check(!(boolean) call(entry.getClass(), entry, "matches", matchArgs, dim, periods[1], present), "Wrong structure period matched");
        var inside = make(context, argsForContext, dim, periods[2], List.of("boss"), List.of("structure/vault"));
        check(call(context, inside, "candidates", new Class<?>[0]).equals(List.of("boss", "structure/vault", "dimension/NIGHT/example:deep/forest", "dimension/ANY/example:deep/forest")), "Structure priority");
        System.out.println("自动验证通过：场景随机开关与曲单重读、随机整轮不重复、普通与增强歌词逐字时间、首领绑定、多选、采样跳播、重载与暂停、结构规则。");
    }

    private static void toggleShuffle(Class<?> scenes, Class<?>[] args, Object library, String key) {
        try { call(scenes, null, "toggleShuffle", args, library, key); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static boolean save(Class<?> lib, Object library, Runnable mutation) throws Exception {
        return (boolean) call(lib, library, "change", new Class<?>[]{Runnable.class}, mutation);
    }

    @SuppressWarnings("unchecked")
    private static java.util.Map<String, String> bindings(Class<?> lib, Object library) throws Exception {
        var data = field(lib, "data").get(library);
        return (java.util.Map<String, String>) field(data.getClass(), "bossEntityBindings").get(data);
    }

    @SuppressWarnings("unchecked")
    private static List<String> editPlaylist(Class<?> scenes, Class<?>[] args, Object library, String rule) throws Exception {
        return (List<String>) call(scenes, null, "editPlaylist", args, library, rule);
    }

    private static void checkTyping() throws Exception {
        var type = type("Lyrics");
        var input = new Class<?>[]{String.class};
        var basic = call(type, null, "parse", input, "[00:10.00]春天来了\n[00:12.00]下一句");
        check(visible(type, basic, 10.01, 0).equals("春"), "Plain LRC should begin with one character");
        check(visible(type, basic, 10.23, 0).equals("春天"), "Plain LRC did not reveal progressively");
        check(visible(type, basic, 10.70, 0).equals("春天来了"), "Plain LRC did not finish before next line");
        var enhanced = call(type, null, "parse", input,
                "[offset:100]\n[00:10.00][00:20.00]<00:10.20>春<00:10.65>天<00:11.00>来了\n[00:22.00]");
        check(visible(type, enhanced, 10.00, 0).isEmpty(), "Inline delay ignored");
        check(visible(type, enhanced, 10.20, 0).equals("春"), "First timestamp not followed");
        check(visible(type, enhanced, 10.35, 200).equals("春天"), "Inline timestamp and user offset not combined");
        check(visible(type, enhanced, 20.64, 0).equals("春天"), "Repeated LRC cue lost relative markers");
        check(visible(type, enhanced, 21.20, 0).equals("春天来了"), "Jump into lyric did not catch up");
        check(visible(type, enhanced, 22.10, 0).isEmpty(), "Blank cue should clear typing");
        var unicode = call(type, null, "parse", input, "[00:01.00]😀e\u0301好\n[00:03.00]");
        check(visible(type, unicode, 1.16, 0).equals("😀e\u0301"), "Typing split a Unicode character");
    }

    private static String visible(Class<?> type, Object lyrics, double seconds, int shift) throws Exception {
        var frame = call(type, lyrics, "frame", new Class<?>[]{double.class, int.class}, seconds, shift);
        if (frame == null) return "";
        var text = (String) call(frame.getClass(), frame, "text", new Class<?>[0]);
        var end = (int) call(frame.getClass(), frame, "visibleEnd", new Class<?>[]{double.class}, 3.0);
        return text.substring(0, end);
    }

    private static void checkShuffle() throws Exception {
        var type = type("SceneShuffle");
        var bag = make(type, new Class<?>[0]);
        var choices = List.of("a", "b", "c", "d");
        var random = new java.util.Random(24);
        var next = new Class<?>[]{List.class, String.class, java.util.random.RandomGenerator.class};
        String last = null;
        var allFirsts = new java.util.HashSet<String>();
        for (int round = 0; round < 24; round++) {
            var heard = new java.util.HashSet<>();
            for (int i = 0; i < choices.size(); i++) {
                String chosen = (String) call(type, bag, "next", next, choices, null, random);
                if (i == 0) allFirsts.add(chosen);
                check(!chosen.equals(last) && heard.add(chosen), "Repeated before finishing the shuffle round");
                call(type, bag, "played", new Class<?>[]{String.class}, chosen);
                last = chosen;
            }
        }
        check(allFirsts.size() == choices.size(), "First track is not shuffled");
    }

    private static void checkSelection() throws Exception {
        var type = type("TrackSelection");
        var selection = make(type, new Class<?>[0]);
        var click = new Class<?>[]{List.class, java.util.function.Function.class, int.class, boolean.class, boolean.class};
        var contains = new Class<?>[]{String.class};
        var songs = List.of("a", "b", "c", "d", "e", "f");
        var id = java.util.function.Function.<String>identity();
        call(type, selection, "click", click, songs, id, 0, false, false);
        call(type, selection, "click", click, songs, id, 4, true, false);
        call(type, selection, "click", click, songs, id, 1, false, true);
        call(type, selection, "click", click, songs, id, 5, false, true);
        call(type, selection, "retain", new Class<?>[]{java.util.Set.class}, java.util.Set.copyOf(songs));
        check(!(boolean) call(type, selection, "contains", contains, "b"), "Ctrl failed to remove a Shift-selected song");
        check((boolean) call(type, selection, "contains", contains, "e"), "Ctrl erased a Shift-selected song");
        call(type, selection, "click", click, songs, id, 2, true, false);
        check(!(boolean) call(type, selection, "contains", contains, "b"), "Shift erased a Ctrl exclusion");
        check(!(boolean) call(type, selection, "contains", contains, "e"), "Shift did not contract the range");
        check((boolean) call(type, selection, "contains", contains, "f"), "Shift erased a Ctrl addition");
        call(type, selection, "click", click, songs, id, 1, false, true);
        check((boolean) call(type, selection, "contains", contains, "b"), "Ctrl failed to restore a removed song");
        call(type, selection, "click", click, songs, id, 3, false, false);
        for (String song : songs) check((boolean) call(type, selection, "contains", contains, song) == song.equals("d"), "Plain click must reset the selection");
    }

    private static Object sound(String id, double offset) throws Exception {
        return make(type("LocalMusicSound"), new Class<?>[]{String.class, double.class, boolean.class}, id, offset, offset > 0);
    }
    private static LocalPlaybackStream open(Object sound) throws Exception {
        var future = (CompletableFuture<?>) call(type("LocalPlaybackStream"), null, "open", new Class<?>[]{type("LocalMusicSound")}, sound);
        return (LocalPlaybackStream) future.get(8, TimeUnit.SECONDS);
    }
    private static FloatArrayList decode(Object sound) throws Exception {
        try (var stream = open(sound)) {
            check(stream.attach(), "Could not attach test audio");
            check(stream.getFormat().getChannels() == 2 && stream.getFormat().getSampleRate() == 48000, "Unexpected fixture format");
            var samples = new FloatArrayList();
            FloatConsumer collect = samples::add;
            while (stream.readChunk(collect)) { }
            check(!samples.isEmpty(), "Decoded no samples");
            return samples;
        }
    }
    private static Class<?> type(String name) throws Exception { return Class.forName("cn.blockforge.generated.fabricfabricmp4mcfab." + name); }
    private static Object make(Class<?> type, Class<?>[] types, Object... args) throws Exception {
        var c = type.getDeclaredConstructor(types);
        c.setAccessible(true);
        return c.newInstance(args);
    }
    private static Object call(Class<?> type, Object obj, String method, Class<?>[] types, Object... args) throws Exception {
        var m = type.getDeclaredMethod(method, types);
        m.setAccessible(true);
        return m.invoke(obj, args);
    }
    private static java.lang.reflect.Field field(Class<?> type, String name) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
