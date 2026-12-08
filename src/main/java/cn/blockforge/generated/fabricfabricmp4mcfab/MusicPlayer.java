package cn.blockforge.generated.fabricfabricmp4mcfab;

import cn.blockforge.generated.fabricfabricmp4mcfab.mixin.SoundEngineAccessor;
import cn.blockforge.generated.fabricfabricmp4mcfab.mixin.SoundManagerAccessor;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import java.util.Objects;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

final class MusicPlayer {
    private static final double FADE = 2.0;
    private final MusicLibrary library;
    private final Set<String> broken = new HashSet<>();
    private final Map<String, SceneShuffle> sceneShuffles = new HashMap<>();
    private final Map<MusicLibrary.Track, Long> pendingDeletes = new HashMap<>();
    private long revision = -1;
    private long retry;
    private long recheck;
    private long structureRevision = -1;
    private net.minecraft.world.phys.Vec3 roomSample;
    private long nextRoomSample;
    private MusicScenes.Context scene;
    private MusicScenes.Phase phase = MusicScenes.Phase.WAITING;
    private String rule;
    private List<MusicLibrary.Track> pool = List.of();
    private Voice current;
    private Voice outgoing;
    private int step;
    private String request;
    private MusicLibrary.Track remoteRequest;
    private boolean stopRemote;
    private String remoteId;
    private String manualId;
    private String previousId;
    private boolean paused;
    private long pausedAt;
    private boolean yielding;
    private Seek seek;
    private Checkpoint checkpoint;
    private record Seek(Voice voice, double seconds) {}
    private record Checkpoint(Voice voice, double seconds) {}

    void beforeAudioReload() {
        if (current == null || current.sound.cancelled) return;
        long now = System.nanoTime();
        checkpoint = new Checkpoint(current, position(current, now));
        current.sound.cancel();
        if (outgoing != null) outgoing.sound.cancel();
        outgoing = null;
        retry = now;
    }

    private static final class Voice {
        final MusicLibrary.Track track;
        final LocalMusicSound sound;
        final Lyrics lyrics;
        long pauseTime;
        final double fadeIn;
        long ended;
        double fadeOut;
        float initial = 1;
        float gain;
        boolean suspended;

        Voice(MusicLibrary.Track track, double offset, double fadeIn, boolean paused, Lyrics lyrics) {
            this.track = track;
            this.sound = new LocalMusicSound(track.id(), offset, paused);
            this.lyrics = lyrics;
            this.fadeIn = fadeIn;
        }

        double age(long now) {
            long started = sound.audibleAt;
            return started == 0 ? 0 : Math.max(0, time(now, started) - pauseTime / 1_000_000_000.0);
        }
    }

    MusicPlayer(MusicLibrary library) { this.library = library; }

    MusicLibrary.Track playing() { return current == null ? null : current.track; }
    double elapsed() { return current == null ? 0 : position(current, System.nanoTime()); }
    private double position(Voice voice, long now) {
        if (checkpoint != null && checkpoint.voice() == voice) return checkpoint.seconds();
        return Math.min(voice.track.seconds(), voice.sound.offset + voice.age(paused ? pausedAt : now));
    }
    boolean paused() { return paused; }
    boolean hasStarted() { return current != null && checkpoint == null && current.sound.audibleAt != 0; }
    boolean yielding() { return yielding; }
    Object seekTarget() { return current; }
    void seek(Object target, double seconds) {
        if (current != null && current == target && Double.isFinite(seconds)) seek = new Seek(current, seconds);
    }
    Lyrics lyrics() { return current == null ? Lyrics.EMPTY : current.lyrics; }
    void next() { step = 1; }
    void previous() { step = -1; }
    void play(MusicLibrary.Track track) { if (track.enabled()) request = track.id(); }
    void playRemote(MusicLibrary.Track track) { stopRemote = false; remoteRequest = track; }
    void stopRemote() { stopRemote = true; remoteRequest = null; }
    void togglePause() {
        if (current == null) { next(); return; }
        long now = System.nanoTime();
        if (paused) {
            long started = current.sound.audibleAt;
            if (started != 0) current.pauseTime += Math.max(0, now - Math.max(started, pausedAt));
        } else pausedAt = now;
        paused = !paused;
        current.sound.paused = paused;
    }
    void deleteLater(MusicLibrary.Track track) { pendingDeletes.put(track, System.nanoTime() + 4_000_000_000L); }
    void failed(String id) { broken.add(id); revision = -1; }

