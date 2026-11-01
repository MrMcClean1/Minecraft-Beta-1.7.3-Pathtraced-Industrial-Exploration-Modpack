package com.mrmcclean.eebalance.bots;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.modificationstation.stationapi.api.event.registry.MobHandlerRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.server.event.entity.TrackEntityEvent;

import java.lang.invoke.MethodHandles;

/** Multiplayer for bots in the modpack: the server tracks them like players' pets, clients build them from the spawn data. */
public class BotsStation {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    @EventListener
    public void track(TrackEntityEvent e) {
        if (e.entityToTrack instanceof BotEntity) e.track(160, 2, true);
    }

    @EventListener
    public void handlers(MobHandlerRegistryEvent e) {
        Registry.register(e.registry, PackBotEntity.ID, PackBotEntity::new);
    }
}
