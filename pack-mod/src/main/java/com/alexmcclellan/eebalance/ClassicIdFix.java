package com.alexmcclellan.eebalance;

import net.minecraft.block.Block;

/**
 * Classic mods whose blocks StationAPI (through Apron) gave other numbers than the ones they asked for, but which
 * keep the old number in a field of their own and use it: Wireless Redstone drops its receiver, transmitter and
 * clocker as that number, and saving such a dropped item (no item has it) stops the game. Each field is pointed at
 * its block's real number.
 */
final class ClassicIdFix {
    private ClassicIdFix() {}

    // mod class, field holding the block, field holding its number
    private static final String[][] FIELDS = {
            {"mod_WirelessRedstone", "blockWirelessR", "rxID"},
            {"mod_WirelessRedstone", "blockWirelessT", "txID"},
            {"mod_WirelessClocker", "blockClock", "clockID"},
    };

    static void apply() {
        int fixed = 0;
        for (String[] f : FIELDS) {
            Class<?> c = find(f[0]);
            if (c == null) continue;
            try {
                Block b = (Block) c.getField(f[1]).get(null);
                java.lang.reflect.Field id = c.getField(f[2]);
                if (b != null && id.getInt(null) != b.id) { id.setInt(null, b.id); fixed++; }
            } catch (Throwable t) {
                EEBalance.LOG.warn("Pack fix: couldn't check {}.{}: {}", f[0], f[2], t.toString());
            }
        }
        if (fixed > 0) EEBalance.LOG.info("Pack fix: {} classic mod block number(s) pointed at the block's real number", fixed);
    }

    private static Class<?> find(String name) {
        for (String n : new String[]{"net.minecraft." + name, name}) {
            try { return Class.forName(n, true, ClassicIdFix.class.getClassLoader()); } catch (Throwable ignored) {}
        }
        return null;
    }
}
