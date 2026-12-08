package cn.blockforge.generated.fabricfabricmp4mcfab;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

final class MusicLibrary {
    static final Logger LOG = LoggerFactory.getLogger("Custom Music");
    static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("custom-music");
    static final Path MEDIA = ROOT.resolve("media");
    static final Path REMOTE = ROOT.resolve("server-cache");
    private static final Path INDEX = ROOT.resolve("library.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    enum Scene {
        MENU, NETHER, NIGHT, DAY;
        String key() { return "custommusic.scene." + name().toLowerCase(Locale.ROOT); }
    }

    record Track(String id, String title, double seconds, boolean enabled, boolean artwork, String artist, String album) {
        Track withEnabled(boolean enabled) { return new Track(id, title, seconds, enabled, artwork, artist, album); }
        Path coverPath() { return MEDIA.resolve(id + ".png"); }
        Path lyricsPath() { return lyricsPath(id); }
        static Path lyricsPath(String id) { return MEDIA.resolve(id + ".lrc"); }
        Lyrics lyrics() {
            Path path = lyricsPath();
            if (!Files.isRegularFile(path)) return Lyrics.EMPTY;
            try { return Lyrics.parse(Lyrics.read(path)); }
            catch (IOException | RuntimeException e) { LOG.debug("Could not read lyrics for {}", id, e); return Lyrics.EMPTY; }
        }
    }

    static final class Data {
        boolean replace = true;
        boolean shuffle = true;
        boolean repeat = false;
        List<Track> tracks = new ArrayList<>();
        EnumMap<Scene, List<String>> playlists = emptyPlaylists();
        java.util.LinkedHashMap<String, List<String>> worldPlaylists = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<String, String> bossEntityBindings = new java.util.LinkedHashMap<>();
        Set<String> shuffledScenes = new java.util.LinkedHashSet<>();
    }

    Data data = new Data();
    long revision;
    String storageError;

    void load() {
        if (Files.notExists(INDEX)) return;
        try (var reader = Files.newBufferedReader(INDEX)) {
            Data old = GSON.fromJson(reader, Data.class);
            if (old == null || old.tracks == null || old.playlists == null) throw new IOException("Invalid music library");
            Set<String> ids = new HashSet<>();
            old.tracks.removeIf(t -> t == null || !validId(t.id()) || t.title() == null
                    || !Double.isFinite(t.seconds()) || t.seconds() <= 0 || !ids.add(t.id()));
            for (Scene scene : Scene.values()) {
                List<String> playlist = old.playlists.get(scene);
                Set<String> seen = new HashSet<>();
                old.playlists.put(scene, playlist == null ? new ArrayList<>() : new ArrayList<>(playlist.stream()
                        .filter(id -> ids.contains(id) && seen.add(id)).toList()));
            }
            if (old.worldPlaylists == null) old.worldPlaylists = new java.util.LinkedHashMap<>();
            old.worldPlaylists.entrySet().removeIf(e -> !MusicScenes.validRule(e.getKey()) || e.getValue() == null);
            old.worldPlaylists.replaceAll((key, list) -> new ArrayList<>(list.stream().filter(ids::contains).distinct().toList()));
            if (old.bossEntityBindings == null) old.bossEntityBindings = new java.util.LinkedHashMap<>();
            old.bossEntityBindings.entrySet().removeIf(e -> !BossMusic.validBinding(e.getKey(), e.getValue()));
            if (old.shuffledScenes == null) old.shuffledScenes = new java.util.LinkedHashSet<>();
            old.shuffledScenes.removeIf(key -> !MusicScenes.validRule(key) && !MusicScenes.validLegacy(key));
            data = old;
        } catch (IOException | RuntimeException e) {
            storageError = "custommusic.storage_read";
            LOG.warn("Could not load local music library; keeping the existing index untouched", e);
        }
    }

    boolean change(Runnable mutation) {
        if ("custommusic.storage_read".equals(storageError)) return false;
        Data previous = copy();
        mutation.run();
        try {
            Files.createDirectories(ROOT);
            Path tmp = Files.createTempFile(ROOT, "library-", ".tmp");
            try {
                Files.writeString(tmp, GSON.toJson(data));
                move(tmp, INDEX);
            } finally {
                Files.deleteIfExists(tmp);
            }
            storageError = null;
            revision++;
            return true;
        } catch (IOException | RuntimeException e) {
            data = previous;
            storageError = "custommusic.storage_write";
            LOG.warn("Could not save local music library", e);
            return false;
        }
    }

    private Data copy() {
        Data copy = new Data();
        copy.replace = data.replace;
        copy.shuffle = data.shuffle;
        copy.repeat = data.repeat;
        copy.tracks.addAll(data.tracks);
        for (Scene scene : Scene.values()) copy.playlists.get(scene).addAll(data.playlists.get(scene));
        data.worldPlaylists.forEach((key, tracks) -> copy.worldPlaylists.put(key, new ArrayList<>(tracks)));
        copy.bossEntityBindings.putAll(data.bossEntityBindings);
        copy.shuffledScenes.addAll(data.shuffledScenes);
        return copy;
    }

    Track track(String id) {
        for (Track t : data.tracks) if (t.id().equals(id)) return t;
        return null;
    }

    List<String> playlist(Scene scene) { return data.playlists.get(scene); }

    static Path soundPath(String id) { return MEDIA.resolve(id + ".ogg"); }
    static Path remoteSoundPath(String id) { return REMOTE.resolve(id + ".ogg"); }

    static boolean validId(String id) {
        if (id == null || id.length() != 36) return false;
        try { return UUID.fromString(id).toString().equals(id); }
        catch (IllegalArgumentException ignored) { return false; }
    }

    static void move(Path source, Path target) throws IOException {
        try { Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(source, target, StandardCopyOption.REPLACE_EXISTING); }
    }

    static void deleteMedia(Track t) {
        delete(soundPath(t.id()));
        delete(remoteSoundPath(t.id()));
        delete(t.coverPath());
        delete(t.lyricsPath());
    }

    static void delete(Path p) {
        if (p == null) return;
        try { Files.deleteIfExists(p); }
        catch (IOException e) { LOG.warn("Could not clean up {}", p, e); }
    }

    private static EnumMap<Scene, List<String>> emptyPlaylists() {
        EnumMap<Scene, List<String>> playlists = new EnumMap<>(Scene.class);
        for (Scene scene : Scene.values()) playlists.put(scene, new ArrayList<>());
        return playlists;
    }
}
