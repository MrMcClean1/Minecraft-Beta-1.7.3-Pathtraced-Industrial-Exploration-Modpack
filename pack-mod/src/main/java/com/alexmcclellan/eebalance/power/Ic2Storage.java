package com.alexmcclellan.eebalance.power;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * IndustrialCraft 2's storage blocks (BatBox, MFE, MFSU) seen from outside: their stored EU and how much they hold,
 * through IC2's own public fields "energy" and "maxStorage". IC2's energy interfaces are package-private, and a
 * classic mod's classes can't be reached any other way from a Fabric mod, so the converters trade with a storage
 * block they touch, which then sends the EU down IC2's cables (or takes it from them) as usual.
 */
final class Ic2Storage {
    private Ic2Storage() {}

    static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    private record Fields(Field energy, Field max) {}
    private static final Map<Class<?>, Fields> FIELDS = new HashMap<>();

    private static Fields fields(BlockEntity be) {
        return FIELDS.computeIfAbsent(be.getClass(), c -> {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                if (!k.getSimpleName().equals("TileEntityElectricBlock")) continue; // IC2's BatBox, MFE and MFSU
                try { return new Fields(k.getField("energy"), k.getField("maxStorage")); } catch (Throwable ignored) {}
            }
            return null;
        });
    }

    /** An IC2 storage block next to (x, y, z), or null. */
    static BlockEntity next(World world, int x, int y, int z) {
        for (int[] s : SIDES) {
            BlockEntity be = world.getBlockEntity(x + s[0], y + s[1], z + s[2]);
            if (be != null && fields(be) != null) return be;
        }
        return null;
    }

    static int energy(BlockEntity storage) {
        try { return fields(storage).energy().getInt(storage); } catch (Throwable t) { return 0; }
    }

    static int room(BlockEntity storage) {
        try { Fields f = fields(storage); return Math.max(0, f.max().getInt(storage) - f.energy().getInt(storage)); } catch (Throwable t) { return 0; }
    }

    /** Adds (or with a negative amount takes) EU. */
    static void add(BlockEntity storage, int eu) {
        try { Fields f = fields(storage); f.energy().setInt(storage, f.energy().getInt(storage) + eu); storage.markDirty(); } catch (Throwable ignored) {}
    }
}
