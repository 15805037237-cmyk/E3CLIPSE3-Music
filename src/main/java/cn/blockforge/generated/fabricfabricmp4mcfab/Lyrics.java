package cn.blockforge.generated.fabricfabricmp4mcfab;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

final class Lyrics {
    private static final int MAX_BYTES = 256 * 1024;
    private static final Pattern TIME = Pattern.compile("\\[(\\d{1,4}):(\\d{2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern OFFSET = Pattern.compile("(?i)^\\s*\\[offset:\\s*([+-]?\\d{1,9})\\s*]\\s*$");
    private static final Pattern TAG = Pattern.compile("(?i)^\\s*\\[[a-z][a-z0-9_-]*:.*]\\s*$");
    private static final Pattern INLINE = Pattern.compile("<\\d{1,4}:\\d{2}(?:[.:]\\d{1,3})?>");
    static final Lyrics EMPTY = new Lyrics(List.of(), List.of());

    record Cue(long ms, String text) {}
    private final List<Cue> cues;
    private final List<String> plain;
    private final boolean hasTimedText;

    private Lyrics(List<Cue> cues, List<String> plain) {
        this.cues = cues;
        this.plain = plain;
        hasTimedText = cues.stream().anyMatch(cue -> !cue.text().isBlank());
    }

    static String read(Path path) throws IOException {
        try (var in = Files.newInputStream(path)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("Lyrics exceed 256 KiB");
            if (bytes.length >= 2 && ((bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xfe)
                    || (bytes[0] == (byte) 0xfe && bytes[1] == (byte) 0xff))) return new String(bytes, StandardCharsets.UTF_16);
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    static Lyrics parse(String text) {
        if (text == null || text.isBlank()) return EMPTY;
        List<Cue> timed = new ArrayList<>();
        List<String> plain = new ArrayList<>();
        long offset = 0;
        for (String raw : text.replace("\ufeff", "").split("\\R")) {
            String line = raw.strip();
            var shift = OFFSET.matcher(line);
            if (shift.matches()) { offset = Long.parseLong(shift.group(1)); continue; }
            var stamps = TIME.matcher(line);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (stamps.find() && stamps.start() == end) {
                String fraction = stamps.group(3);
                long ms = (Long.parseLong(stamps.group(1)) * 60 + Long.parseLong(stamps.group(2))) * 1000;
                if (fraction != null) ms += Long.parseLong((fraction + "00").substring(0, 3));
                times.add(ms);
                end = stamps.end();
            }
            if (!times.isEmpty()) {
                String lyric = clean(INLINE.matcher(line.substring(end)).replaceAll(""));
                for (long time : times) timed.add(new Cue(time, lyric));
            } else if (!line.isBlank() && !TAG.matcher(line).matches()) {
                String cleaned = clean(line);
                if (!cleaned.isBlank()) plain.add(cleaned);
            }
        }
        timed.sort(Comparator.comparingLong(Cue::ms));
        List<Cue> shifted = new ArrayList<>();
        for (Cue cue : timed) {
            long time = cue.ms() - offset;
            if (!shifted.isEmpty() && shifted.getLast().ms() == time) {
                Cue previous = shifted.removeLast();
                String line = previous.text().isBlank() ? cue.text() : cue.text().isBlank() ? previous.text() : previous.text() + " / " + cue.text();
                shifted.add(new Cue(time, clean(line)));
            } else shifted.add(new Cue(time, cue.text()));
        }
        var parsed = new Lyrics(List.copyOf(shifted), List.copyOf(plain));
        if (parsed.hasTimedText) return parsed;
        return plain.isEmpty() ? EMPTY : new Lyrics(List.of(), parsed.plain);
    }

    private static String clean(String value) {
        String line = value.replaceAll("[\\p{Cc}\\p{Cf}]", " ").strip();
        // Some lyric providers supply a timed instrumental notice instead of a sung line.
        String notice = line.replaceAll("[\\p{P}\\p{Z}\\s]", "");
        if (notice.equals("纯音乐请欣赏") || notice.equals("純音樂請欣賞")) return "";
        return line.codePointCount(0, line.length()) <= 240 ? line : line.substring(0, line.offsetByCodePoints(0, 240));
    }

    boolean timed() { return hasTimedText; }
    int size() { return timed() ? cues.size() : plain.size(); }
    String line(int i) { return i < 0 || i >= size() ? "" : timed() ? cues.get(i).text() : plain.get(i); }
    record Frame(int index, String text, double age, double remaining) {}

    Frame frame(double seconds, int shiftMs) {
        int index = index(seconds, shiftMs);
        if (index < 0 || cues.get(index).text().isBlank()) return null;
        double time = seconds + shiftMs / 1000.0;
        double remaining = index + 1 == cues.size() ? Double.POSITIVE_INFINITY : cues.get(index + 1).ms() / 1000.0 - time;
        return new Frame(index, cues.get(index).text(), Math.max(0, time - cues.get(index).ms() / 1000.0), remaining);
    }

    int index(double seconds, int shiftMs) {
        long time = (long) (seconds * 1000) + shiftMs;
        int lo = 0, hi = cues.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (cues.get(mid).ms() <= time) lo = mid + 1;
            else hi = mid;
        }
        return lo - 1;
    }
}
