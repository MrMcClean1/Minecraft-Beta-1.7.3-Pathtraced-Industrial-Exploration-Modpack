package com.alexmcclellan.eebalance;

import net.minecraft.item.Item;

/**
 * Pack tweak: signs stack to 16 and doors to 64, as in later Minecraft (Beta has 1). Food, snowballs and eggs are
 * FoodStacks' (its own mod in the pack). Runs on clients and servers alike, so both agree on the sizes.
 */
final class StackSizes {
    private StackSizes() {}

    static void apply() {
        set(Item.SIGN, 16);
        set(Item.WOODEN_DOOR, 64);
        set(Item.IRON_DOOR, 64);
    }

    private static void set(Item item, int count) {
        if (item != null && item.getMaxCount() < count) item.setMaxCount(count);
    }
}
