package cn.blockforge.generated.fabricfabricmp4mcfab;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.floats.FloatConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.FloatSampleSource;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.util.Util;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class LocalPlaybackStream implements FloatSampleSource {
    private final JOrbisAudioStream stream;
    private final LocalMusicSound sound;
    private FloatArrayList first;
    private boolean closed;

    private LocalPlaybackStream(JOrbisAudioStream stream, LocalMusicSound sound) {
        this.stream = stream;
        this.sound = sound;
    }

    public static CompletableFuture<AudioStream> open(LocalMusicSound sound) {
        return CompletableFuture.supplyAsync(() -> {
            var remote = MusicLibrary.remoteSoundPath(sound.trackId);
            var path = Files.isRegularFile(remote) ? remote : MusicLibrary.soundPath(sound.trackId);
            LocalPlaybackStream result = null;
            try {
                if (sound.cancelled) throw new CancellationException();
                var in = Files.newInputStream(path);
                try { result = new LocalPlaybackStream(new JOrbisAudioStream(in), sound); }
                catch (IOException | RuntimeException e) {
                    try { in.close(); } catch (IOException suppressed) { e.addSuppressed(suppressed); }
                    throw e;
                }
                result.skip();
                if (!sound.prepare(result)) throw new CancellationException();
                return result;
            } catch (IOException | RuntimeException e) {
                if (result != null) try { result.close(); } catch (IOException suppressed) { e.addSuppressed(suppressed); }
                if (!(e instanceof CancellationException) && !sound.cancelled) {
                    MusicLibrary.LOG.warn("Could not stream local music {}", path, e);
                    Minecraft.getInstance().execute(() -> { if (!sound.cancelled) GeneratedMod.PLAYER.failed(sound.trackId); });
                }
                throw new CompletionException(e);
            }
        }, Util.nonCriticalIoPool());
    }

    private void skip() throws IOException {
        AudioFormat format = stream.getFormat();
        long samples = Math.round(sound.offset * format.getSampleRate()) * format.getChannels();
        if (samples == 0) return;
        first = new FloatArrayList();
        long[] remaining = {samples};
        FloatConsumer discard = value -> {
            if (remaining[0] > 0) remaining[0]--;
            else first.add(value);
        };
        while (remaining[0] > 0) {
            if (sound.cancelled) throw new CancellationException();
            if (!stream.readChunk(discard)) throw new IOException("Seek position is outside decoded audio");
        }
    }

    public boolean attach() { return sound.attach(this); }
    public void applyReverb(com.mojang.blaze3d.audio.Channel channel) {
        var position = sound.roomSample;
        if (!sound.cancelled && position != null) PhysicsReverb.apply(channel, position);
    }
    public boolean markPlaying() {
        if (sound.cancelled) return false;
        if (sound.audibleAt == 0) sound.audibleAt = System.nanoTime();
        return sound.paused;
    }
    @Override public AudioFormat getFormat() { return stream.getFormat(); }
    @Override public boolean readChunk(FloatConsumer consumer) throws IOException {
        if (sound.cancelled) return false;
        if (first != null) {
            for (int i = 0; i < first.size(); i++) consumer.accept(first.getFloat(i));
            first = null;
            return true;
        }
        return stream.readChunk(consumer);
    }
    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        stream.close();
    }
}
