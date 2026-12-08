package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class GeneratedMod implements ClientModInitializer {
    public static final String MOD_ID = "fabric_fabric_mp4_mc_fab";
    static final MusicLibrary LIBRARY = new MusicLibrary();
    static final MusicPlayer PLAYER = new MusicPlayer(LIBRARY);
    static volatile MediaImporter.Progress progress;
    static Component importStatus;
    static int successSerial;

    @Override public void onInitializeClient() {
        LIBRARY.load();
        DisplayConfig.reload();
        ClientMusicShare.register();
        StructureMusic.register();
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            var config = DisplayConfig.current;
            if (config.showMenuButton && (screen instanceof TitleScreen || screen instanceof PauseScreen pause && pause.showsPauseMenu())) {
                var anchor = DisplayConfig.Anchor.parse(config.buttonAnchor, DisplayConfig.Anchor.TOP_LEFT);
                var label = Component.translatable("custommusic.open");
                int buttonWidth = Math.min(width, Math.max(84, client.font.width(label) + 12));
                Screens.getWidgets(screen).add(Button.builder(label, b -> client.setScreen(new MusicScreen(screen)))
                        .bounds(anchor.x(width, buttonWidth, 0, config.buttonOffsetX), anchor.y(height, 20, 0, config.buttonOffsetY), buttonWidth, 20).build());
            }
        });
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("world_lyrics"), (graphics, delta) -> WorldTrackTitle.extract(graphics));
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("mini_player"), (graphics, delta) -> MusicHud.extract(graphics));
        var category = KeyMapping.Category.register(id("music"));
        var open = key(category, "open", GLFW.GLFW_KEY_F8);
        var hide = key(category, "hide", GLFW.GLFW_KEY_F9);
        var pause = key(category, "pause", GLFW.GLFW_KEY_KP_5);
        var next = key(category, "next", GLFW.GLFW_KEY_KP_6);
        var previous = key(category, "previous", GLFW.GLFW_KEY_KP_4);
        var listen = key(category, "listen", GLFW.GLFW_KEY_F7);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientMusicShare.tick(client);
            if (client.level == null || client.screen != null) return;
            if (listen.consumeClick()) ClientMusicShare.inviteLookedAt(client);
            if (open.consumeClick()) client.setScreen(new MusicScreen(null));
            if (hide.consumeClick()) MusicHud.miniHidden = !MusicHud.miniHidden;
            if (pause.consumeClick()) PLAYER.togglePause();
            if (next.consumeClick()) PLAYER.next();
            if (previous.consumeClick()) PLAYER.previous();
        });
    }

    static Identifier id(String path) { return Identifier.fromNamespaceAndPath(MOD_ID, path); }

    private static KeyMapping key(KeyMapping.Category category, String key, int code) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.custommusic." + key, code, category));
    }

    static void importFiles(Minecraft client, List<Path> paths) {
        if (progress != null || paths.isEmpty() || "custommusic.storage_read".equals(LIBRARY.storageError)) return;
        List<Path> selection = List.copyOf(paths);
        progress = new MediaImporter.Progress(0, 0);
        importStatus = null;
        Thread.ofVirtual().name("custom-music-import").start(() -> {
            MediaImporter.Result result;
            try { result = MediaImporter.run(selection, value -> progress = value); }
            catch (RuntimeException e) {
                MusicLibrary.LOG.warn("Could not finish media import", e);
                result = new MediaImporter.Result(List.of(), 0, false, "custommusic.import_error", null);
            }
            var completed = result;
            client.execute(() -> finishImport(client, completed));
        });
    }

    private static void finishImport(Minecraft client, MediaImporter.Result result) {
        progress = null;
        if (result.error() != null) {
            importStatus = Component.translatable(result.error());
        } else if (!result.tracks().isEmpty() && !LIBRARY.change(() -> LIBRARY.data.tracks.addAll(result.tracks()))) {
            result.tracks().forEach(MusicLibrary::deleteMedia);
            importStatus = Component.translatable("custommusic.storage_write");
        } else {
            var summary = Component.translatable("custommusic.import_done", result.tracks().size(), result.failed());
            if (result.example() != null) summary.append(Component.translatable("custommusic.import_example", result.example()));
            if (result.capped()) summary.append(Component.translatable("custommusic.import_cap"));
            importStatus = summary;
            if (!result.tracks().isEmpty()) {
                successSerial++;
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.28f, 0.45f));
                if (client.level != null && client.player != null) {
                    var player = client.player;
                    var random = ThreadLocalRandom.current();
                    for (int i = 0; i < 12; i++) client.level.addParticle(ParticleTypes.NOTE,
                            player.getX() + random.nextDouble(-1.2, 1.2), player.getEyeY() + random.nextDouble(-0.3, 0.6),
                            player.getZ() + random.nextDouble(-1.2, 1.2), i / 12.0, 0, 0);
                }
            }
        }
    }

    public static void checkpointMusic() { PLAYER.beforeAudioReload(); }

    public static boolean tickMusic(Minecraft client) { return PLAYER.tick(client); }

    public static boolean yieldingMusic() { return PLAYER.yielding(); }
}
