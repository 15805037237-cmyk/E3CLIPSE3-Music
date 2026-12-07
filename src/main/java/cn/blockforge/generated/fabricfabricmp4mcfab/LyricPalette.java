package cn.blockforge.generated.fabricfabricmp4mcfab;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.OptionalInt;

/** Client-side palette cache. A cover is sampled at most once until eviction or settings reload. */
final class LyricPalette {
    private static final LinkedHashMap<String, OptionalInt> CACHE = new LinkedHashMap<>(32, 0.75f, true);

    static Integer cover(MusicLibrary.Track track) {
        var result = CACHE.computeIfAbsent(track.id(), ignored -> read(track));
        if (CACHE.size() > 256) CACHE.pollFirstEntry();
        return result.isPresent() ? result.getAsInt() : null;
    }

    static void clear() { CACHE.clear(); }

    private static OptionalInt read(MusicLibrary.Track track) {
        try {
            if (Files.size(track.coverPath()) > 256 * 1024) return OptionalInt.empty();
            try (var in = Files.newInputStream(track.coverPath());
                 var image = new javax.imageio.stream.MemoryCacheImageInputStream(in)) {
                var readers = ImageIO.getImageReadersByFormatName("png");
                if (!readers.hasNext()) return OptionalInt.empty();
                var reader = readers.next();
                try {
                    reader.setInput(image, true, true);
                    int w = reader.getWidth(0), h = reader.getHeight(0);
                    if (w != h || (w != 64 && w != 128)) return OptionalInt.empty();
                    return dominant(reader.read(0));
                } finally { reader.dispose(); }
            }
        } catch (IOException | RuntimeException ignored) { return OptionalInt.empty(); }
    }

    static OptionalInt dominant(BufferedImage image) {
        // Group similar colors before counting; average the most populated group.
        int[] counts = new int[512], reds = new int[512], greens = new int[512], blues = new int[512];
        int best = 0;
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int argb = image.getRGB(x, y);
            if ((argb >>> 24) < 128) continue;
            int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
            int bin = (r >> 5) << 6 | (g >> 5) << 3 | b >> 5;
            reds[bin] += r;
            greens[bin] += g;
            blues[bin] += b;
            if (++counts[bin] > counts[best]) best = bin;
        }
        int n = counts[best];
        return n == 0 ? OptionalInt.empty() : OptionalInt.of(0xff000000 | reds[best] / n << 16 | greens[best] / n << 8 | blues[best] / n);
    }
}
