package cn.blockforge.generated.fabricfabricmp4mcfab;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class StructureMusic {
    private static final Gson JSON = new Gson();
    private static final int MAX_BYTES = 256 * 1024;
    private static final String PREFIX = "structure/";
    private static List<Rule> rules = List.of();
    private static Map<String, Rule> byKey = Map.of();
    private static List<Rule> active = List.of();
    private static final Map<String, Long> lastEnter = new HashMap<>(), lastExit = new HashMap<>();
    private static StructurePresence.At presence;
    private static Object world;
    private static Object player;
    static long revision;

    private record FileConfig(List<Rule> rules) {}
    record Rule(String id, String structure, String dimension, String period, int priority, List<String> tracks,
                String enterSound, String exitSound, Float soundVolume, Float soundPitch, Integer cooldownSeconds,
                Boolean physicalReverb, Boolean shuffle) {
        String key() { return PREFIX + id; }
        boolean matches(Identifier currentDimension, MusicScenes.Period currentPeriod, Set<Identifier> structures) {
            return (dimension == null || Identifier.parse(dimension).equals(currentDimension))
                    && (period == null || "ANY".equals(period) || period.equals(currentPeriod.name()))
                    && structures.contains(Identifier.parse(structure));
        }
        boolean valid() {
            return id != null && id.matches("[a-z0-9_-]{1,48}") && validName(structure)
                    && (dimension == null || validName(dimension))
                    && (period == null || List.of("ANY", "DAY", "NIGHT").contains(period))
                    && (enterSound == null || validName(enterSound)) && (exitSound == null || validName(exitSound));
        }
    }

    private static boolean validName(String name) {
        return name != null && name.length() <= 256 && name.indexOf(':') > 0 && Identifier.tryParse(name) != null;
    }

    static void register() {
        reload();
        ClientPlayNetworking.registerGlobalReceiver(StructurePresence.At.TYPE, (payload, context) -> {
            var client = context.client();
            if (client.level != null && payload.dimension().equals(client.level.dimension().identifier())) {
                observeWorld(client);
                presence = payload;
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    static boolean reload() {
        var path = MusicLibrary.ROOT.resolve("structures.json");
        try {
            FileConfig config;
            if (Files.notExists(path)) config = new FileConfig(List.of());
            else try (var in = Files.newInputStream(path)) {
                var bytes = in.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) throw new IOException("Structure config exceeds 256 KiB");
                config = JSON.fromJson(new String(bytes, java.nio.charset.StandardCharsets.UTF_8), FileConfig.class);
                if (config == null || config.rules() == null || config.rules().size() > 256) throw new IOException("Invalid structure rules");
            }
            List<Rule> next = new ArrayList<>();
            Map<String, Rule> keys = new HashMap<>();
            for (Rule rule : config.rules()) {
                if (rule == null || !rule.valid() || keys.containsKey(rule.key())) {
                    MusicLibrary.LOG.warn("Skipping invalid or duplicate structure rule: {}", rule == null ? null : rule.id());
                    continue;
                }
                keys.put(rule.key(), rule);
                next.add(rule);
            }
            // Higher priority wins. Equal priorities retain file order.
            next.sort(Comparator.comparingInt(Rule::priority).reversed());
            rules = List.copyOf(next);
            byKey = Map.copyOf(keys);
            active = active.stream().map(r -> byKey.get(r.key())).filter(java.util.Objects::nonNull).toList();
            lastEnter.keySet().retainAll(keys.keySet());
            lastExit.keySet().retainAll(keys.keySet());
            revision++;
            return true;
        } catch (IOException | RuntimeException e) {
            MusicLibrary.LOG.warn("Could not load structure music rules; keeping previous rules", e);
            return false;
        }
    }

    static List<String> update(Minecraft client, Identifier dimension, MusicScenes.Period period, boolean allowCues) {
        observeWorld(client);
        if (presence == null || !presence.dimension().equals(dimension)) return List.of();
        if (rules.isEmpty()) return List.of();
        Set<Identifier> structures = new HashSet<>(presence.structures());
        var next = rules.stream().filter(rule -> rule.matches(dimension, period, structures)).toList();
        if (!next.equals(active)) {
            // Only the highest-priority eligible cue plays for each transition, even in overlapping structures.
            if (allowCues) {
                cue(client, next, active, true);
                cue(client, active, next, false);
            }
            active = next;
        }
        return next.stream().filter(r -> r.tracks() != null && !r.tracks().isEmpty()).map(Rule::key).toList();
    }

    static List<String> playlist(String key) {
        Rule rule = byKey.get(key);
        return rule == null || rule.tracks() == null ? List.of() : rule.tracks();
    }
    static boolean isRule(String key) { return key != null && key.startsWith(PREFIX); }
    static boolean shuffled(String key) {
        Rule rule = byKey.get(key);
        return rule != null && Boolean.TRUE.equals(rule.shuffle());
    }
    static boolean reverb(String key, boolean fallback) {
        Rule rule = key == null ? null : byKey.get(key);
        return rule != null && rule.physicalReverb() != null ? rule.physicalReverb() : fallback;
    }

    private static void cue(Minecraft client, List<Rule> from, List<Rule> other, boolean enter) {
        long now = System.nanoTime();
        for (Rule rule : from) {
            String sound = enter ? rule.enterSound() : rule.exitSound();
            if (sound == null || other.stream().anyMatch(r -> r.key().equals(rule.key()))) continue;
            var times = enter ? lastEnter : lastExit;
            Long last = times.get(rule.id());
            int seconds = rule.cooldownSeconds() == null ? 15 : Math.clamp(rule.cooldownSeconds(), 0, 3600);
            if (last != null && now - last < seconds * 1_000_000_000L) continue;
            Identifier id = Identifier.parse(sound);
            if (client.getSoundManager().getSoundEvent(id) == null) continue;
            float volume = bounded(rule.soundVolume(), 1f, 0, 1);
            if (volume == 0) continue;
            client.getSoundManager().play(new SimpleSoundInstance(id, SoundSource.AMBIENT, volume,
                    bounded(rule.soundPitch(), 1f, 0.5f, 2f), RandomSource.create(), false, 0,
                    net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            times.put(rule.id(), now);
            return;
        }
    }

    private static float bounded(Float value, float fallback, float min, float max) {
        return value == null || !Float.isFinite(value) ? fallback : Math.clamp(value, min, max);
    }

    private static void observeWorld(Minecraft client) {
        if (world == client.level && player == client.player) return;
        boolean freshSession = world == null || client.level == null;
        presence = null;
        active = List.of();
        if (freshSession) { lastEnter.clear(); lastExit.clear(); }
        world = client.level;
        player = client.player;
    }

    private static void clear() {
        world = player = null;
        presence = null;
        active = List.of();
        lastEnter.clear();
        lastExit.clear();
    }
}
