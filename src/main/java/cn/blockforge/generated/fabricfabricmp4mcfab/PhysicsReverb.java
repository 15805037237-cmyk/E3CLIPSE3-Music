package cn.blockforge.generated.fabricfabricmp4mcfab;

import cn.blockforge.generated.fabricfabricmp4mcfab.mixin.AudioChannelAccessor;
import com.mojang.blaze3d.audio.Channel;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/** Optional bridge; no third-party code is bundled or loaded when the mod is absent. */
final class PhysicsReverb {
    private static final String MOD = "sound_physics_remastered";
    private static final Identifier ROOM_SAMPLE = GeneratedMod.id("acoustic/music");
    private record Bridge(Method evaluate, Method reset) {}
    private static volatile boolean failed;

    private static final class OptionalBridge {
        static final Bridge INSTANCE = resolve();
    }

    static boolean isRoomSample(Identifier id) { return ROOM_SAMPLE.equals(id); }
    static boolean available() { return !failed && OptionalBridge.INSTANCE != null; }

    private static Bridge resolve() {
        if (!FabricLoader.getInstance().isModLoaded(MOD)) return null;
        try {
            var api = Class.forName("com.sonicether.soundphysics.SoundPhysics", false, PhysicsReverb.class.getClassLoader());
            return new Bridge(api.getMethod("processSound", int.class, double.class, double.class, double.class,
                    SoundSource.class, Identifier.class), api.getMethod("setDefaultEnvironment", int.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            MusicLibrary.LOG.warn("Sound Physics Remastered integration unavailable", e);
            return null;
        }
    }

    // Called only on the audio executor. Sample close to the listener and give the effect
    // a useful distance reference without enabling distance-based music attenuation.
    static void apply(Channel channel, Vec3 position) {
        if (!available()) return;
        Bridge bridge = OptionalBridge.INSTANCE;
        int source = ((AudioChannelAccessor) channel).custommusic$source();
        try {
            if (position == null) bridge.reset().invoke(null, source);
            else {
                channel.setSelfPosition(position);
                channel.linearAttenuation(16);
                channel.disableAttenuation();
                bridge.evaluate().invoke(null, source, position.x, position.y, position.z, SoundSource.MUSIC, ROOM_SAMPLE);
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            failed = true;
            try { bridge.reset().invoke(null, source); }
            catch (ReflectiveOperationException | LinkageError ignored) { }
            MusicLibrary.LOG.warn("Sound Physics Remastered integration disabled after an error", e);
        } finally {
            channel.setSelfPosition(Vec3.ZERO);
        }
    }
}