    boolean tick(Minecraft client) {
        long now = System.nanoTime();
        pendingDeletes.entrySet().removeIf(entry -> {
            if (now - entry.getValue() < 0) return false;
            MusicLibrary.deleteMedia(entry.getKey());
            return true;
        });
        SoundManager sounds = client.getSoundManager();
        var nextPhase = MusicScenes.phase(client, phase);
        boolean phaseChanged = nextPhase != phase;
        phase = nextPhase;
        yielding = DangoCompatibility.ownsMusic();
        if (phaseChanged || phase == MusicScenes.Phase.WAITING || yielding) {
            stop(sounds, current);
            stop(sounds, outgoing);
            current = outgoing = null;
            request = remoteId = manualId = previousId = null;
            if (phase == MusicScenes.Phase.MENU || yielding) remoteRequest = null;
            seek = null;
            checkpoint = null;
            step = 0;
            paused = false;
            stopRemote = false;
            retry = now;
            scene = null;
        }
        if (yielding) return false;
        // Own the vanilla tick during loading too, so it cannot fall back to the title track.
        if (phase == MusicScenes.Phase.WAITING) return true;
        MusicLibrary.Track finished = null;
        if (current != null && ((checkpoint == null && !sounds.isActive(current.sound)) || broken.contains(current.track.id()))) {
            if (!broken.contains(current.track.id()) && position(current, now) >= current.track.seconds() - 0.3) {
                finished = current.track;
            }
            stop(sounds, current);
            current = null;
            paused = false;
        }
        if (outgoing != null && (paused || !sounds.isActive(outgoing.sound) || broken.contains(outgoing.track.id())
                || time(now, outgoing.ended) >= outgoing.fadeOut)) {
            stop(sounds, outgoing);
            outgoing = null;
        }
        var newScene = MusicScenes.current(client, library.data.replace && checkpoint == null);
        String previousRule = rule;
        boolean sceneChanged = !newScene.equals(scene);
        if (revision != library.revision || structureRevision != StructureMusic.revision || sceneChanged || now - recheck >= 0) {
            revision = library.revision;
            structureRevision = StructureMusic.revision;
            scene = newScene;
            recheck = now + 2_000_000_000L;
            refreshPool();
        }
        boolean ruleChanged = !Objects.equals(rule, previousRule);
        if (rule != null) {
            if (!MusicScenes.shuffled(library, rule)) sceneShuffles.remove(rule);
            else if (ruleChanged && current != null && !current.track.id().equals(remoteId) && indexOf(current.track, pool) >= 0)
                sceneShuffles.computeIfAbsent(rule, key -> new SceneShuffle()).played(current.track.id());
        }
        roomSample = PhysicsReverb.available() && StructureMusic.reverb(rule, DisplayConfig.current.soundPhysicsMusic)
                && client.player != null && client.level != null ? client.player.getEyePosition().add(0, 0.05, 0) : null;
        if (ruleChanged || !library.data.replace || manualId != null && !available(library.track(manualId))) manualId = null;

        if (stopRemote) {
            if (current != null && current.track.id().equals(remoteId)) retire(sounds, now, 0.15);
            remoteId = null;
            stopRemote = false;
        }
        boolean shared = current != null && current.track.id().equals(remoteId);
        boolean stay = current != null && (shared || current.track.id().equals(manualId)
                || (!ruleChanged || rule != null) && pool.stream().anyMatch(t -> t.id().equals(current.track.id())));
        MusicLibrary.Track requested = request == null || !library.data.replace ? null : library.track(request);
        request = null;
        MusicLibrary.Track incoming = remoteRequest;
        remoteRequest = null;
        Seek jump = seek;
        seek = null;
        if (incoming != null && Files.isRegularFile(MusicLibrary.remoteSoundPath(incoming.id()))) {
            if (start(sounds, incoming, now, 0.2, false)) {
                remoteId = incoming.id();
                manualId = null;
            }
        } else if (jump != null && jump.voice() == current && (stay || shared) && requested == null && step == 0) {
            double offset = Math.clamp(jump.seconds(), 0, Math.max(0, current.track.seconds() - 0.15));
            Voice candidate = new Voice(current.track, offset, 0.12, paused, current.lyrics);
            if (submit(sounds, candidate)) {
                stop(sounds, outgoing);
                stop(sounds, current);
                outgoing = null;
                current = candidate;
            }
        } else if (checkpoint != null && checkpoint.voice() == current && stay && !available(requested) && step == 0) {
            restore(sounds, now);
        } else if (shared && !available(requested) && step == 0) {
            // Explicitly selected server songs play once, independent of local shuffle and repeat.
        } else if (available(requested)) {
            if (startLocal(sounds, requested, now, FADE, !stay)) manualId = requested.id();
        } else if (step != 0 && library.data.replace) {
            var choices = pool.isEmpty() ? library.data.tracks.stream().filter(this::available).toList() : pool;
            if (!choices.isEmpty()) {
                var previous = current == null ? finished : current.track;
                MusicLibrary.Track target = step < 0 ? previousTrack(previous, choices) : nextTrack(previous, false, choices);
                if (startLocal(sounds, target, now, FADE, !stay)) manualId = pool.isEmpty() ? target.id() : null;
            }
        } else if (stay && paused) {
            // Keep the current voice and clock suspended until resume or a scene change.
        } else if (pool.isEmpty()) {
            if (current != null && !stay) retire(sounds, now, FADE);
            else if (current == null && finished != null && finished.id().equals(manualId) && library.data.repeat) {
                start(sounds, finished, now, FADE, false);
            }
        } else if (now - retry >= 0) {
            if (!stay) {
                MusicLibrary.Track previous = finished != null && !ruleChanged && indexOf(finished, pool) >= 0 ? finished : null;
                MusicLibrary.Track target = finished != null && finished.id().equals(manualId) && library.data.repeat
                        ? finished : nextTrack(previous, library.data.repeat, pool);
                if (startLocal(sounds, target, now, FADE, true) && !target.id().equals(manualId)) manualId = null;
            } else {
                double remaining = current.track.seconds() - position(current, now);
                double overlap = Math.min(FADE, current.track.seconds() / 3);
                if (remaining <= overlap && current.age(now) > overlap && outgoing == null) {
                    MusicLibrary.Track target = nextTrack(current.track, library.data.repeat, pool);
                    if (startLocal(sounds, target, now, Math.min(overlap, target.seconds() / 3), false)
                            && !target.id().equals(manualId)) manualId = null;
                }
            }
        } else if (!stay && current != null) {
            retire(sounds, now, FADE);
        }
        step = 0;
        if (checkpoint != null && checkpoint.voice() != current) checkpoint = null;
        if (current != null && checkpoint == null) {
            syncPause(sounds, current);
            syncReverb(sounds, current, now);
            current.gain = (float) Math.min(1, current.age(paused ? pausedAt : now) / current.fadeIn);
            current.sound.gain(current.gain);
        } else if (current == null) paused = false;
        if (outgoing != null) {
            outgoing.gain = outgoing.initial * (float) Math.max(0, 1 - time(now, outgoing.ended) / outgoing.fadeOut);
            outgoing.sound.gain(outgoing.gain);
        }
        return current != null || outgoing != null;
    }

