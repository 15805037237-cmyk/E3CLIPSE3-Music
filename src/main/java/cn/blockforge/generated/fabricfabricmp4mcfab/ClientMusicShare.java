package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicNet.*;

final class ClientMusicShare {
    record Row(Track track, boolean owned, boolean published) {}
    record Incoming(UUID id, int mode, String sender, Track track, long expires) {}
    private record Prepared(UUID id, MusicLibrary.Track track, long expires) {}
    private record Expected(UUID token, UUID track, int mode, long expires) {}
    private static final class Uploading {
        final String localId;
        final long expires = deadline(620);
        byte[] bytes;
        UUID token;
        int offset, pace, acknowledged;
        Uploading(String localId) { this.localId = localId; }
    }
    private static final class Receiving {
        final UUID id;
        final Track track;
        final int mode;
        final byte[] bytes;
        int offset;
        Receiving(UUID id, Track track, int mode) {
            this.id = id; this.track = track; this.mode = mode; bytes = new byte[track.bytes()];
        }
    }

    static int flags, maxBytes, maxSeconds, page, count;
    private static int inviteDistance = 6;
    static int revision;
    static Component status = msg("offline");
    static Incoming pending;
    static List<Row> rows = List.of();
    static Track selected;
    private static final ArrayList<Row> building = new ArrayList<>();
    private static final Map<String, Track> aliases = new HashMap<>();
    private static Uploading upload;
    private static Receiving download;
    private static Expected expected;
    private static Prepared prepared;
    private static MusicLibrary.Track remote;
    private static boolean validating, joining;
    private static int connection, sentPreferences;
    private static long startAt, lastRequest;

