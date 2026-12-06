package com.mrmcclean.eebalance.smp;

import net.minecraft.world.World;
import net.modificationstation.stationapi.api.util.Identifier;

import java.lang.reflect.Field;

/**
 * Runtime hook targets invoked by bytecode injected via {@link ClassicSmpTransformer}.
 * Must not directly reference client-only Minecraft classes so it loads cleanly on dedicated servers.
 */
public final class ClassicSmpHooks {
    private static Field mcWorldField;
    private static boolean worldFieldResolved;

    private ClassicSmpHooks() {}

    public static Identifier identifierOf(String id) {
        return Identifier.of(id);
    }

    /** Replaces client-only Minecraft.getMinecraftDir() calls in transcompiled server mods. */
    public static java.io.File getServerDir() {
        return new java.io.File(".");
    }

    /** Replaces client-only Minecraft.getAppDir(String) calls in transcompiled server mods. */
    public static java.io.File getServerDir(String appName) {
        return new java.io.File(".");
    }

    /** Called when a client changes a Wireless Redstone TileEntity frequency in SMP. */
    public static void onWirelessFreqChanged(Object tileEntity, String freq) {
        if (net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT) {
            ClassicGuiClient.sendWirelessFreq(tileEntity, freq);
        }
    }

    /**
     * Returns true when running on a Minecraft client whose current world is a multiplayer remote world
     * (World.isRemote == true). Used to stop single-player-only client tick loops (like Twilight Forest's
     * local portal scanner) from executing in SMP.
     */
    public static boolean isClientRemoteWorld(Object minecraft) {
        if (minecraft == null) return false;
        try {
            if (!worldFieldResolved) {
                resolveWorldField(minecraft);
            }
            if (mcWorldField == null) return false;
            Object world = mcWorldField.get(minecraft);
            return world instanceof World w && w.isRemote;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static synchronized void resolveWorldField(Object minecraft) {
        if (worldFieldResolved) return;
        try {
            for (Field f : minecraft.getClass().getFields()) {
                if (World.class.isAssignableFrom(f.getType())) {
                    mcWorldField = f;
                    break;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            worldFieldResolved = true;
        }
    }
}
