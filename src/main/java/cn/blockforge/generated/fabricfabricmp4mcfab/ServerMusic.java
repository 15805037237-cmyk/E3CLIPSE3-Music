package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.EntityHitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import static cn.blockforge.generated.fabricfabricmp4mcfab.MusicNet.*;

public final class ServerMusic implements ModInitializer {
    static final String MOD_ID = "fabric_fabric_mp4_mc_fab";
    private static final int DOWNLOAD_WINDOW = 8 * CHUNK;
    static final Logger LOG = LoggerFactory.getLogger("Custom Music Server");
    private static Service service;

    @Override public void onInitialize() {
        MusicNet.register();
        StructurePresence.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> service = new Service(server));
        ServerTickEvents.END_SERVER_TICK.register(server -> { if (service != null) service.tick(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (service != null && service.server == server) service.disconnect(handler.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (service != null && service.server == server) { service.close(); service = null; }
        });
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE, (request, context) -> {
            var s = service;
            if (s != null && s.server == context.server()) s.receive(context.player(), request);
        });
    }

    private record Entry(Track track, UUID owner, boolean published) {}
    private static final class Session {
        int preferences, packets, bytes;
        long nextUpload, nextInvite, nextList, nextGet, nextNotice;
    }
    private static final class Upload {
        final UUID id = UUID.randomUUID();
        final UUID owner;
        final boolean published;
        final String title;
        final byte[] bytes;
        int offset;
        long expires;
        boolean writing;
        Upload(UUID owner, boolean published, String title, int size, long expires) {
            this.owner = owner; this.published = published; this.title = title; this.bytes = new byte[size]; this.expires = expires;
        }
    }
    private static final class Download {
        final UUID id, who;
        final Track track;
        final int mode;
        final long expires;
        byte[] bytes;
        int offset, acknowledged;
        Download(UUID id, UUID who, Track track, int mode, long expires) {
            this.id = id; this.who = who; this.track = track; this.mode = mode; this.expires = expires;
        }
    }
    private static final class Invitation {
        final UUID id = UUID.randomUUID(), from, to;
        final Entry entry;
        final int mode;
        long expires;
        boolean accepted, fromReady, toReady;
        Invitation(UUID from, UUID to, Entry entry, int mode, long expires) {
            this.from = from; this.to = to; this.entry = entry; this.mode = mode; this.expires = expires;
        }
        boolean includes(UUID who) { return from.equals(who) || to.equals(who); }
    }

    private static final class Service {
        final MinecraftServer server;
        final ServerMusicConfig config;
        final boolean enabled;
        final Path root;
        final ExecutorService io = new java.util.concurrent.ThreadPoolExecutor(2, 2, 0L, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.ArrayBlockingQueue<>(16), r -> Thread.ofPlatform().daemon().name("custom-music-server-io").unstarted(r));
        final Map<UUID, Entry> entries = new LinkedHashMap<>();
        final Map<UUID, Session> sessions = new HashMap<>();
        final Map<UUID, Upload> uploads = new HashMap<>();
        final Map<UUID, Download> downloads = new LinkedHashMap<>();
        final Map<UUID, Invitation> invites = new HashMap<>();
        final Set<UUID> deleting = new HashSet<>();
        long storedBytes;
        int downloadCursor;
        boolean storageOk = true, closed;

        Service(MinecraftServer server) {
            this.server = server;
            // Single-player does not write a server config or expose tracks by default.
            config = server.isDedicatedServer() || Files.isRegularFile(ServerMusicConfig.path())
                    ? ServerMusicConfig.load() : new ServerMusicConfig();
            enabled = config.enabled && (server.isDedicatedServer() || config.allowInLanWorlds);
            root = server.getWorldPath(LevelResource.ROOT).resolve("custom-music");
            if (enabled) load();
        }