    static void register() {
        purgeCache();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> { reset(); joining = true; });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientPlayNetworking.registerGlobalReceiver(Reply.TYPE, (reply, context) -> receive(context.client(), reply));
    }
    static void tick(Minecraft client) {
        if (joining && client.player != null) {
            joining = false;
            if (ClientPlayNetworking.canSend(Request.TYPE)) {
                status = msg("connecting"); revision++;
                sentPreferences = preferences();
                send(req(HELLO, ZERO, sentPreferences));
            }
        }
        int prefs = preferences();
        if (has(ENABLED) && prefs != sentPreferences) {
            sentPreferences = prefs;
            send(req(PREF, ZERO, prefs));
        }
        long now = System.nanoTime();
        if (pending != null && (!pref(pending.mode() == SHARE ? SHARES : LISTENS))) answer(false);
        if (pending != null && now > pending.expires()) { pending = null; setStatus(client, "expired", false); }
        if (upload != null && now > upload.expires) { upload = null; setStatus(client, "transfer_failed", true); }
        if (expected != null && now > expected.expires()) { expected = null; download = null; setStatus(client, "transfer_failed", true); }
        if (prepared != null && now > prepared.expires()) { discardPrepared(); setStatus(client, "expired", true); }
        if (prepared != null && startAt != 0 && now >= startAt && client.level != null) {
            MusicLibrary.Track track = prepared.track();
            prepared = null; startAt = 0;
            play(track);
            setStatus(client, "started", true);
        }
        var u = upload;
        if (u != null && u.token != null && u.bytes != null && u.offset == u.acknowledged)
            for (int i = 0; i < u.pace && u.bytes != null && u.offset < u.bytes.length; i++) {
                int end = Math.min(u.bytes.length, u.offset + CHUNK);
                send(new Request(DATA, u.token, ZERO, u.offset, 0, "", java.util.Arrays.copyOfRange(u.bytes, u.offset, end)));
                u.offset = end;
                if (end == u.bytes.length) u.bytes = null;
            }
    }
    private static void reset() {
        connection++;
        flags = maxBytes = maxSeconds = count = page = 0; lastRequest = 0; joining = false;
        pending = null; expected = null; download = null; upload = null; selected = null;
        rows = List.of(); building.clear(); aliases.clear(); discardPrepared();
        if (remote != null) {
            GeneratedMod.PLAYER.stopRemote();
            GeneratedMod.PLAYER.deleteLater(remote);
            remote = null;
        }
        status = msg("offline"); revision++;
    }
    static boolean has(int flag) { return (flags & flag) != 0; }
    static boolean busy() { return upload != null || expected != null || validating || prepared != null; }
    static boolean uploadable(MusicLibrary.Track track) { return track != null && has(UPLOADS) && has(VORBIS) && !busy(); }
    static void page(int number) {
        if (has(ENABLED) && rateLimit()) send(req(LIST, ZERO, number));
    }
    static void get(Track song) {
        if (!has(ENABLED) || busy() || song == null || !rateLimit()) return;
        expected = new Expected(ZERO, song.id(), LIBRARY, deadline(620)); revision++;
        send(req(GET, song.id(), LIBRARY));
    }
    static void remove(Track song) { if (has(ENABLED) && song != null) send(req(REMOVE, song.id(), 0)); }
    static void upload(Minecraft client, MusicLibrary.Track song, boolean published) {
        if (!uploadable(song) || published && !has(LIBRARY_ON) || !published && !has(SHARES) && !has(LISTENS)) return;
        if (song.seconds() > maxSeconds + 0.01) { setStatus(client, "upload_rules", true); return; }
        var u = new Uploading(song.id());
        upload = u; setStatus(client, "uploading", false);
        int limit = maxBytes;
        Thread.ofVirtual().name("music-upload-read").start(() -> {
            byte[] bytes = null;
            try (var in = Files.newInputStream(MusicLibrary.soundPath(song.id()))) {
                var b = in.readNBytes(limit + 1);
                if (b.length > 0 && b.length <= limit) bytes = b;
            } catch (IOException ignored) { }
            byte[] result = bytes;
            client.execute(() -> {
                if (upload != u) return;
                if (result == null) { upload = null; setStatus(client, "upload_rules", true); return; }
                u.bytes = result;
                String title = clean(song.title());
                if (title.isEmpty()) title = "♪";
                send(new Request(UPLOAD, ZERO, ZERO, result.length, published ? 1 : 0, title, EMPTY));
            });
        });
    }
    static void offer(Minecraft client, Track song, UUID target, int mode) {
        if (!has(mode == LISTEN ? LISTENS : SHARES) || busy() || song == null) return;
        if (mode == LISTEN) { expected = new Expected(ZERO, song.id(), LISTEN, deadline(800)); revision++; }
        send(new Request(OFFER, song.id(), target, mode, 0, "", EMPTY));
    }
    static void inviteLookedAt(Minecraft client) {
        if (client.player == null || !client.player.isShiftKeyDown() || !has(LISTENS)) return;
        var looking = ProjectileUtil.getHitResultOnViewVector(client.player, e -> e instanceof Player && !e.isSpectator(), inviteDistance);
        if (!(looking instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player target)) {
            setStatus(client, "look_at_player", true); return;
        }
        var playing = GeneratedMod.PLAYER.playing();
        Track playingOnServer = playing == null ? null : aliases.get(playing.id());
        Track song = playingOnServer != null ? playingOnServer : selected;
        if (song == null) { setStatus(client, "upload_first", true); return; }
        offer(client, song, target.getUUID(), LISTEN);
    }
    static Track alias(MusicLibrary.Track track) { return track == null ? null : aliases.get(track.id()); }
    static void answer(boolean accept) {
        var i = pending;
        if (i == null || accept && busy()) return;
        pending = null; revision++;
        if (accept) { expected = new Expected(i.id(), i.track().id(), i.mode(), deadline(620)); status = msg("downloading"); }
        send(req(ANSWER, i.id(), accept ? 1 : 0));
    }
    static boolean pref(int which) { return (preferences() & which) != 0; }
    private static int preferences() {
        var c = DisplayConfig.current;
        return (c.receiveMusicShares ? SHARES : 0) | (c.receiveListenInvites ? LISTENS : 0);
    }
    static void toggle(Minecraft client, int which) {
        var next = DisplayConfig.current.copy();
        if (which == SHARES) next.receiveMusicShares = !next.receiveMusicShares;
        else next.receiveListenInvites = !next.receiveListenInvites;
        if (!DisplayConfig.save(next)) { setStatus(client, "storage_error", false); return; }
        if (pending != null && !pref(pending.mode() == SHARE ? SHARES : LISTENS)) answer(false);
        revision++;
    }

    private static void receive(Minecraft client, Reply r) {
        switch (r.op()) {
            case RULES -> {
                flags = r.a(); maxBytes = Math.clamp(r.b(), 0, MAX_FILE);
                inviteDistance = (int) Math.clamp(r.id().getLeastSignificantBits(), 1L, 12L);
                try { maxSeconds = Math.clamp(Integer.parseInt(r.text()), 1, 3600); }
                catch (NumberFormatException e) { maxSeconds = 0; }
                setStatus(client, has(ENABLED) ? "online" : "disabled", false);
                if (has(ENABLED)) page(0);
            }
            case NOTICE -> {
                switch (r.text()) {
                    case "upload_done" -> {
                        if (upload != null && r.track() != null && r.track().valid() && r.id().equals(upload.token)) {
                            aliases.put(upload.localId, r.track()); selected = r.track();
                        }
                        upload = null; page(0);
                    }
                    case "upload_rules", "upload_quota", "upload_busy", "invalid_ogg" -> upload = null;
                    case "storage_error" -> { if (r.id().equals(ZERO)) upload = null; }
                    case "removed" -> {
                        aliases.values().removeIf(track -> track.id().equals(r.id()));
                        if (selected != null && selected.id().equals(r.id())) selected = null;
                        page(page);
                    }
                    case "unavailable", "invite_unavailable", "invite_busy" -> {
                        if (expected != null && expected.token().equals(ZERO)) { expected = null; download = null; }
                    }
                    case "transfer_failed" -> { if (r.id().equals(ZERO)) upload = null; }
                    default -> { }
                }
                if (r.a() == 1) {
                    if (pending != null && pending.id().equals(r.id())) pending = null;
                    if (expected != null && (expected.token().equals(r.id()) || expected.token().equals(ZERO) && expected.mode() == LISTEN)) {
                        expected = null; download = null;
                    }
                    if (prepared != null && prepared.id().equals(r.id())) discardPrepared();
                }
                setStatus(client, r.text(), true);
            }
            case PAGE_START -> { page = Math.max(0, r.a()); count = Math.clamp(r.b(), 0, ServerMusicConfig.HARD_TRACKS); building.clear(); }
            case ROW -> { if (building.size() < PAGE && r.track() != null && r.track().valid()) building.add(new Row(r.track(), r.a() == 1, r.b() == 1)); }
            case PAGE_END -> { rows = List.copyOf(building); revision++; }
            case UPLOAD_OK -> {
                if (upload != null && upload.token == null && upload.bytes != null && upload.bytes.length == r.a()) {
                    upload.token = r.id(); upload.pace = Math.clamp(r.b(), 1, 8);
                }
            }
            case UPLOAD_ACK -> {
                if (upload != null && r.id().equals(upload.token) && r.a() == upload.offset) upload.acknowledged = r.a();
            }
            case OFFER_OK -> {
                if (r.a() == LISTEN && expected != null && expected.mode() == LISTEN && expected.token().equals(ZERO))
                    expected = new Expected(r.id(), expected.track(), LISTEN, deadline(Math.clamp(r.b(), 5, 180) + 620));
            }
            case INVITE -> {
                if ((r.a() != SHARE && r.a() != LISTEN) || !pref(r.a() == SHARE ? SHARES : LISTENS)
                        || pending != null || r.track() == null || !r.track().valid()) { send(req(ANSWER, r.id(), 0)); return; }
                pending = new Incoming(r.id(), r.a(), clean(r.text()), r.track(), deadline(Math.clamp(r.b(), 1, 180)));
                status = msg("invite_alert", pending.sender(), pending.track().title()); revision++;
                if (client.player != null) client.gui.getChat().addClientSystemMessage(status);
            }
            case FILE -> {
                if (expected == null || download != null || validating || r.track() == null || !r.track().valid()
                        || !expected.track().equals(r.track().id()) || expected.mode() != r.a()
                        || !expected.token().equals(ZERO) && !expected.token().equals(r.id())) return;
                expected = new Expected(r.id(), r.track().id(), r.a(), deadline(620));
                download = new Receiving(r.id(), r.track(), r.a());
                setStatus(client, "downloading", false);
            }
            case PART -> {
                var d = download;
                if (d == null || !d.id.equals(r.id())) return;
                var data = r.data();
                if (d.offset != r.a() || data.length != Math.min(CHUNK, d.bytes.length - d.offset) || data.length == 0) {
                    failDownload(client, d); return;
                }
                System.arraycopy(data, 0, d.bytes, d.offset, data.length); d.offset += data.length;
                if (d.offset % (4 * CHUNK) == 0 && d.offset < d.bytes.length) send(req(FILE_ACK, d.id, d.offset));
            }
            case FILE_END -> {
                var d = download;
                if (d != null && d.id.equals(r.id())) {
                    if (d.offset != d.bytes.length) failDownload(client, d);
                    else finish(client, d);
                }
            }
            case START -> {
                if (prepared != null && prepared.id().equals(r.id()) && startAt == 0) {
                    startAt = System.nanoTime() + Math.clamp(r.a(), 1000, 10000) * 1_000_000L;
                    setStatus(client, "countdown", true);
                }
            }
            default -> { }
        }
    }
    private static void finish(Minecraft client, Receiving d) {
        int epoch = connection;
        download = null; validating = true;
        String id = UUID.randomUUID().toString();
        Path file = d.mode == SHARE ? MusicLibrary.soundPath(id) : MusicLibrary.remoteSoundPath(id);
        Thread.ofVirtual().name("music-download-verify").start(() -> {
            MusicLibrary.Track result = null;
            Path temp = null;
            try {
                Files.createDirectories(file.getParent());
                temp = Files.createTempFile(file.getParent(), "received-", ".tmp");
                Files.write(temp, d.bytes);
                int ms = OggVorbis.duration(temp, d.bytes.length, 3_600_000);
                if (ms != d.track.ms()) throw new IOException("Unexpected track duration");
                MusicLibrary.move(temp, file);
                result = new MusicLibrary.Track(id, d.track.title(), ms / 1000.0, d.mode != SHARE, false, null, null);
            } catch (IOException | RuntimeException e) { MusicLibrary.LOG.debug("Invalid or unreadable remote music", e); }
            finally { MusicLibrary.delete(temp); }
            var track = result;
            client.execute(() -> {
                validating = false;
                if (epoch != connection || expected == null || !expected.token().equals(d.id)) { MusicLibrary.delete(file); revision++; return; }
                expected = null;
                if (track == null) { failDownload(client, d); return; }
                aliases.put(id, d.track);
                if (d.mode == SHARE) {
                    if (!GeneratedMod.LIBRARY.change(() -> GeneratedMod.LIBRARY.data.tracks.add(track))) {
                        aliases.remove(id); MusicLibrary.delete(file); setStatus(client, "storage_error", true);
                    } else setStatus(client, "saved", true);
                } else if (d.mode == LISTEN) {
                    prepared = new Prepared(d.id, track, deadline(620));
                    send(req(READY, d.id, 1)); setStatus(client, "ready", true);
                } else { play(track); setStatus(client, "started", false); }
            });
        });
    }
    private static void play(MusicLibrary.Track track) {
        if (remote != null) { GeneratedMod.PLAYER.deleteLater(remote); aliases.remove(remote.id()); }
        remote = track;
        GeneratedMod.PLAYER.playRemote(track);
    }
    private static void failDownload(Minecraft client, Receiving d) {
        download = null; expected = null;
        if (d.mode == LISTEN) send(req(READY, d.id, 0));
        setStatus(client, "transfer_failed", true);
    }
    private static void discardPrepared() {
        if (prepared != null) {
            aliases.remove(prepared.track().id());
            MusicLibrary.delete(MusicLibrary.remoteSoundPath(prepared.track().id()));
        }
        prepared = null; startAt = 0;
    }
    private static void purgeCache() {
        try {
            if (Files.notExists(MusicLibrary.REMOTE)) return;
            try (var found = Files.list(MusicLibrary.REMOTE)) {
                found.filter(p -> {
                    String name = p.getFileName().toString();
                    return name.endsWith(".ogg") && MusicLibrary.validId(name.substring(0, name.length() - 4))
                            || name.startsWith("received-") && name.endsWith(".tmp");
                }).forEach(MusicLibrary::delete);
            }
        } catch (IOException e) { MusicLibrary.LOG.debug("Could not clean music cache", e); }
    }
    private static boolean rateLimit() {
        long now = System.nanoTime();
        if (now < lastRequest) return false;
        lastRequest = now + 1_100_000_000L;
        return true;
    }
    private static long deadline(int seconds) { return System.nanoTime() + seconds * 1_000_000_000L; }
    private static void send(Request r) { if (ClientPlayNetworking.canSend(Request.TYPE)) ClientPlayNetworking.send(r); }
    private static void setStatus(Minecraft client, String key, boolean chat) {
        status = msg(key); revision++;
        if (chat && client.player != null) client.gui.getChat().addClientSystemMessage(status);
    }
    static Component msg(String key, Object... args) { return Component.translatable("custommusic.net." + key, args); }
}
