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
    private static final Pattern INLINE = Pattern.compile("<(\\d{1,4}):(\\d{2})(?:[.:](\\d{1,3}))?>");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\p{Cf}]");
    private static final Pattern GRAPHEME = Pattern.compile("\\X");
    static final Lyrics EMPTY = new Lyrics(List.of(), List.of());

    private record Mark(int start, long afterMs) {}
    private record Cue(long ms, String text, List<Mark> marks) {}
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
                times.add(timestamp(stamps));
                end = stamps.end();
            }
            if (!times.isEmpty()) {
                var lyric = enhanced(line.substring(end), times.getFirst());
                for (long time : times) timed.add(new Cue(time, lyric.text(), lyric.marks()));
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
                if (previous.text().isBlank()) shifted.add(new Cue(time, cue.text(), cue.marks()));
                else if (cue.text().isBlank()) shifted.add(previous);
                else shifted.add(new Cue(time, clean(previous.text() + " / " + cue.text()), previous.marks()));
            } else shifted.add(new Cue(time, cue.text(), cue.marks()));
        }
        var parsed = new Lyrics(List.copyOf(shifted), List.copyOf(plain));
        if (parsed.hasTimedText) return parsed;
        return plain.isEmpty() ? EMPTY : new Lyrics(List.of(), parsed.plain);
    }

    private static long timestamp(java.util.regex.Matcher stamp) {
        String fraction = stamp.group(3);
        long ms = (Long.parseLong(stamp.group(1)) * 60 + Long.parseLong(stamp.group(2))) * 1000;
        return fraction == null ? ms : ms + Long.parseLong((fraction + "00").substring(0, 3));
    }

    private static Cue enhanced(String raw, long start) {
        var stamps = INLINE.matcher(raw);
        var text = new StringBuilder();
        var marks = new ArrayList<Mark>();
        int from = 0;
        long previous = -1;
        while (stamps.find()) {
            text.append(raw, from, stamps.start());
            long after = timestamp(stamps) - start;
            if (after >= 0 && after >= previous) {
                if (!marks.isEmpty() && marks.getLast().start() == text.length()) marks.removeLast();
                marks.add(new Mark(text.length(), after));
                previous = after;
            }
            from = stamps.end();
        }
        text.append(raw, from, raw.length());
        String normalized = CONTROL.matcher(text).replaceAll(" ");
        int trim = normalized.length() - normalized.stripLeading().length();
        String line = clean(normalized);
        List<Mark> shifted = new ArrayList<>();
        for (var mark : marks) {
            int at = Math.max(0, mark.start() - trim);
            if (at > line.length()) break;
            if (!shifted.isEmpty() && shifted.getLast().start() == at) shifted.removeLast();
            shifted.add(new Mark(at, mark.afterMs()));
        }
        return new Cue(start, line, List.copyOf(shifted));
    }

    private static String clean(String value) {
        String line = CONTROL.matcher(value).replaceAll(" ").strip();
        // Some lyric providers supply a timed instrumental notice instead of a sung line.
        String notice = line.replaceAll("[\\p{P}\\p{Z}\\s]", "");
        if (notice.equals("纯音乐请欣赏") || notice.equals("純音樂請欣賞")) return "";
        return line.codePointCount(0, line.length()) <= 240 ? line : line.substring(0, line.offsetByCodePoints(0, 240));
    }

    boolean timed() { return hasTimedText; }
    int size() { return timed() ? cues.size() : plain.size(); }
    String line(int i) { return i < 0 || i >= size() ? "" : timed() ? cues.get(i).text() : plain.get(i); }
    record Frame(int index, String text, double age, double remaining, List<Mark> marks) {
        int visibleEnd(double songRemaining) {
            double duration = age + Math.min(remaining, songRemaining);
            var glyphs = GRAPHEME.matcher(text);
            if (marks.isEmpty()) {
                int count = (int) glyphs.results().count();
                double typing = Math.min(duration * 0.82, Math.min(4.8, Math.max(0, count - 1) * 0.13));
                if (age >= typing || count <= 1) return text.length();
                int visible = 1 + (int) (age / typing * (count - 1));
                glyphs.reset();
                for (int i = 0; i < visible; i++) glyphs.find();
                return glyphs.end();
            }
            // Enhanced LRC markers give exact starts for words (or characters). Spread the
            // letters of a word between its start and the next marker without shifting that marker.
            int mark = 0, shown = 0;
            while (glyphs.find()) {
                int at = glyphs.start();
                while (mark < marks.size() && marks.get(mark).start() <= at) mark++;
                var left = mark == 0 ? new Mark(0, 0) : marks.get(mark - 1);
                int end = mark == marks.size() ? text.length() : marks.get(mark).start();
                double start = left.afterMs() / 1000.0;
                double stop = mark == marks.size() ? Math.max(start, Math.min(duration, start + (end - left.start()) * 0.13))
                        : marks.get(mark).afterMs() / 1000.0;
                double due = start + (stop - start) * (at - left.start()) / Math.max(1, end - left.start());
                if (due > age + 1e-8) break;
                shown = glyphs.end();
            }
            return shown;
        }
    }

    Frame frame(double seconds, int shiftMs) {
        int index = index(seconds, shiftMs);
        if (index < 0 || cues.get(index).text().isBlank()) return null;
        double time = seconds + shiftMs / 1000.0;
        double remaining = index + 1 == cues.size() ? Double.POSITIVE_INFINITY : cues.get(index + 1).ms() / 1000.0 - time;
        var cue = cues.get(index);
        return new Frame(index, cue.text(), Math.max(0, time - cue.ms() / 1000.0), remaining, cue.marks());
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
