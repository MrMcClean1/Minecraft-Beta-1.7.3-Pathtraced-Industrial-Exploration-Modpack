package com.mrmcclean.eebalance.bots;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.event.registry.MessageListenerRegistryEvent;
import net.modificationstation.stationapi.api.event.registry.MobHandlerRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.network.packet.PacketHelper;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.server.event.entity.TrackEntityEvent;
import net.modificationstation.stationapi.api.util.Identifier;

import java.lang.invoke.MethodHandles;
import java.util.*;

/** Multiplayer for bots in the modpack: entity tracking, mob spawn handler, and periodic bot position sync for minimap/Tab HUD. */
public class BotsStation {
    public static final Identifier SYNC_ID = Identifier.of("eebalance:bot_sync");

    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    @EventListener
    public void track(TrackEntityEvent e) {
        if (e.entityToTrack instanceof BotEntity) e.track(160, 2, true);
    }

    @EventListener
    public void handlers(MobHandlerRegistryEvent e) {
        Registry.register(e.registry, PackBotEntity.ID, PackBotEntity::new);
    }

    @EventListener
    public void messages(MessageListenerRegistryEvent e) {
        Registry.register(e.registry, SYNC_ID, BotsStation::onBotSync);
    }

    private static void onBotSync(PlayerEntity player, MessagePacket pkt) {
        if (Bots.client() && pkt != null) {
            BotsClient.updateRemote(pkt.ints, pkt.strings);
        }
    }

    /** Server-side: broadcast every bot's position, health, archetype, and status in this dimension every 2 seconds. */
    public static void syncWorld(World w) {
        if (w == null || w.isRemote || Bots.client() || w.players.isEmpty()) return;
        if (w.getTime() % 40 != 0) return;
        List<BotEntity> loaded = Bots.bots(w);
        List<BotState.Snapshot> pend = BotState.pendingSnapshots(w);
        Map<String, Object> merged = new LinkedHashMap<>();
        for (BotEntity b : loaded) merged.put(b.botName().toLowerCase(Locale.ROOT), b);
        for (BotState.Snapshot s : pend) merged.putIfAbsent(s.name.toLowerCase(Locale.ROOT), s);

        int n = merged.size();
        int[] ints = new int[n * 4];
        String[] strs = new String[n * 3];
        int i = 0;
        for (Object o : merged.values()) {
            if (o instanceof BotEntity b) {
                ints[i * 4] = (int) Math.floor(b.x);
                ints[i * 4 + 1] = (int) Math.floor(b.y);
                ints[i * 4 + 2] = (int) Math.floor(b.z);
                ints[i * 4 + 3] = Math.max(0, b.health);
                strs[i * 3] = b.botName();
                strs[i * 3 + 1] = b.brain.personality().archetype.label;
                strs[i * 3 + 2] = b.brain.statusLine().replaceAll(",? ?health \\d+/20\\.?", "").replaceAll("\\.$", "");
            } else {
                BotState.Snapshot s = (BotState.Snapshot) o;
                ints[i * 4] = (int) Math.floor(s.x);
                ints[i * 4 + 1] = (int) Math.floor(s.y);
                ints[i * 4 + 2] = (int) Math.floor(s.z);
                ints[i * 4 + 3] = -1; // unloaded chunk
                strs[i * 3] = s.name;
                strs[i * 3 + 1] = Personality.forName(s.name).archetype.label;
                strs[i * 3 + 2] = "unloaded chunk";
            }
            i++;
        }
        for (Object po : w.players) {
            if (!(po instanceof PlayerEntity p)) continue;
            try {
                MessagePacket pkt = new MessagePacket(SYNC_ID);
                pkt.ints = ints;
                pkt.strings = strs;
                PacketHelper.sendTo(p, pkt);
            } catch (Throwable ignored) {}
        }
    }
}
