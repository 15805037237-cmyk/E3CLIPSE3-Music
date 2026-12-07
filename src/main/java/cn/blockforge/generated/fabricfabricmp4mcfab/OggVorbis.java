package cn.blockforge.generated.fabricfabricmp4mcfab;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Checks one bounded, non-chained Vorbis stream without loading a decoder on the server. */
final class OggVorbis {
    private static final int[] CRC = new int[256];
    static {
        for (int i = 0; i < CRC.length; i++) {
            int v = i << 24;
            for (int j = 0; j < 8; j++) v = (v << 1) ^ (v < 0 ? 0x04c11db7 : 0);
            CRC[i] = v;
        }
    }

    static int duration(Path file, int bytes, int maxMs) throws IOException {
        if (bytes < 58 || bytes > MusicNet.MAX_FILE || Files.size(file) != bytes) throw invalid();
        try (var in = new BufferedInputStream(Files.newInputStream(file))) {
            return duration(in, bytes, maxMs);
        }
    }

    private static int duration(InputStream in, int left, int maxMs) throws IOException {
        byte[] header = new byte[27], lace = new byte[255], page = new byte[65025], first = new byte[30];
        int serial = 0, sequence = 0, packet = 0, packetSize = 0, rate = 0;
        long frames = 0;
        while (left >= header.length) {
            read(in, header, header.length);
            left -= header.length;
            int flags = header[5] & 255, segments = header[26] & 255;
            long granule = le64(header, 6);
            if (le32(header, 0) != 0x5367674f || header[4] != 0 || (flags & ~7) != 0 || segments == 0
                    || ((flags & 2) != 0) != (sequence == 0) || ((flags & 1) != 0) != (packetSize != 0)
                    || granule < -1 || le32(header, 18) != sequence) throw invalid();
            if (sequence == 0) serial = le32(header, 14);
            else if (serial != le32(header, 14)) throw invalid();
            sequence++;
            if (left < segments) throw invalid();
            read(in, lace, segments);
            int size = 0;
            for (int i = 0; i < segments; i++) size += lace[i] & 255;
            if (left - segments < size) throw invalid();
            read(in, page, size);
            left -= segments + size;
            int expected = le32(header, 22);
            for (int i = 22; i < 26; i++) header[i] = 0;
            if (crc(crc(crc(0, header, header.length), lace, segments), page, size) != expected) throw invalid();
            for (int i = 0, pos = 0; i < segments; i++) {
                int n = lace[i] & 255;
                if (packetSize < first.length)
                    System.arraycopy(page, pos, first, packetSize, Math.min(n, first.length - packetSize));
                pos += n;
                packetSize += n;
                if (packetSize > (packet < 3 ? 262144 : 65536)) throw invalid();
                if (n == 255) continue;
                if (packet < 3) {
                    if (packetSize < 7 || first[0] != (packet == 0 ? 1 : packet == 1 ? 3 : 5)
                            || first[1] != 'v' || first[2] != 'o' || first[3] != 'r' || first[4] != 'b' || first[5] != 'i' || first[6] != 's') throw invalid();
                    if (packet == 0) {
                        if (packetSize != 30 || sequence != 1 || segments != 1 || le32(first, 7) != 0
                                || (first[11] != 1 && first[11] != 2) || (first[29] & 1) == 0) throw invalid();
                        rate = le32(first, 12);
                        int small = first[28] & 15, large = (first[28] & 255) >>> 4;
                        if (rate < 8000 || rate > 48000 || small < 6 || large > 13 || small > large) throw invalid();
                    }
                } else if (packetSize == 0 || (first[0] & 1) != 0) {
                    throw invalid();
                }
                packet++;
                packetSize = 0;
            }
            if (granule >= 0) {
                if (granule < frames || granule > (long) rate * maxMs / 1000) throw invalid();
                frames = granule;
            }
            if ((flags & 4) != 0) {
                if (left != 0 || packet < 4 || packetSize != 0 || granule <= 0 || rate == 0) throw invalid();
                return (int) Math.max(1, frames * 1000 / rate);
            }
        }
        throw invalid();
    }

    private static int crc(int value, byte[] data, int len) {
        for (int i = 0; i < len; i++) value = (value << 8) ^ CRC[((value >>> 24) ^ data[i]) & 255];
        return value;
    }
    private static int le32(byte[] b, int i) {
        return (b[i] & 255) | (b[i+1] & 255) << 8 | (b[i+2] & 255) << 16 | b[i+3] << 24;
    }
    private static long le64(byte[] b, int i) { return (le32(b, i) & 0xffffffffL) | (long) le32(b, i+4) << 32; }
    private static void read(InputStream in, byte[] b, int len) throws IOException {
        if (in.readNBytes(b, 0, len) != len) throw invalid();
    }
    private static IOException invalid() { return new IOException("Invalid or unsupported Ogg Vorbis stream"); }
}
