package com.alexmcclellan.eebalance.power;

import net.fabricmc.loader.api.FabricLoader;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.block.Block;
import net.modificationstation.stationapi.api.event.block.entity.BlockEntityRegisterEvent;
import net.modificationstation.stationapi.api.event.registry.BlockRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.util.Namespace;

import java.lang.invoke.MethodHandles;

/** Registers the converters (only with BuildCraft installed: they are BuildCraft machines on one side). */
public class PowerListener {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    public static final Namespace NAMESPACE = Namespace.of("eebalance");
    public static Block euToMj, mjToEu;

    private static boolean enabled() { return FabricLoader.getInstance().isModLoaded("buildcraft"); }

    @EventListener
    public void registerBlocks(BlockRegistryEvent event) {
        if (!enabled()) return;
        euToMj = new ConverterBlock(NAMESPACE.id("eu_to_mj_converter"), true).setTranslationKey(NAMESPACE, "eu_to_mj_converter");
        mjToEu = new ConverterBlock(NAMESPACE.id("mj_to_eu_converter"), false).setTranslationKey(NAMESPACE, "mj_to_eu_converter");
    }

    @EventListener
    public void registerBlockEntities(BlockEntityRegisterEvent event) {
        if (!enabled()) return;
        event.register(NAMESPACE.id("eu_to_mj_converter"), EuToMjBlockEntity.class);
        event.register(NAMESPACE.id("mj_to_eu_converter"), MjToEuBlockEntity.class);
    }
}
