package cn.blockforge.generated.fabricfabricmp4mcfab;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

final class DisplayConfig {
    private static final Path PATH = MusicLibrary.ROOT.resolve("player-ui.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static DisplayConfig current = new DisplayConfig();

    boolean showMenuButton = true;
    boolean receiveMusicShares = false;
    boolean receiveListenInvites = false;
    boolean showVinyl = true;
    boolean spinVinyl = true;
    boolean showAlbumArt = true;
    boolean showLyrics = true;
    boolean showHudLyrics = false;
    boolean showHudTrack = true;
    boolean showMiniWithoutTimedLyrics = false;
    boolean showHudCover = true;
    boolean showHudProgress = true;
    boolean showWorldLyrics = true;
    boolean worldLyricMotion = true;
    boolean worldLyricTyping = true;
    String worldLyricEffect = "SPARKLES";
    int worldLyricScale = 100;
    int worldLyricDistance = 32;
    boolean soundPhysicsMusic = false;
    boolean yieldToDango = true;
    String miniAnchor = "TOP_LEFT";
    int miniOffsetX = 0;
    int miniOffsetY = 0;
    int miniWidth = 132;
    boolean showImportNotes = true;
    String turntableSide = "LEFT";
    String playerAnchor = "CENTER";
    int playerOffsetX = 0;
    int playerOffsetY = 0;
    int playerWidth = 540;
    int playerHeight = 338;
    int miniHeight = 25;
    String buttonAnchor = "TOP_LEFT";
    int buttonOffsetX = 5;
    int buttonOffsetY = 5;
    String hudAnchor = "BOTTOM_CENTER";
    int hudOffsetX = 0;
    int hudOffsetY = -52;
    String accentColor = "#F1B363";
    String panelColor = "#342929";
    String lyricColor = "#FFF3D7";
    String lyricColorMode = "FIXED";
    java.util.Map<String, String> trackLyricColors = new java.util.LinkedHashMap<>();
    String worldLyricColor = "#FFF3D7";
    String worldLyricColorMode = "FOLLOW";
    java.util.Map<String, String> trackWorldLyricColors = new java.util.LinkedHashMap<>();
    java.util.Set<String> instrumentalTracks = new java.util.LinkedHashSet<>();
    boolean lyricBackground = true;
    int lyricOffsetMs = 0;

    static boolean reload() {
        try {
            if (Files.notExists(PATH)) return save(new DisplayConfig());
            try (var reader = Files.newBufferedReader(PATH)) {
                DisplayConfig next = GSON.fromJson(reader, DisplayConfig.class);
                if (next == null) throw new IOException("Empty player UI config");
                next.normalize();
                current = next;
                LyricPalette.clear();
                return true;
            }
        } catch (IOException | RuntimeException e) {
            MusicLibrary.LOG.warn("Could not read player UI config; keeping it untouched", e);
            return false;
        }
    }

    static boolean save(DisplayConfig next) {
        Path temp = null;
        try {
            next.normalize();
            Files.createDirectories(MusicLibrary.ROOT);
            temp = Files.createTempFile(MusicLibrary.ROOT, "player-ui-", ".tmp");
            Files.writeString(temp, GSON.toJson(next) + "\n");
            MusicLibrary.move(temp, PATH);
            current = next;
            return true;
        } catch (IOException | RuntimeException e) {
            MusicLibrary.LOG.warn("Could not save player UI config", e);
            return false;
        } finally {
            MusicLibrary.delete(temp);
        }
    }

    DisplayConfig copy() { return GSON.fromJson(GSON.toJsonTree(this), DisplayConfig.class); }
    int accent() { return decode(accentColor); }
    int panel() { return decode(panelColor); }
    int lyric(MusicLibrary.Track track) {
        String override = track == null ? null : trackLyricColors.get(track.id());
        if (override != null) return decode(override);
        if ("COVER".equals(lyricColorMode) && track != null && track.artwork()) {
            var cover = LyricPalette.cover(track);
            if (cover != null) return cover;
        }
        return decode(lyricColor);
    }
    int worldLyric(MusicLibrary.Track track) {
        String override = track == null ? null : trackWorldLyricColors.get(track.id());
        if (override != null) return decode(override);
        if ("FOLLOW".equals(worldLyricColorMode)) return lyric(track);
        if ("COVER".equals(worldLyricColorMode) && track != null && track.artwork()) {
            var cover = LyricPalette.cover(track);
            if (cover != null) return cover;
        }
        return worldLyricManual();
    }
    int worldLyricManual() { return decode(worldLyricColor); }
    boolean instrumental(MusicLibrary.Track track) { return track != null && instrumentalTracks.contains(track.id()); }
    static String hex(int rgb) { return String.format(Locale.ROOT, "#%06X", rgb & 0xffffff); }
    static int blend(int from, int to, double mix) {
        int result = 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            result |= (int) Math.round(a + (b - a) * mix) << shift;
        }
        return result;
    }