    private void restore(SoundManager sounds, long now) {
        if (now - retry < 0) return;
        double offset = Math.clamp(checkpoint.seconds(), 0, Math.max(0, current.track.seconds() - 0.05));
        Voice candidate = new Voice(current.track, offset, 0.12, paused, current.lyrics);
        if (submit(sounds, candidate)) current = candidate;
        else retry = now + 250_000_000L;
    }

    private void refreshPool() {
        rule = null;
        pool = List.of();
        if (!library.data.replace) return;
        Map<String, MusicLibrary.Track> tracks = new HashMap<>();
        List<MusicLibrary.Track> active = new ArrayList<>();
        for (MusicLibrary.Track track : library.data.tracks) {
            if (available(track)) {
                tracks.put(track.id(), track);
                active.add(track);
            }
        }
        for (String key : scene.candidates()) {
            List<MusicLibrary.Track> ordered = new ArrayList<>();
            for (String id : MusicScenes.playlist(library, key)) {
                var track = tracks.get(id);
                if (track != null) ordered.add(track);
            }
            if (!ordered.isEmpty()) {
                rule = key;
                pool = ordered;
                return;
            }
        }
        if (library.data.shuffle) pool = active;
    }

    private boolean available(MusicLibrary.Track track) {
        return track != null && track.enabled() && !broken.contains(track.id()) && Files.isRegularFile(MusicLibrary.soundPath(track.id()));
    }

    private MusicLibrary.Track previousTrack(MusicLibrary.Track previous, List<MusicLibrary.Track> choices) {
        if ((rule == null || MusicScenes.shuffled(library, rule)) && previousId != null)
            for (var t : choices) if (t.id().equals(previousId)) return t;
        int index = indexOf(previous, choices);
        return choices.get(index < 0 ? choices.size() - 1 : Math.floorMod(index - 1, choices.size()));
    }

