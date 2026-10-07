package com.alexmcclellan.eebalance;

import net.minecraft.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * What one of an item is worth, for telling an upward exchange from a downward one. Roughly the values the later
 * Equivalent Exchange 2 gave them (cobblestone 1, iron 256, gold 2048, diamond 8192); ores count as what they smelt
 * or break into. Anything not listed has no value here, and exchanges involving it are left alone.
 */
final class Values {
    private Values() {}

    private static final Map<Integer, Double> BY_ID = new HashMap<>(), BY_ID_META = new HashMap<>();

    private static void put(int id, double v) { BY_ID.put(id, v); }
    private static void put(int id, int meta, double v) { BY_ID_META.put(id << 16 | meta, v); }

    static {
        put(1, 1); put(2, 1); put(3, 1); put(4, 1); put(12, 1); put(87, 1); put(20, 1); put(79, 1); put(332, 1); put(80, 4);
        put(13, 4); put(318, 4); put(24, 4); put(88, 49); put(48, 145); put(49, 64); put(81, 8); put(338, 32); put(86, 144);
        put(5, 8); put(17, 32); put(280, 4); put(18, 1); put(6, 32); put(37, 16); put(38, 16); put(39, 32); put(40, 32);
        put(337, 16); put(82, 64); put(336, 16); put(45, 64); put(35, 48); put(287, 12); put(288, 48); put(334, 64);
        put(289, 192); put(352, 144); put(341, 32); put(260, 128); put(344, 32); put(296, 24); put(295, 16); put(353, 32);
        put(263, 128); put(263, 1, 32); put(16, 128); put(331, 64); put(73, 320); put(74, 320); put(348, 384); put(89, 1536);
        put(351, 4, 864); put(22, 7776); put(21, 4320); put(265, 256); put(15, 256); put(42, 2304);
        put(266, 2048); put(14, 2048); put(41, 18432); put(264, 8192); put(56, 8192); put(57, 73728);
        put(325, 768); put(326, 769); put(327, 832); put(335, 832); put(328, 1280); put(329, 192);
        put(345, 1088); put(347, 8256); put(259, 260);
    }

    static double of(ItemStack s) {
        if (s == null) return 0;
        Double v = BY_ID_META.get(s.itemId << 16 | Math.max(0, s.getDamage()));
        if (v == null) v = BY_ID.get(s.itemId);
        return v == null ? 0 : v;
    }
}
