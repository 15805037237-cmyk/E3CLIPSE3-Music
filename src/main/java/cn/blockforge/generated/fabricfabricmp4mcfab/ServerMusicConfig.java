package cn.blockforge.generated.fabricfabricmp4mcfab;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

final class ServerMusicConfig {
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    static final int MIB = 1024 * 1024;
    static final int HARD_TRACKS = 2000;
    boolean enabled = true;
    boolean allowInLanWorlds = false;
    boolean uploads = true;
    boolean serverLibrary = true;
    boolean directShares = true;
    boolean listenTogether = true;
    List<String> allowedFormats = List.of("ogg-vorbis");
    int maxSongMiB = 8;
    int maxSongSeconds = 900;
    int maxStorageMiB = 256;
    int maxTracks = 120;
    int maxTracksPerPlayer = 12;
    int maxConcurrentUploads = 3;
    int maxConcurrentDownloads = 6;
    int chunksPerTick = 4;
    int uploadCooldownSeconds = 12;
    int inviteCooldownSeconds = 5;
    int inviteExpirySeconds = 30;
    int transferTimeoutSeconds = 120;
    int inviteDistance = 6;
    int startDelayMs = 1800;

    static java.nio.file.Path path() { return FabricLoader.getInstance().getConfigDir().resolve("custom-music-server.json"); }

    static ServerMusicConfig load() {
        var path = path();
        try {
            if (Files.notExists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(path, JSON.toJson(new ServerMusicConfig()));
            }
            if (Files.size(path) > 65536) throw new IOException("Music config is too large");
            try (var reader = Files.newBufferedReader(path)) {
                var c = JSON.fromJson(reader, ServerMusicConfig.class);
                if (c == null) throw new IOException("Empty music config");
                c.maxSongMiB = Math.clamp(c.maxSongMiB, 1, MusicNet.MAX_FILE / MIB);
                c.maxSongSeconds = Math.clamp(c.maxSongSeconds, 1, 3600);
                c.maxStorageMiB = Math.clamp(c.maxStorageMiB, 1, 16384);
                c.maxTracks = Math.clamp(c.maxTracks, 1, HARD_TRACKS);
                c.maxTracksPerPlayer = Math.clamp(c.maxTracksPerPlayer, 1, c.maxTracks);
                c.maxConcurrentUploads = Math.clamp(c.maxConcurrentUploads, 1, 4);
                c.maxConcurrentDownloads = Math.clamp(c.maxConcurrentDownloads, 2, 8);
                c.chunksPerTick = Math.clamp(c.chunksPerTick, 1, 8);
                c.uploadCooldownSeconds = Math.clamp(c.uploadCooldownSeconds, 1, 3600);
                c.inviteCooldownSeconds = Math.clamp(c.inviteCooldownSeconds, 1, 60);
                c.inviteExpirySeconds = Math.clamp(c.inviteExpirySeconds, 5, 180);
                c.transferTimeoutSeconds = Math.clamp(c.transferTimeoutSeconds, 30, 600);
                c.inviteDistance = Math.clamp(c.inviteDistance, 1, 12);
                c.startDelayMs = Math.clamp(c.startDelayMs, 1000, 10000);
                return c;
            }
        } catch (IOException | RuntimeException e) {
            ServerMusic.LOG.warn("Invalid server music configuration; multiplayer music is disabled until restart", e);
            var off = new ServerMusicConfig();
            off.enabled = false;
            return off;
        }
    }

    boolean vorbis() { return allowedFormats != null && allowedFormats.contains("ogg-vorbis"); }
    int maxBytes() { return maxSongMiB * MIB; }
    long maxStorage() { return (long) maxStorageMiB * MIB; }
}