    private static int indexOf(MusicLibrary.Track track, List<MusicLibrary.Track> choices) {
        if (track != null) for (int i = 0; i < choices.size(); i++) if (choices.get(i).id().equals(track.id())) return i;
        return -1;
    }

    private MusicLibrary.Track nextTrack(MusicLibrary.Track previous, boolean repeat, List<MusicLibrary.Track> choices) {
        if (repeat && previous != null) return previous;
        int index = indexOf(previous, choices);
        if (rule != null) {
            if (!MusicScenes.shuffled(library, rule)) {
                sceneShuffles.remove(rule);
                return choices.get((index + 1) % choices.size());
            }
            var shuffle = sceneShuffles.computeIfAbsent(rule, key -> new SceneShuffle());
            String id = shuffle.next(choices.stream().map(MusicLibrary.Track::id).toList(),
                    index < 0 ? null : previous.id(), ThreadLocalRandom.current());
            return choices.stream().filter(track -> track.id().equals(id)).findFirst().orElseThrow();
        }
        if (pool.isEmpty()) return choices.get((index + 1) % choices.size());
        if (choices.size() == 1) return choices.getFirst();
        int random = ThreadLocalRandom.current().nextInt(choices.size() - (index >= 0 ? 1 : 0));
        return choices.get(index >= 0 && random >= index ? random + 1 : random);
    }

    private void syncPause(SoundManager sounds, Voice voice) {
        var engine = ((SoundManagerAccessor) sounds).custommusic$engine();
        var handle = ((SoundEngineAccessor) engine).custommusic$channels().get(voice.sound);
        if (handle == null) return;
        if (paused) handle.execute(Channel::pause);
        else if (voice.suspended) handle.execute(Channel::unpause);
        voice.suspended = paused;
    }

    private boolean startLocal(SoundManager sounds, MusicLibrary.Track track, long now, double fade, boolean retireOnFailure) {
        if (!start(sounds, track, now, fade, retireOnFailure)) return false;
        remoteId = null;
        if (rule != null && MusicScenes.shuffled(library, rule) && indexOf(track, pool) >= 0)
            sceneShuffles.computeIfAbsent(rule, key -> new SceneShuffle()).played(track.id());
        return true;
    }

    private boolean start(SoundManager sounds, MusicLibrary.Track track, long now, double fade, boolean retireOnFailure) {
        Voice candidate = new Voice(track, 0, Math.max(0.05, Math.min(fade, track.seconds() / 3)), false, track.lyrics());
        if (!submit(sounds, candidate)) {
            retry = now + 1_000_000_000L;
            if (retireOnFailure && current != null) retire(sounds, now, FADE);
            return false;
        }
        if (current != null) {
            if (!current.track.id().equals(track.id())) previousId = current.track.id();
            retire(sounds, now, fade);
        }
        paused = false;
        current = candidate;
        return true;
    }

    private void syncReverb(SoundManager sounds, Voice voice, long now) {
        var old = voice.sound.roomSample;
        if (old == null && roomSample == null) return;
        boolean changed = (old == null) != (roomSample == null);
        voice.sound.roomSample = roomSample;
        if (!changed && (paused || now - nextRoomSample < 0 || voice.sound.audibleAt == 0)) return;
        nextRoomSample = now + 1_000_000_000L;
        var engine = ((SoundManagerAccessor) sounds).custommusic$engine();
        var handle = ((SoundEngineAccessor) engine).custommusic$channels().get(voice.sound);
        if (handle != null) {
            var sample = roomSample;
            handle.execute(channel -> { if (!voice.sound.cancelled) PhysicsReverb.apply(channel, sample); });
        }
    }

    private boolean submit(SoundManager sounds, Voice voice) {
        voice.sound.roomSample = roomSample;
        nextRoomSample = System.nanoTime() + 1_000_000_000L;
        voice.sound.register();
        try { return sounds.play(voice.sound) != SoundEngine.PlayResult.NOT_STARTED; }
        finally { voice.sound.unregister(); }
    }

    private static void stop(SoundManager sounds, Voice voice) {
        if (voice == null) return;
        voice.sound.cancel();
        sounds.stop(voice.sound);
    }

    private void retire(SoundManager sounds, long now, double fade) {
        stop(sounds, outgoing);
        outgoing = current;
        current = null;
        if (paused || outgoing.sound.audibleAt == 0) {
            stop(sounds, outgoing);
            outgoing = null;
            paused = false;
            return;
        }
        outgoing.ended = now;
        outgoing.fadeOut = Math.max(0.05, fade);
        outgoing.initial = outgoing.gain;
    }

    private static double time(long now, long then) { return (now - then) / 1_000_000_000.0; }
}
