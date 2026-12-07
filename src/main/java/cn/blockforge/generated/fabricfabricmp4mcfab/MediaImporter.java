package cn.blockforge.generated.fabricfabricmp4mcfab;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

final class MediaImporter {
    private static final int MAX_FILES = 1000;
    private static final long MAX_ENCODED_SIZE = 256L * 1024 * 1024;
    private static final Set<String> FORMATS = Set.of("mp4", "m4v", "mov", "mkv", "webm", "avi", "mp3", "m4a",
            "ogg", "oga", "opus", "wav", "flac", "aac", "aiff", "aif", "wma", "alac", "m4b", "mp2", "amr");

    record Progress(int current, int total) {}
    record Result(List<MusicLibrary.Track> tracks, int failed, boolean capped, String error, String example) {}
    private record Metadata(String title, String artist, String album, String lyrics, int coverStream) {}

    static Result run(List<Path> paths, Consumer<Progress> progress) {
        Set<Path> files = new LinkedHashSet<>();
        int[] failures = {0};
        for (Path path : paths) {
            if (files.size() >= MAX_FILES) break;
            try {
                Path absolute = path.toAbsolutePath().normalize();
                if (Files.isDirectory(absolute, LinkOption.NOFOLLOW_LINKS)) {
                    Files.walkFileTree(absolute, new SimpleFileVisitor<>() {
                        @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                            if (attrs.isRegularFile() && supported(file)) files.add(file);
                            return files.size() >= MAX_FILES ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                        }
                        @Override public FileVisitResult visitFileFailed(Path file, IOException error) {
                            failures[0]++;
                            return FileVisitResult.CONTINUE;
                        }
                    });
                } else if (Files.isRegularFile(absolute, LinkOption.NOFOLLOW_LINKS) && supported(absolute)) {
                    files.add(absolute);
                } else failures[0]++;
            } catch (IOException | RuntimeException e) {
                failures[0]++;
                MusicLibrary.LOG.warn("Could not scan {} for music", path, e);
            }
        }
        if (files.isEmpty()) return new Result(List.of(), failures[0], false, "custommusic.no_files", null);
        boolean capped = files.size() >= MAX_FILES;
        try { Files.createDirectories(MusicLibrary.MEDIA); }
        catch (IOException e) {
            MusicLibrary.LOG.warn("Could not create local music folder", e);
            return new Result(List.of(), failures[0], capped, "custommusic.storage_write", null);
        }
        try (var tools = MediaTools.open()) {
            List<Path> ordered = files.stream().sorted(Comparator.comparing(p -> p.toString().toLowerCase(Locale.ROOT))).toList();
            List<MusicLibrary.Track> tracks = new ArrayList<>();
            String example = null;
            for (int i = 0; i < ordered.size() && !Thread.currentThread().isInterrupted(); i++) {
                Path file = ordered.get(i);
                progress.accept(new Progress(i + 1, ordered.size()));
                try { tracks.add(convert(tools, file)); }
                catch (IOException | RuntimeException e) {
                    failures[0]++;
                    if (example == null) example = display(file.getFileName().toString());
                    MusicLibrary.LOG.warn("Could not import {}", file, e);
                }
            }
            return new Result(List.copyOf(tracks), failures[0], capped, null, example);
        } catch (IOException e) {
            MusicLibrary.LOG.warn("FFmpeg tools unavailable", e);
            return new Result(List.of(), failures[0], capped, "custommusic.no_ffmpeg", null);
        }
    }

    private static MusicLibrary.Track convert(MediaTools tools, Path input) throws IOException {
        String id = UUID.randomUUID().toString();
        Path sound = MusicLibrary.soundPath(id);
        Path cover = MusicLibrary.MEDIA.resolve(id + ".png");
        Path tmp = Files.createTempFile(MusicLibrary.MEDIA, "import-", ".ogg");
        Path tmpCover = null;
        boolean success = false;
        try {
            String file = input.toString();
            Metadata metadata = metadata(tools, input);
            tools.encode(1200, "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
                    "-protocol_whitelist", "file", "-i", file, "-map", "0:a:0", "-vn", "-sn", "-dn",
                    "-map_metadata", "-1", "-ac", "2", "-ar", "44100", "-c:a", tools.vorbisEncoder(), "-strict", "experimental", "-q:a", "5",
                    "-fs", Long.toString(MAX_ENCODED_SIZE), "-f", "ogg", tmp.toString());
            if (Files.size(tmp) >= MAX_ENCODED_SIZE - 65536) throw new IOException("Encoded music exceeds 256 MiB");
            double seconds = Double.parseDouble(tools.probe(30, "-v", "error", "-protocol_whitelist", "file",
                    "-show_entries", "format=duration", "-of", "default=noprint_wrappers=1:nokey=1", "-i", tmp.toString()).strip());
            if (!Double.isFinite(seconds) || seconds <= 0) throw new IOException("Invalid audio duration");
            boolean artwork = false;
            try {
                tmpCover = Files.createTempFile(MusicLibrary.MEDIA, "art-", ".png");
                if (metadata.coverStream() >= 0) artwork = extractCover(tools, input, "0:" + metadata.coverStream(), tmpCover);
                if (!artwork) for (Path candidate : companions(input, List.of("png", "jpg", "jpeg", "webp"), true)) {
                    if (extractCover(tools, candidate, "0:v:0", tmpCover)) { artwork = true; break; }
                }
                if (artwork) MusicLibrary.move(tmpCover, cover);
            } catch (IOException | RuntimeException e) {
                artwork = false;
                MusicLibrary.LOG.debug("Could not save cover from {}", input, e);
            }
            importLyrics(input, id, metadata.lyrics());
            MusicLibrary.move(tmp, sound);
            success = true;
            return new MusicLibrary.Track(id, metadata.title(), seconds, true, artwork, metadata.artist(), metadata.album());
        } finally {
            MusicLibrary.delete(tmp);
            MusicLibrary.delete(tmpCover);
            if (!success) {
                MusicLibrary.delete(sound);
                MusicLibrary.delete(cover);
                MusicLibrary.delete(MusicLibrary.Track.lyricsPath(id));
            }
        }
    }

    private static boolean extractCover(MediaTools tools, Path source, String map, Path output) {
        try {
            Files.deleteIfExists(output);
            tools.encode(30, "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
                    "-protocol_whitelist", "file", "-i", source.toString(), "-map", map,
                    "-frames:v", "1", "-filter_threads", "1", "-vf",
                    "scale=128:128:force_original_aspect_ratio=increase,crop=128:128,setsar=1",
                    "-c:v", "png", "-threads", "1", "-f", "image2", "-update", "1", output.toString());
            return Files.size(output) > 0;
        } catch (IOException e) {
            MusicLibrary.LOG.debug("Could not extract cover from {}", source, e);
            return false;
        }
    }

    private static void importLyrics(Path input, String id, String embedded) {
        Path temp = null;
        try {
            String text = embedded;
            for (Path candidate : companions(input, List.of("lrc", "txt"), false)) {
                try {
                    String sidecar = Lyrics.read(candidate);
                    if (Lyrics.parse(sidecar).size() > 0) { text = sidecar; break; }
                } catch (IOException e) { MusicLibrary.LOG.debug("Could not read {}", candidate, e); }
            }
            if (Lyrics.parse(text).size() > 0) {
                temp = Files.createTempFile(MusicLibrary.MEDIA, "lyrics-", ".tmp");
                Files.writeString(temp, text);
                MusicLibrary.move(temp, MusicLibrary.Track.lyricsPath(id));
            }
        } catch (IOException | RuntimeException e) { MusicLibrary.LOG.debug("Could not import lyrics from {}", input, e); }
        finally { MusicLibrary.delete(temp); }
    }

    private static List<Path> companions(Path input, List<String> extensions, boolean albumImages) throws IOException {
        String filename = input.getFileName().toString();
        String stem = filename.substring(0, filename.lastIndexOf('.'));
        List<String> stems = new ArrayList<>();
        stems.add(stem);
        if (albumImages) stems.addAll(List.of("cover", "folder", "front", "album"));
        var priority = new java.util.LinkedHashMap<String, Integer>();
        for (String base : stems) for (String ext : extensions) {
            String key = (base + "." + ext).toLowerCase(Locale.ROOT);
            priority.putIfAbsent(key, priority.size());
        }
        var matches = new java.util.TreeMap<Integer, Path>();
        try (var entries = Files.newDirectoryStream(input.getParent(), path ->
                priority.containsKey(path.getFileName().toString().toLowerCase(Locale.ROOT))
                        && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))) {
            for (Path entry : entries) {
                int rank = priority.get(entry.getFileName().toString().toLowerCase(Locale.ROOT));
                matches.merge(rank, entry, (a, b) -> a.compareTo(b) <= 0 ? a : b);
            }
        }
        return List.copyOf(matches.values());
    }

    private static Metadata metadata(MediaTools tools, Path file) {
        String filename = file.getFileName().toString();
        String title = display(filename.substring(0, filename.lastIndexOf('.')));
        int art = -1;
        String artist = null, album = null, lyrics = null;
        try {
            JsonObject root = JsonParser.parseString(tools.probe(30, "-v", "error",
                    "-protocol_whitelist", "file", "-show_entries", "format_tags:stream=index,codec_type:stream_tags:stream_disposition=attached_pic",
                    "-of", "json", "-i", file.toString())).getAsJsonObject();
            var tags = new java.util.HashMap<String, String>();
            JsonObject format = root.getAsJsonObject("format");
            if (format != null) addTags(tags, format.getAsJsonObject("tags"));
            var streams = root.getAsJsonArray("streams");
            boolean firstAudio = true;
            if (streams != null) for (var entry : streams) {
                JsonObject stream = entry.getAsJsonObject();
                if (firstAudio && stream.has("codec_type") && stream.get("codec_type").getAsString().equals("audio")) {
                    addTags(tags, stream.getAsJsonObject("tags"));
                    firstAudio = false;
                }
                JsonObject disposition = stream.getAsJsonObject("disposition");
                if (art < 0 && disposition != null && disposition.has("attached_pic") && disposition.get("attached_pic").getAsInt() == 1) {
                    art = stream.get("index").getAsInt();
                }
            }
            title = display(tags.getOrDefault("title", title));
            artist = display(tags.getOrDefault("artist", tags.getOrDefault("album_artist", "")));
            album = display(tags.getOrDefault("album", ""));
            for (String key : List.of("syncedlyrics", "synced_lyrics", "lyrics", "unsyncedlyrics", "unsynced_lyrics", "uslt")) {
                if (tags.containsKey(key)) { lyrics = tags.get(key); break; }
            }
        } catch (IOException | RuntimeException e) { MusicLibrary.LOG.debug("Could not read metadata from {}", file, e); }
        return new Metadata(title.isBlank() ? display(filename) : title, artist, album, lyrics, art);
    }

    private static void addTags(java.util.Map<String, String> target, JsonObject tags) {
        if (tags != null) for (var entry : tags.entrySet()) {
            if (entry.getValue().isJsonPrimitive()) {
                String key = entry.getKey().toLowerCase(Locale.ROOT);
                String value = entry.getValue().getAsString();
                if (!value.isBlank()) target.putIfAbsent(key, value);
            }
        }
    }

    private static String display(String value) {
        String clean = value.replaceAll("[\\p{Cc}\\p{Cf}]", " ").strip();
        return clean.codePointCount(0, clean.length()) <= 160 ? clean : clean.substring(0, clean.offsetByCodePoints(0, 160));
    }

    private static boolean supported(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 && FORMATS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }
}
