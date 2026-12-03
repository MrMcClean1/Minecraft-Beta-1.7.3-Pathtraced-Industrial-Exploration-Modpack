package com.mrmcclean.eebalance.bots;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.event.registry.EntityHandlerRegistryEvent;
import net.modificationstation.stationapi.api.event.registry.MessageListenerRegistryEvent;
import net.modificationstation.stationapi.api.event.registry.MobHandlerRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.network.packet.PacketHelper;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.server.event.entity.TrackEntityEvent;
import net.modificationstation.stationapi.api.util.Identifier;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.util.*;

/** Multiplayer for bots and missing mod entity handlers: tracking, spawn handlers, and periodic bot position sync. */
public class BotsStation {
    public static final Identifier SYNC_ID = Identifier.of("eebalance:bot_sync");
    public static final Identifier NCT_FALLING_ID = Identifier.of("eebalance:nct_falling_block");
    public static final Identifier UNHOLY_LIGHTNING_ID = Identifier.of("eebalance:unholy_lightning_arrow");
    public static final Identifier UNHOLY_EXPLOSIVE_ID = Identifier.of("eebalance:unholy_explosive_arrow");
    private static final Identifier AETHER_HOMESHOT_ID = Identifier.of("aether:HomeShot");

    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    @EventListener
    public void track(TrackEntityEvent e) {
        if (e.entityToTrack instanceof BotEntity) e.track(160, 2, true);
    }

    @EventListener
    public void handlers(MobHandlerRegistryEvent e) {
        Registry.register(e.registry, PackBotEntity.ID, PackBotEntity::new);
        // Aether's EntityHomeShot implements MobSpawnDataProvider with "aether:HomeShot" but never registered a client handler.
        if (e.registry.get(AETHER_HOMESHOT_ID) == null) {
            try {
                Class<?> cls = Class.forName("com.matthewperiut.aether.entity.projectile.EntityHomeShot");
                Constructor<?> ctor = cls.getConstructor(World.class);
                Registry.register(e.registry, AETHER_HOMESHOT_ID, world -> {
                    try { return (LivingEntity) ctor.newInstance(world); } catch (Throwable t) { return null; }
                });
            } catch (Throwable ignored) {}
        }
    }

    @EventListener
    public void entityHandlers(EntityHandlerRegistryEvent e) {
        // It's Not Copper Tools' falling block entity (paired with NctFallingBlockSpawnMixin).
        if (e.registry.get(NCT_FALLING_ID) == null) {
            try {
                Class<?> cls = Class.forName("io.github.GlacialSkyfarer.notcoppertools.entity.NCTFallingBlockEntity");
                Constructor<?> ctor = cls.getConstructor(World.class, double.class, double.class, double.class, int.class);
                Registry.register(e.registry, NCT_FALLING_ID, (world, x, y, z) -> {
                    try { return (Entity) ctor.newInstance(world, x, y, z, 0); } catch (Throwable t) { return null; }
                });
            } catch (Throwable ignored) {}
        }
        registerPosEntity(e, UNHOLY_LIGHTNING_ID, "io.github.kaosreven.aetherex.entity.projectile.EntityLightningUnholyArrow");
        registerPosEntity(e, UNHOLY_EXPLOSIVE_ID, "io.github.kaosreven.aetherex.entity.projectile.EntityExplosiveUnholyArrow");
    }

    private static void registerPosEntity(EntityHandlerRegistryEvent e, Identifier id, String className) {
        if (e.registry.get(id) != null) return;
        try {
            Class<?> cls = Class.forName(className);
            Constructor<?> ctor = cls.getConstructor(World.class, double.class, double.class, double.class);
            Registry.register(e.registry, id, (world, x, y, z) -> {
                try { return (Entity) ctor.newInstance(world, x, y, z); } catch (Throwable t) { return null; }
            });
        } catch (Throwable ignored) {}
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
