package com.mrmcclean.eebalance.endgame;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.modificationstation.stationapi.api.client.event.texture.TextureRegisterEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;

import java.lang.invoke.MethodHandles;

/** The trophies' pictures (assets/eebalance/stationapi/textures/item). */
public class EndGameTextures {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    @EventListener
    public void registerTextures(TextureRegisterEvent event) {
        for (int i = 0; i < 3; i++)
            if (EndGameItems.TROPHIES[i] != null) EndGameItems.TROPHIES[i].setTexture(EndGameItems.NAMESPACE.id("item/" + EndGameItems.IDS[i]));
    }
}