        Path folder(UUID id) { return root.resolve(id.toString()); }
        Path audio(UUID id) { return folder(id).resolve("track.ogg"); }
        void load() {
            try {
                Files.createDirectories(root);
                try (var paths = Files.list(root)) {
                    for (Path path : (Iterable<Path>) paths::iterator) {
                        String name = path.getFileName().toString();
                        if (name.startsWith(".upload-")) { clear(path); continue; }
                        UUID id;
                        try { id = UUID.fromString(name); } catch (IllegalArgumentException ignored) { continue; }
                        if (!id.toString().equals(name)) continue;
                        if (entries.size() >= ServerMusicConfig.HARD_TRACKS) throw new IOException("Too many server music entries");
                        try {
                            Path meta = path.resolve("track.json");
                            if (Files.size(meta) > 4096) throw new IOException("Oversized music metadata");
                            try (var reader = Files.newBufferedReader(meta)) {
                                Entry e = ServerMusicConfig.JSON.fromJson(reader, Entry.class);
                                if (e == null || e.owner == null || e.track == null || !id.equals(e.track.id()) || !e.track.valid()
                                        || Files.size(audio(id)) != e.track.bytes()) throw new IOException("Invalid music entry");
                                entries.put(id, e);
                                storedBytes += e.track.bytes();
                            }
                        } catch (IOException | RuntimeException ex) {
                            storageOk = false;
                            LOG.warn("Unreadable server music entry {}; new uploads disabled until restart after repair", id, ex);
                        }
                    }
                }
            } catch (IOException | RuntimeException e) {
                storageOk = false;
                LOG.warn("Could not load server music library", e);
            }
        }

