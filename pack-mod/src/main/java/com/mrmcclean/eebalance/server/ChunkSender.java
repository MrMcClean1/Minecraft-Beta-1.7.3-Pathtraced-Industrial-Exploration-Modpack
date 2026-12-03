package com.mrmcclean.eebalance.server;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.ServerWorld;
import net.modificationstation.stationapi.impl.packet.FlattenedChunkDataS2CPacket;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Pack fix for players losing the connection after a far teleport while the server is busy (new land, lighting).
 * Beta's server sends a player their next chunk only when that player's movement packet arrives (one chunk each time,
 * and only with fewer than 4 chunk-type packets already waiting), and Beta's client sends no movement while the ground
 * around it hasn't arrived. After a far teleport the one chunk sent with the teleport could miss, and then neither
 * side moved: the client sat waiting for ground, sent nothing, and the server dropped it after 60 s.
 * Here, a player with chunks still to come and no movement packet for a second gets them anyway, nearest first, a
 * few a tick, the same packets Beta would send. Only chunks the server has loaded (others wait for Beta's own way). If
 * sending ever fails it stops for good and says so in the log, rather than stopping the server.
 */
public final class ChunkSender {
    private ChunkSender() {}

    private static final Map<ServerPlayerEntity, Long> lastMove = new WeakHashMap<>();
    private static final int PER_TICK = 4;
    private static boolean off;

    /** A movement packet from this player arrived (Beta sends their next chunk then). */
    public static void moved(ServerPlayerEntity p) {
        lastMove.put(p, System.currentTimeMillis());
    }

    public static void tick(MinecraftServer server) {
        if (off) return;
        try { send(server); } catch (RuntimeException e) {
            off = true;
            Chat.LOG.warning("[EE Balance] Sending chunks to players waiting for ground failed and is off until restart: " + e);
        }
    }

    private static void send(MinecraftServer server) {
        long now = System.currentTimeMillis();
        for (Object o : server.playerManager.players) {
            if (!(o instanceof ServerPlayerEntity p) || p.networkHandler == null || p.networkHandler.disconnected) continue;
            List<ChunkPos> pending = p.pendingChunkUpdates;
            if (pending.isEmpty() || now - lastMove.getOrDefault(p, now) < 1000) continue;
            ServerWorld w = server.getWorld(p.dimensionId);
            int px = (int) Math.floor(p.x) >> 4, pz = (int) Math.floor(p.z) >> 4;
            for (int sent = 0; sent < PER_TICK && !pending.isEmpty() && p.networkHandler.getBlockDataSendQueueSize() < PER_TICK * 2; sent++) {
                ChunkPos best = null;
                int bestD = Integer.MAX_VALUE;
                for (ChunkPos c : pending) {
                    if (!w.chunkCache.isChunkLoaded(c.x, c.z)) continue;
                    int d = Math.max(Math.abs(c.x - px), Math.abs(c.z - pz));
                    if (d < bestD) { bestD = d; best = c; }
                }
                if (best == null) break;
                pending.remove(best);
                // StationAPI sends its own chunk packet in place of Beta's (its chunks are stored its way), as in Beta's own sending
                p.networkHandler.sendPacket(new FlattenedChunkDataS2CPacket(w, best.x, best.z));
                for (Object be : w.getBlockEntities(best.x * 16, 0, best.z * 16, best.x * 16 + 16, 128, best.z * 16 + 16)) {
                    Packet packet = ((BlockEntity) be).createUpdatePacket();
                    if (packet != null) p.networkHandler.sendPacket(packet);
                }
            }
        }
    }
}