    private void normalize() {
        turntableSide = "RIGHT".equalsIgnoreCase(turntableSide) ? "RIGHT" : "LEFT";
        playerAnchor = Anchor.parse(playerAnchor, Anchor.CENTER).name();
        buttonAnchor = Anchor.parse(buttonAnchor, Anchor.TOP_LEFT).name();
        hudAnchor = Anchor.parse(hudAnchor, Anchor.BOTTOM_CENTER).name();
        miniAnchor = Anchor.parse(miniAnchor, Anchor.TOP_LEFT).name();
        miniWidth = Math.clamp(miniWidth, 70, 300);
        playerWidth = Math.clamp(playerWidth, 280, 920);
        playerHeight = Math.clamp(playerHeight, 185, 680);
        miniHeight = Math.clamp(miniHeight, 25, 90);
        lyricOffsetMs = Math.clamp(lyricOffsetMs, -60_000, 60_000);
        worldLyricEffect = LyricEffect.parse(worldLyricEffect).name();
        worldLyricScale = Math.clamp(worldLyricScale, 50, 160);
        worldLyricDistance = Math.clamp(worldLyricDistance, 20, 60);
        accentColor = color(accentColor, "#F1B363");
        panelColor = color(panelColor, "#342929");
        lyricColor = color(lyricColor, "#FFF3D7");
        lyricColorMode = "COVER".equalsIgnoreCase(lyricColorMode) ? "COVER" : "FIXED";
        if (trackLyricColors == null) trackLyricColors = new java.util.LinkedHashMap<>();
        trackLyricColors.entrySet().removeIf(e -> e.getKey() == null || e.getKey().isBlank() || color(e.getValue(), null) == null);
        worldLyricColor = color(worldLyricColor, "#FFF3D7");
        worldLyricColorMode = switch (worldLyricColorMode == null ? "" : worldLyricColorMode.toUpperCase(Locale.ROOT)) {
            case "FIXED" -> "FIXED";
            case "COVER" -> "COVER";
            default -> "FOLLOW";
        };
        if (trackWorldLyricColors == null) trackWorldLyricColors = new java.util.LinkedHashMap<>();
        trackWorldLyricColors.entrySet().removeIf(e -> e.getKey() == null || e.getKey().isBlank() || color(e.getValue(), null) == null);
        if (instrumentalTracks == null) instrumentalTracks = new java.util.LinkedHashSet<>();
        instrumentalTracks.removeIf(id -> id == null || id.isBlank());
    }

    private static String color(String value, String fallback) {
        return value != null && value.matches("#[0-9a-fA-F]{6}") ? value : fallback;
    }
    private static int decode(String color) { return 0xff000000 | Integer.parseInt(color.substring(1), 16); }

    enum LyricEffect {
        PLAIN, GLOW, SPARKLES;
        static LyricEffect parse(String value) {
            try { return valueOf(value.toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException | NullPointerException e) { return SPARKLES; }
        }
        LyricEffect next() { return values()[(ordinal() + 1) % values().length]; }
    }

    enum Anchor {
        TOP_LEFT(0, 0), TOP_CENTER(1, 0), TOP_RIGHT(2, 0),
        CENTER_LEFT(0, 1), CENTER(1, 1), CENTER_RIGHT(2, 1),
        BOTTOM_LEFT(0, 2), BOTTOM_CENTER(1, 2), BOTTOM_RIGHT(2, 2);

        private final int col, row;
        Anchor(int col, int row) { this.col = col; this.row = row; }
        static Anchor parse(String value, Anchor fallback) {
            try { return value == null ? fallback : valueOf(value.strip().toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException e) { return fallback; }
        }
        int x(int screen, int content, int margin, int offset) { return place(screen, content, margin, offset, col); }
        int y(int screen, int content, int margin, int offset) { return place(screen, content, margin, offset, row); }
        private static int place(int screen, int content, int margin, int offset, int axis) {
            int room = Math.max(0, screen - content);
            int inset = Math.min(margin, room / 2);
            int start = axis == 0 ? inset : axis == 2 ? room - inset : room / 2;
            return (int) Math.clamp((long) start + offset, inset, room - inset);
        }
    }
}