        void receive(ServerPlayer player, Request r) {
            if (closed || !ServerPlayNetworking.canSend(player, Reply.TYPE)) return;
            UUID id = player.getUUID();
            if (r.op() == HELLO && !enabled) {
                if (!sessions.containsKey(id)) { sessions.put(id, new Session()); send(player, reply(RULES, ZERO, 0, 0)); }
                return;
            }
            if (!enabled) return;
            Session s = r.op() == HELLO ? sessions.computeIfAbsent(id, ignored -> new Session()) : sessions.get(id);
            if (s == null || ++s.packets > 20) return;
            long now = System.nanoTime();
            switch (r.op()) {
                case HELLO -> {
                    s.preferences = r.a() & (SHARES | LISTENS);
                    cooldownRules(player, s, now);
                }
                case PREF -> {
                    s.preferences = r.a() & (SHARES | LISTENS);
                    for (var i : List.copyOf(invites.values())) if (i.to.equals(id) && !i.accepted
                            && (s.preferences & (i.mode == SHARE ? SHARES : LISTENS)) == 0) cancel(i, "declined");
                }
                case LIST -> { if (now >= s.nextList) { s.nextList = after(now, 1); list(player, r.a()); } }
                case UPLOAD -> upload(player, s, r, now);
                case DATA -> chunk(player, s, r, now);
                case GET -> {
                    if (now < s.nextGet) { cooldownNotice(player, s, now, "unavailable"); break; }
                    s.nextGet = after(now, 1);
                    var e = accessible(id, r.id());
                    if (e == null || !download(UUID.randomUUID(), id, e, LIBRARY, now)) notice(player, "unavailable");
                }
                case OFFER -> offer(player, s, r, now);
                case ANSWER -> answer(id, r, now);
                case READY -> ready(id, r, now);
                case FILE_ACK -> {
                    var d = downloads.get(id);
                    if (d != null && d.id.equals(r.id()) && r.a() > d.acknowledged && r.a() <= d.offset) d.acknowledged = r.a();
                }
                case REMOVE -> remove(id, r.id());
                default -> { }
            }
        }
        void cooldownRules(ServerPlayer player, Session s, long now) {
            if (now < s.nextNotice) return;
            s.nextNotice = after(now, 1);
            rules(player);
        }
        void cooldownNotice(ServerPlayer player, Session s, long now, String message) {
            if (now < s.nextNotice) return;
            s.nextNotice = after(now, 1);
            notice(player, message);
        }
        void rules(ServerPlayer p) {
            int f = ENABLED | (storageOk && config.uploads ? UPLOADS : 0) | (config.serverLibrary ? LIBRARY_ON : 0)
                    | (config.directShares ? SHARES : 0) | (config.listenTogether ? LISTENS : 0) | (config.vorbis() ? VORBIS : 0);
            send(p, new Reply(RULES, new UUID(0, config.inviteDistance), f, config.maxBytes(), "" + config.maxSongSeconds, null, EMPTY));
        }
        Entry accessible(UUID who, UUID id) {
            var e = entries.get(id);
            return e != null && !deleting.contains(id) && (e.owner.equals(who) || e.published && config.serverLibrary) ? e : null;
        }
        void list(ServerPlayer p, int requested) {
            UUID who = p.getUUID();
            var visible = entries.values().stream().filter(e -> accessible(who, e.track.id()) != null)
                    .toList().reversed();
            int page = Math.clamp(requested, 0, Math.max(0, (visible.size() - 1) / PAGE));
            send(p, reply(PAGE_START, ZERO, page, visible.size()));
            for (int i = page * PAGE; i < Math.min(visible.size(), (page + 1) * PAGE); i++) {
                var e = visible.get(i);
                send(p, new Reply(ROW, ZERO, e.owner.equals(who) ? 1 : 0, e.published ? 1 : 0, "", e.track, EMPTY));
            }
            send(p, reply(PAGE_END, ZERO, 0, 0));
        }
        void upload(ServerPlayer p, Session s, Request r, long now) {
            if (now < s.nextUpload) { cooldownNotice(p, s, now, "upload_busy"); return; }
            s.nextUpload = after(now, config.uploadCooldownSeconds);
            UUID who = p.getUUID();
            boolean published = r.b() == 1;
            String title = clean(r.name());
            if (!storageOk || !config.uploads || !config.vorbis() || published && !config.serverLibrary || !published && !config.directShares && !config.listenTogether
                    || title.isEmpty() || r.a() <= 0 || r.a() > config.maxBytes()) { notice(p, "upload_rules"); return; }
            int owned = 0;
            for (var e : entries.values()) if (e.owner.equals(who)) owned++;
            long reserved = uploads.values().stream().mapToLong(u -> u.bytes.length).sum();
            if (uploads.containsKey(who) || uploads.size() >= config.maxConcurrentUploads || entries.size() + uploads.size() >= config.maxTracks
                    || owned >= config.maxTracksPerPlayer || reserved + storedBytes + r.a() > config.maxStorage()) { notice(p, "upload_quota"); return; }
            var u = new Upload(who, published, title, r.a(), after(now, config.transferTimeoutSeconds));
            uploads.put(who, u);
            send(p, reply(UPLOAD_OK, u.id, u.bytes.length, config.chunksPerTick));
        }
        void chunk(ServerPlayer p, Session s, Request r, long now) {
            var u = uploads.get(p.getUUID());
            if (u == null || u.writing || !u.id.equals(r.id())) return;
            int len = r.data().length;
            s.bytes += len;
            if (s.bytes > (config.chunksPerTick * 3 + 4) * CHUNK || now > u.expires || r.a() != u.offset
                    || len <= 0 || len != Math.min(CHUNK, u.bytes.length - u.offset)) {
                uploads.remove(u.owner); notice(p, "transfer_failed"); return;
            }
            System.arraycopy(r.data(), 0, u.bytes, u.offset, len);
            u.offset += len;
            if (u.offset != u.bytes.length) {
                if ((u.offset / CHUNK) % config.chunksPerTick == 0) send(p, reply(UPLOAD_ACK, u.id, u.offset, 0));
                return;
            }
            u.writing = true;
            if (!submit(() -> {
                Entry result = null;
                String failure = "invalid_ogg";
                Path temp = root.resolve(".upload-" + u.id);
                try {
                    failure = "storage_error";
                    Files.createDirectory(temp);
                    Path file = temp.resolve("track.ogg");
                    Files.write(file, u.bytes);
                    failure = "invalid_ogg";
                    int ms = OggVorbis.duration(file, u.bytes.length, config.maxSongSeconds * 1000);
                    failure = "storage_error";
                    result = new Entry(new Track(u.id, u.title, u.bytes.length, ms), u.owner, u.published);
                    Files.writeString(temp.resolve("track.json"), ServerMusicConfig.JSON.toJson(result));
                    move(temp, folder(u.id));
                    failure = null;
                } catch (IOException | RuntimeException e) {
                    if ("storage_error".equals(failure)) LOG.warn("Could not store server track", e);
                } finally { clear(temp); }
                Entry done = failure == null ? result : null;
                String status = failure;
                server.execute(() -> {
                    uploads.remove(u.owner, u);
                    if (closed) return;
                    if (done != null) {
                        entries.put(u.id, done); storedBytes += u.bytes.length;
                        send(player(u.owner), new Reply(NOTICE, u.id, 0, 0, "upload_done", done.track, EMPTY));
                    } else notice(player(u.owner), status);
                });
            })) { uploads.remove(u.owner, u); notice(p, "upload_quota"); }
        }
        void offer(ServerPlayer p, Session s, Request r, long now) {
            if (now < s.nextInvite) { cooldownNotice(p, s, now, "invite_busy"); return; }
            s.nextInvite = after(now, config.inviteCooldownSeconds);
            UUID from = p.getUUID(), to = r.peer();
            var target = player(to);
            var ts = sessions.get(to);
            var e = accessible(from, r.id());
            int mode = r.a();
            boolean share = mode == SHARE && config.directShares;
            boolean listen = mode == LISTEN && config.listenTogether;
            if (e == null || from.equals(to) || target == null || ts == null || !ServerPlayNetworking.canSend(target, Reply.TYPE)
                    || !(share && (ts.preferences & SHARES) != 0 || listen && (ts.preferences & LISTENS) != 0 && nearby(p, target))
                    || invites.size() >= 64 || invites.values().stream().anyMatch(i -> i.includes(from) || i.includes(to))) {
                notice(p, "invite_unavailable"); return;
            }
            var i = new Invitation(from, to, e, mode, after(now, config.inviteExpirySeconds));
            invites.put(i.id, i);
            send(p, reply(OFFER_OK, i.id, i.mode, config.inviteExpirySeconds));
            send(target, new Reply(INVITE, i.id, mode, config.inviteExpirySeconds, clean(p.getGameProfile().name()), e.track, EMPTY));
            notice(p, "invite_sent");
        }
        boolean nearby(ServerPlayer a, ServerPlayer b) {
            return a.isShiftKeyDown() && a.level() == b.level() && a.distanceToSqr(b) <= config.inviteDistance * config.inviteDistance
                    && ProjectileUtil.getHitResultOnViewVector(a, e -> e instanceof Player && !e.isSpectator(), config.inviteDistance)
                    instanceof EntityHitResult hit && hit.getEntity() == b;
        }
        void answer(UUID who, Request r, long now) {
            var i = invites.get(r.id());
            if (i == null || !i.to.equals(who) || i.accepted) return;
            if (r.a() != 1 || now > i.expires) { cancel(i, "declined"); return; }
            if (accessible(i.from, i.entry.track.id()) == null || downloads.containsKey(i.to) || downloads.size() >= config.maxConcurrentDownloads
                    || i.mode == LISTEN && (downloads.containsKey(i.from) || downloads.size() + 2 > config.maxConcurrentDownloads)) {
                cancel(i, "unavailable"); return;
            }
            i.accepted = true;
            i.expires = after(now, config.transferTimeoutSeconds);
            if (!download(i.id, i.to, i.entry, i.mode, now) || i.mode == LISTEN && !download(i.id, i.from, i.entry, LISTEN, now)) {
                cancel(i, "unavailable"); return;
            }
            notice(player(i.from), "invite_accepted");
            if (i.mode == SHARE) invites.remove(i.id);
        }
        boolean download(UUID id, UUID who, Entry e, int mode, long now) {
            if (player(who) == null || downloads.containsKey(who) || downloads.size() >= config.maxConcurrentDownloads
                    || !config.vorbis() || e.track.bytes() > config.maxBytes() || e.track.ms() > config.maxSongSeconds * 1000) return false;
            var d = new Download(id, who, e.track, mode, after(now, config.transferTimeoutSeconds));
            downloads.put(who, d);
            if (!submit(() -> {
                byte[] result = null;
                try (var in = Files.newInputStream(audio(e.track.id()))) {
                    byte[] bytes = in.readNBytes(e.track.bytes());
                    if (bytes.length == e.track.bytes() && in.read() == -1) result = bytes;
                } catch (IOException e2) { LOG.debug("Could not read server track {}", e.track.id(), e2); }
                byte[] data = result;
                server.execute(() -> {
                    if (closed || downloads.get(who) != d) return;
                    if (data == null) { downloadFailed(d); return; }
                    d.bytes = data;
                });
            })) { downloads.remove(who, d); return false; }
            send(player(who), new Reply(FILE, id, mode, 0, "", e.track, EMPTY));
            return true;
        }
        void ready(UUID who, Request r, long now) {
            var i = invites.get(r.id());
            if (i == null || !i.accepted || i.mode != LISTEN || !i.includes(who) || downloads.containsKey(who)) return;
            if (r.a() != 1 || now > i.expires) { cancel(i, "transfer_failed"); return; }
            if (i.from.equals(who)) i.fromReady = true; else i.toReady = true;
            if (i.fromReady && i.toReady) {
                var a = player(i.from); var b = player(i.to);
                if (a == null || b == null) { cancel(i, "unavailable"); return; }
                invites.remove(i.id);
                send(a, reply(START, i.id, config.startDelayMs, 0));
                send(b, reply(START, i.id, config.startDelayMs, 0));
            }
        }
        void remove(UUID who, UUID id) {
            var e = entries.get(id);
            if (e == null || !e.owner.equals(who) || deleting.size() >= 4 || !deleting.add(id)) return;
            if (!submit(() -> {
                Path trash = root.resolve(".upload-removed-" + id);
                boolean moved = false;
                try { move(folder(id), trash); moved = true; clear(trash); }
                catch (IOException | RuntimeException ex) { LOG.warn("Could not remove server track {}", id, ex); }
                boolean ok = moved;
                server.execute(() -> {
                    if (closed) return;
                    deleting.remove(id);
                    if (ok) { entries.remove(id); storedBytes -= e.track.bytes(); }
                    send(player(who), new Reply(NOTICE, id, 0, 0, ok ? "removed" : "storage_error", null, EMPTY));
                });
            })) { deleting.remove(id); notice(player(who), "unavailable"); }
        }
        boolean submit(Runnable task) {
            try { io.execute(task); return true; }
            catch (RejectedExecutionException ignored) { return false; }
        }
        void tick() {
            if (!enabled) return;
            long now = System.nanoTime();
            for (var s : sessions.values()) { s.packets = 0; s.bytes = 0; }
            for (var u : List.copyOf(uploads.values())) if (!u.writing && now > u.expires) {
                uploads.remove(u.owner); notice(player(u.owner), "transfer_failed");
            }
            for (var i : List.copyOf(invites.values())) if (now > i.expires) cancel(i, "expired");
            for (var d : List.copyOf(downloads.values())) if (now > d.expires) downloadFailed(d);
            var active = downloads.values().stream().filter(d -> d.bytes != null).toList();
            if (active.isEmpty()) return;
            for (int k = 0; k < config.chunksPerTick; k++) {
                var d = active.get(Math.floorMod(downloadCursor++, active.size()));
                if (!downloads.containsKey(d.who) || d.offset - d.acknowledged >= DOWNLOAD_WINDOW) continue;
                var p = player(d.who);
                if (p == null) { downloadFailed(d); continue; }
                int end = Math.min(d.offset + CHUNK, d.bytes.length);
                send(p, new Reply(PART, d.id, d.offset, 0, "", null, Arrays.copyOfRange(d.bytes, d.offset, end)));
                d.offset = end;
                if (end == d.bytes.length) { downloads.remove(d.who); send(p, reply(FILE_END, d.id, 0, 0)); }
            }
        }
        void downloadFailed(Download d) {
            downloads.remove(d.who, d);
            var i = invites.get(d.id);
            if (i != null) cancel(i, "transfer_failed");
            else send(player(d.who), new Reply(NOTICE, d.id, 1, 0, "transfer_failed", null, EMPTY));
        }
        void cancel(Invitation i, String why) {
            invites.remove(i.id);
            downloads.values().removeIf(d -> d.id.equals(i.id));
            send(player(i.from), new Reply(NOTICE, i.id, 1, 0, why, null, EMPTY));
            send(player(i.to), new Reply(NOTICE, i.id, 1, 0, why, null, EMPTY));
        }
        void disconnect(UUID who) {
            sessions.remove(who);
            var u = uploads.get(who);
            if (u != null && !u.writing) uploads.remove(who);
            downloads.remove(who);
            for (var i : List.copyOf(invites.values())) if (i.includes(who)) cancel(i, "expired");
        }
        void close() { closed = true; io.shutdown(); }
        ServerPlayer player(UUID id) { return server.getPlayerList().getPlayer(id); }
    }

    private static long after(long now, int seconds) { return now + seconds * 1_000_000_000L; }
    private static void notice(ServerPlayer p, String key) { send(p, new Reply(NOTICE, ZERO, 0, 0, key, null, EMPTY)); }
    private static void send(ServerPlayer p, Reply reply) {
        if (p != null && ServerPlayNetworking.canSend(p, Reply.TYPE)) ServerPlayNetworking.send(p, reply);
    }
    private static void move(Path from, Path to) throws IOException {
        try { Files.move(from, to, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException e) { Files.move(from, to); }
    }
    private static void clear(Path dir) {
        try {
            if (!Files.isDirectory(dir, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
            Files.deleteIfExists(dir.resolve("track.json"));
            Files.deleteIfExists(dir.resolve("track.ogg"));
            Files.deleteIfExists(dir);
        } catch (IOException e) { LOG.warn("Could not clean server music staging folder {}", dir, e); }
    }
}
