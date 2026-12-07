package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

final class DangoCompatibility {
    private static boolean checked;
    private static Object player;
    private static Method state;

    static boolean ownsMusic() {
        if (!DisplayConfig.current.yieldToDango) return false;
        try {
            if (!checked) {
                checked = true;
                if (FabricLoader.getInstance().isModLoaded("dangomusic")) {
                    Class<?> type = Class.forName("me.sorihiko.dango.music.MusicPlayer");
                    player = type.getField("INSTANCE").get(null);
                    state = type.getMethod("getState");
                }
            }
            if (state != null && state.invoke(player) instanceof Enum<?> value) {
                // Keep the local player quiet while Dango loads or is temporarily paused, too.
                return switch (value.name()) {
                    case "LOADING", "PLAYING", "PAUSED" -> true;
                    default -> false;
                };
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            state = null;
            MusicLibrary.LOG.warn("DangoMusic playback state is unavailable; continuing without compatibility", e);
        }
        return false;
    }
}
