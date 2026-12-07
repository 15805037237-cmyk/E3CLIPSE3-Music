package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.UUID;

final class MusicNet {
    static final int CHUNK = 8192, MAX_FILE = 16 * 1024 * 1024, PAGE = 10, NAME = 96;
    static final int LIBRARY = 0, SHARE = 1, LISTEN = 2;
    static final int HELLO = 0, PREF = 1, LIST = 2, UPLOAD = 3, DATA = 4, GET = 5,
            OFFER = 6, ANSWER = 7, READY = 8, REMOVE = 9, FILE_ACK = 10;
    static final int RULES = 0, NOTICE = 1, PAGE_START = 2, ROW = 3, UPLOAD_OK = 4, FILE = 5,
            PART = 6, INVITE = 7, START = 8, PAGE_END = 9, FILE_END = 10, UPLOAD_ACK = 11, OFFER_OK = 12;
    static final int ENABLED = 1, UPLOADS = 2, LIBRARY_ON = 4, SHARES = 8, LISTENS = 16, VORBIS = 32;
    static final UUID ZERO = new UUID(0, 0);
    static final byte[] EMPTY = new byte[0];

    record Track(UUID id, String title, int bytes, int ms) {
        Track(RegistryFriendlyByteBuf b) { this(b.readUUID(), b.readUtf(NAME), b.readVarInt(), b.readVarInt()); }
        void write(RegistryFriendlyByteBuf b) { b.writeUUID(id); b.writeUtf(title, NAME); b.writeVarInt(bytes); b.writeVarInt(ms); }
        boolean valid() { return !id.equals(ZERO) && !title.isBlank() && bytes > 0 && bytes <= MAX_FILE && ms > 0 && ms <= 3_600_000; }
    }

    record Request(int op, UUID id, UUID peer, int a, int b, String name, byte[] data) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ServerMusic.MOD_ID, "music_req_v1"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.ofMember(Request::write, Request::new);
        Request(RegistryFriendlyByteBuf in) {
            this(in.readUnsignedByte(), in.readUUID(), in.readUUID(), in.readVarInt(), in.readVarInt(), in.readUtf(NAME), in.readByteArray(CHUNK));
        }
        void write(RegistryFriendlyByteBuf out) {
            out.writeByte(op); out.writeUUID(id); out.writeUUID(peer); out.writeVarInt(a); out.writeVarInt(b);
            out.writeUtf(name, NAME); out.writeByteArray(data);
        }
        @Override public Type<Request> type() { return TYPE; }
    }

    record Reply(int op, UUID id, int a, int b, String text, Track track, byte[] data) implements CustomPacketPayload {
        static final Type<Reply> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ServerMusic.MOD_ID, "music_reply_v1"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.ofMember(Reply::write, Reply::new);
        Reply(RegistryFriendlyByteBuf in) {
            this(in.readUnsignedByte(), in.readUUID(), in.readVarInt(), in.readVarInt(), in.readUtf(NAME),
                    in.readBoolean() ? new Track(in) : null, in.readByteArray(CHUNK));
        }
        void write(RegistryFriendlyByteBuf out) {
            out.writeByte(op); out.writeUUID(id); out.writeVarInt(a); out.writeVarInt(b); out.writeUtf(text, NAME);
            out.writeBoolean(track != null); if (track != null) track.write(out); out.writeByteArray(data);
        }
        @Override public Type<Reply> type() { return TYPE; }
    }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Request.TYPE, Request.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Reply.TYPE, Reply.CODEC);
    }

    static Request req(int op, UUID id, int a) { return new Request(op, id, ZERO, a, 0, "", EMPTY); }
    static Reply reply(int op, UUID id, int a, int b) { return new Reply(op, id, a, b, "", null, EMPTY); }
    static String clean(String value) {
        if (value == null) return "";
        var out = new StringBuilder();
        value.codePoints().filter(c -> !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT && c != '§')
                .limit(NAME / 2).forEach(out::appendCodePoint);
        return out.toString().strip();
    }
}
