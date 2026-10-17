package com.mrmcclean.eebalance.endgame;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.item.Item;
import net.modificationstation.stationapi.api.event.registry.ItemRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.template.item.TemplateItem;
import net.modificationstation.stationapi.api.util.Namespace;

import java.lang.invoke.MethodHandles;

/** The three boss trophies (End game: bronze from the Slider, silver from the Valkyrie Queen, gold from the Sun Spirit). */
public class EndGameItems {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    public static final Namespace NAMESPACE = Namespace.of("eebalance");
    public static final String[] IDS = {"bronze_trophy", "silver_trophy", "gold_trophy"};
    public static final Item[] TROPHIES = new Item[3];

    @EventListener
    public void registerItems(ItemRegistryEvent event) {
        for (int i = 0; i < 3; i++)
            TROPHIES[i] = new TemplateItem(NAMESPACE.id(IDS[i])).setTranslationKey(NAMESPACE, IDS[i]).setMaxCount(16);
    }

    public static int trophy(int tier) { return tier >= 0 && tier < 3 && TROPHIES[tier] != null ? TROPHIES[tier].id : -1; }
}
