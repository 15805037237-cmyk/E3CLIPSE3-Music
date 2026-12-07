package cn.blockforge.generated.fabricfabricmp4mcfab;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Files;

final class AlbumTextures {
    static final Identifier VINYL = GeneratedMod.id("textures/gui/vinyl.png");
    private final String slot;
    private final boolean circular;
    private String trackId;
    private Identifier texture;
    private int size;

    AlbumTextures(String slot, boolean circular) { this.slot = slot; this.circular = circular; }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, MusicLibrary.Track track, boolean showArt, int x, int y, int side) {
        if (!showArt || track == null || !track.artwork()) { clear(client); return; }
        if (!track.id().equals(trackId)) {
            clear(client);
            trackId = track.id();
            try (var in = Files.newInputStream(track.coverPath())) {
                NativeImage image = NativeImage.read(in);
                try {
                    int w = image.getWidth(), h = image.getHeight();
                    if (w != h || (w != 64 && w != 128)) throw new IOException("Invalid local cover dimensions");
                    if (circular) {
                        double center = (w - 1) / 2.0;
                        double r2 = (w / 2.0 - 1) * (w / 2.0 - 1);
                        for (int iy = 0; iy < h; iy++) for (int ix = 0; ix < w; ix++) {
                            double dx = ix - center, dy = iy - center;
                            if (dx * dx + dy * dy > r2) image.setPixel(ix, iy, 0);
                        }
                    }
                    Identifier id = GeneratedMod.id("cover/" + slot);
                    client.getTextureManager().register(id, new DynamicTexture(() -> "Local album art", image));
                    size = w;
                    texture = id;
                } catch (IOException | RuntimeException e) { image.close(); throw e; }
            } catch (IOException | RuntimeException e) { MusicLibrary.LOG.debug("Could not load album cover {}", trackId, e); }
        }
        if (texture != null) sprite(graphics, texture, x, y, side, size);
    }

    void clear(Minecraft client) {
        if (texture != null) client.getTextureManager().release(texture);
        texture = null;
        trackId = null;
    }

    static void sprite(GuiGraphicsExtractor graphics, Identifier id, int x, int y, int side, int source) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, side, side, source, source, source, source);
    }
}
