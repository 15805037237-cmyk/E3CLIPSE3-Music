package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;

public final class LocalMusicSound extends AbstractSoundInstance {
    static final String PREFIX = "local_music/";
    private static final java.util.Map<Identifier, LocalMusicSound> OPENING = new java.util.HashMap<>();
    private static final java.util.Set<Integer> MANAGED_SOURCES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static long serial;
    private final WeighedSoundEvents event;
    final String trackId;
    final double offset;
    volatile long audibleAt;
    volatile boolean paused;
    volatile boolean cancelled;
    volatile net.minecraft.world.phys.Vec3 roomSample;
    private LocalPlaybackStream initializing;

    LocalMusicSound(String id, double offset, boolean paused) {
        super(Identifier.fromNamespaceAndPath(GeneratedMod.MOD_ID, PREFIX + id + "/" + ++serial), SoundSource.MUSIC, RandomSource.create());
        this.trackId = id;
        this.offset = offset;
        this.paused = paused;
        this.volume = 0;
        this.relative = true;
        this.attenuation = Attenuation.NONE;
        this.sound = new Sound(identifier, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 16);
        this.event = new WeighedSoundEvents(identifier, null);
        this.event.addSound(sound);
    }

    @Override public WeighedSoundEvents resolve(SoundManager manager) { return event; }
    void gain(float value) { volume = value; }
    void register() { OPENING.put(sound.getPath(), this); }
    void unregister() { OPENING.remove(sound.getPath()); }
    public static LocalMusicSound opening(Identifier path) { return OPENING.get(path); }
    public static void markSource(int source) { MANAGED_SOURCES.add(source); }
    public static void unmarkSource(int source) { MANAGED_SOURCES.remove(source); }
    public static boolean skipAutomaticPhysics(int source, Identifier id) {
        return MANAGED_SOURCES.contains(source) && !PhysicsReverb.isRoomSample(id);
    }

    synchronized boolean prepare(LocalPlaybackStream stream) {
        if (cancelled) return false;
        initializing = stream;
        return true;
    }

    synchronized boolean attach(LocalPlaybackStream stream) {
        if (cancelled) return false;
        initializing = null;
        return true;
    }

    synchronized void cancel() {
        cancelled = true;
        if (initializing != null) {
            try { initializing.close(); }
            catch (java.io.IOException ignored) { }
            initializing = null;
        }
    }
}
