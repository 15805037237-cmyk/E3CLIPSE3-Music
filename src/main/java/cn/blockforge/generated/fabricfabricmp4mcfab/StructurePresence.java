package cn.blockforge.generated.fabricfabricmp4mcfab;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class StructurePresence {
    private static final int CAP = 32, ID_LENGTH = 256;
    private static final Map<UUID, State> sent = new HashMap<>();
    private record State(At payload, int tick) {}

    record At(Identifier dimension, List<Identifier> structures) implements CustomPacketPayload {
        static final Type<At> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ServerMusic.MOD_ID, "structure_presence_v1"));
        static final StreamCodec<RegistryFriendlyByteBuf, At> CODEC = StreamCodec.ofMember(At::write, At::read);
        private static At read(RegistryFriendlyByteBuf in) {
            var dimension = Identifier.parse(in.readUtf(ID_LENGTH));
            int count = in.readVarInt();
            if (count < 0 || count > CAP) throw new IllegalArgumentException("Invalid structure presence size");
            List<Identifier> ids = new ArrayList<>(count);
            for (int i = 0; i < count; i++) ids.add(Identifier.parse(in.readUtf(ID_LENGTH)));
            return new At(dimension, List.copyOf(ids));
        }
        private void write(RegistryFriendlyByteBuf out) {
            out.writeUtf(dimension.toString(), ID_LENGTH);
            out.writeVarInt(structures.size());
            for (var id : structures) out.writeUtf(id.toString(), ID_LENGTH);
        }
        @Override public Type<At> type() { return TYPE; }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(At.TYPE, At.CODEC);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> sent.clear());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> sent.remove(handler.player.getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int tick = server.getTickCount();
            for (var player : server.getPlayerList().getPlayers()) {
                if (Math.floorMod(tick + player.getId(), 10) != 0 || !ServerPlayNetworking.canSend(player, At.TYPE)) continue;
                var dimension = player.level().dimension().identifier();
                if (dimension.toString().length() > ID_LENGTH) continue;
                var payload = new At(dimension, structuresAt(player));
                var last = sent.get(player.getUUID());
                if (last == null || !payload.equals(last.payload()) || tick - last.tick() >= 100) {
                    ServerPlayNetworking.send(player, payload);
                    sent.put(player.getUUID(), new State(payload, tick));
                }
            }
        });
    }

    private static List<Identifier> structuresAt(ServerPlayer player) {
        var position = player.blockPosition();
        var level = player.level();
        var source = level.getChunkSource();
        var chunk = source.getChunkNow(position.getX() >> 4, position.getZ() >> 4);
        if (chunk == null || chunk.getAllReferences().isEmpty()) return List.of();
        var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        List<Identifier> found = new ArrayList<>();
        for (var entry : chunk.getAllReferences().entrySet()) {
            var structure = entry.getKey();
            var id = registry.getKey(structure);
            if (id == null || id.toString().length() > ID_LENGTH) continue;
            var starts = entry.getValue().iterator();
            while (starts.hasNext()) {
                long key = starts.nextLong();
                // Never generate or synchronously load terrain just to select music.
                var origin = source.getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
                if (origin == null) continue;
                var start = origin.getStartForStructure(structure);
                if (start != null && start.isValid() && level.structureManager().structureHasPieceAt(position, start)) {
                    found.add(id);
                    break;
                }
            }
        }
        return found.stream().sorted(Comparator.comparing(Identifier::toString)).limit(CAP).toList();
    }
}
