package cn.blockforge.generated.fabricfabricmp4mcfab;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Runs the real importer from the built JAR with the fixtures supplied by run-media-import-smoke.sh. */
class MediaImportSmoke {
    public static void main(String[] args) throws Exception {
        // Set the isolated game directory normally supplied by the launcher, without starting Minecraft.
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        var setGameDir = loader.getClass().getDeclaredMethod("setGameDir", Path.class);
        setGameDir.setAccessible(true);
        setGameDir.invoke(loader, Path.of("").toAbsolutePath());
        Path fixture = Path.of(args[0]);
        require(Files.notExists(MusicLibrary.ROOT), "Use an empty game directory");
        var progress = new ArrayList<MediaImporter.Progress>();
        var result = MediaImporter.run(List.of(fixture), progress::add);
        require(result.error() == null && !result.capped(), result.toString());
        require(result.failed() == 1 && "坏文件.mp3".equals(result.example()) && result.tracks().size() == 3,
                result.toString());
        require(progress.equals(List.of(new MediaImporter.Progress(1, 4), new MediaImporter.Progress(2, 4),
                new MediaImporter.Progress(3, 4), new MediaImporter.Progress(4, 4))), progress.toString());
        var song = track(result, "示例歌曲");
        require("自动测试".equals(song.artist()) && "测试专辑".equals(song.album()), "Missing music tags");
        requireCover(song);
        requireCover(track(result, "内嵌封面"));
        require(!track(result, "视频样本").artwork(), "A regular video frame must not be used as artwork");
        require(song.lyrics().size() == 1, "Missing lyrics");
        for (var track : result.tracks()) {
            var audio = MusicLibrary.soundPath(track.id());
            int duration = OggVorbis.duration(audio, Math.toIntExact(Files.size(audio)), 5000);
            require(duration >= 1000 && duration <= 1500, "Invalid Ogg Vorbis duration: " + duration);
        }
        var library = new MusicLibrary();
        require(library.change(() -> library.data.tracks.addAll(result.tracks())), "Cannot save library");
        var reopened = new MusicLibrary();
        reopened.load();
        require(reopened.data.tracks.equals(result.tracks()), "Cannot reload imported tracks");
        try (var entries = Files.list(MusicLibrary.ROOT)) {
            require(entries.map(p -> p.getFileName().toString()).allMatch(n -> n.equals("media") || n.equals("library.json")),
                    "Temporary tools or process logs were not removed");
        }
        System.out.println("离线导入通过：三首歌、内嵌和同名封面、歌词、曲库重读，以及跳过坏文件。");
    }

    private static MusicLibrary.Track track(MediaImporter.Result result, String title) {
        return result.tracks().stream().filter(t -> title.equals(t.title())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing track: " + title));
    }

    private static void requireCover(MusicLibrary.Track song) throws Exception {
        require(song.artwork(), "Missing artwork for " + song.title());
        var cover = ImageIO.read(song.coverPath().toFile());
        require(cover != null && cover.getWidth() == 128 && cover.getHeight() == 128, "Invalid artwork");
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
