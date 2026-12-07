package cn.blockforge.generated.fabricfabricmp4mcfab;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

/** Client-side FFmpeg tools, unpacked only while a batch is being imported. */
final class MediaTools implements AutoCloseable {
    private final String ffmpeg, ffprobe;
    private final Path temporaryDir;
    private String vorbisEncoder;

    private MediaTools(String ffmpeg, String ffprobe, Path temporaryDir) {
        this.ffmpeg = ffmpeg;
        this.ffprobe = ffprobe;
        this.temporaryDir = temporaryDir;
    }

    static MediaTools open() throws IOException {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        String platform = platform(os, arch);
        String suffix = os.startsWith("windows") ? ".exe" : "";
        String ffmpegName = "ffmpeg" + suffix, ffprobeName = "ffprobe" + suffix;
        Path bin = MusicLibrary.ROOT.resolve("bin").toAbsolutePath();
        Path localFfmpeg = bin.resolve(ffmpegName), localFfprobe = bin.resolve(ffprobeName);
        IOException localError = null;
        if (Files.isRegularFile(localFfmpeg) && Files.isRegularFile(localFfprobe)) {
            try { return new MediaTools(localFfmpeg.toString(), localFfprobe.toString(), null).check(); }
            catch (IOException e) {
                if (Thread.currentThread().isInterrupted()) throw e;
                localError = e;
                MusicLibrary.LOG.warn("Could not use manually installed media tools", e);
            }
        }
        IOException embeddedError = null;
        if (platform != null && MediaTools.class.getResource(resource(platform, ffmpegName)) != null
                && MediaTools.class.getResource(resource(platform, ffprobeName)) != null) {
            Path dir = null;
            try {
                dir = Files.createTempDirectory(MusicLibrary.ROOT, "media-tools-").toAbsolutePath();
                unpack(dir, platform, ffmpegName, suffix.isEmpty());
                unpack(dir, platform, ffprobeName, suffix.isEmpty());
                return new MediaTools(dir.resolve(ffmpegName).toString(), dir.resolve(ffprobeName).toString(), dir).check();
            } catch (IOException e) {
                if (dir != null) {
                    MusicLibrary.delete(dir.resolve(ffmpegName));
                    MusicLibrary.delete(dir.resolve(ffprobeName));
                    MusicLibrary.delete(dir);
                }
                if (Thread.currentThread().isInterrupted()) throw e;
                embeddedError = e;
                MusicLibrary.LOG.warn("Could not use bundled media tools for {}", platform, e);
            }
        }
        try { return new MediaTools(ffmpegName, ffprobeName, null).check(); }
        catch (IOException e) {
            if (embeddedError != null) e.addSuppressed(embeddedError);
            if (localError != null) e.addSuppressed(localError);
            throw e;
        }
    }

    static String platform(String os, String arch) {
        return switch (arch) {
            case "amd64", "x86_64" -> os.startsWith("windows") ? "windows-x86_64" : os.equals("linux") ? "linux-x86_64" : null;
            case "aarch64", "arm64" -> os.equals("linux") ? "linux-aarch64" : null;
            default -> null;
        };
    }

    private static String resource(String platform, String name) {
        return "/custommusic/native/" + platform + "/" + name + ".gz";
    }

    private static void unpack(Path directory, String platform, String name, boolean unix) throws IOException {
        Path file = directory.resolve(name);
        try (var raw = MediaTools.class.getResourceAsStream(resource(platform, name))) {
            if (raw == null) throw new IOException("Bundled tool not found: " + name);
            try (var compressed = new GZIPInputStream(raw)) { Files.copy(compressed, file); }
        }
        if (unix && !file.toFile().setExecutable(true, true)) throw new IOException("Could not make executable: " + file);
    }

    private MediaTools check() throws IOException {
        try {
            String encoders = encode(10, "-hide_banner", "-encoders");
            if (hasEncoder(encoders, "libvorbis")) vorbisEncoder = "libvorbis";
            else if (hasEncoder(encoders, "vorbis")) vorbisEncoder = "vorbis";
            else throw new IOException("FFmpeg does not have a Vorbis encoder");
            probe(10, "-version");
            return this;
        } catch (IOException e) { close(); throw e; }
    }

    private static boolean hasEncoder(String listing, String name) {
        return listing.lines().anyMatch(line -> {
            var fields = line.strip().split("\\s+", 3);
            return fields.length >= 2 && fields[0].length() == 6 && fields[0].charAt(0) == 'A' && fields[1].equals(name);
        });
    }

    String vorbisEncoder() { return vorbisEncoder; }
    String encode(int seconds, String... args) throws IOException { return run(ffmpeg, seconds, args); }
    String probe(int seconds, String... args) throws IOException { return run(ffprobe, seconds, args); }

    private static String run(String executable, int seconds, String... args) throws IOException {
        var command = new ArrayList<String>();
        command.add(executable);
        command.addAll(List.of(args));
        Path output = Files.createTempFile(MusicLibrary.ROOT, "ffmpeg-", ".log");
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile()).start();
            try {
                process.getOutputStream().close();
                if (!process.waitFor(seconds, TimeUnit.SECONDS)) throw new IOException(executable + " timed out");
                String text;
                try (var in = Files.newInputStream(output)) { text = new String(in.readNBytes(131072), StandardCharsets.UTF_8); }
                if (process.exitValue() != 0) throw new IOException(executable + " failed: " + text.substring(0, Math.min(2000, text.length())).strip());
                return text;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(executable + " interrupted", e);
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                    try { process.waitFor(2, TimeUnit.SECONDS); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
            }
        } finally { MusicLibrary.delete(output); }
    }

    @Override public void close() {
        if (temporaryDir == null) return;
        MusicLibrary.delete(Path.of(ffmpeg));
        MusicLibrary.delete(Path.of(ffprobe));
        MusicLibrary.delete(temporaryDir);
    }
}
