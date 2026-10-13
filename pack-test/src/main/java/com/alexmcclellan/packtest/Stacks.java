package com.alexmcclellan.packtest;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import static com.alexmcclellan.packtest.PackTest.check;


/** Stack sizes: FoodStacks (food, snowballs, eggs) and the pack's own (signs, doors). */
final class Stacks {
    private Stacks() {}

    private static final int[][] EXPECTED = {
            // id, stack size
            {260, 8}, {282, 8}, {297, 8}, {319, 8}, {320, 8}, {322, 8}, {349, 8}, {350, 8}, {354, 8}, // food and cake
            {332, 64}, {344, 64},                                                                      // snowballs, eggs
            {323, 16}, {324, 64}, {330, 64},                                                           // sign, wooden and iron door
            {357, 8},                                                                                  // cookies stay as Beta has them
            {326, 1}, {327, 1}, {335, 1}, {268, 1},                                                    // water and lava buckets, milk, a sword: still 1
    };

    static void sizes(Minecraft mc) {
        for (int[] e : EXPECTED) {
            Item it = Item.ITEMS[e[0]];
            int got = it == null ? -1 : it.getMaxCount();
            check(got == e[1], (it == null ? "item " + e[0] : it.getTranslatedName() + " (" + e[0] + ")") + " stacks to " + e[1] + (got == e[1] ? "" : " (it stacks to " + got + ")"));
        }
    }

    /** Eating one stew from a stack of 8 leaves 7 and gives a bowl (Beta swaps the held stack for the bowl). */
    static void stew(Minecraft mc) {
        var inv = mc.player.inventory;
        ItemStack[] saved = inv.main.clone();
        try {
            java.util.Arrays.fill(inv.main, null);
            int slot = inv.selectedSlot;
            ItemStack stew = new ItemStack(282, 8, 0);
            inv.main[slot] = stew;
            mc.player.health = 10;
            ItemStack after = stew.getItem().use(stew, mc.world, mc.player);
            if (after != stew || after.count != 8) inv.main[slot] = after != null && after.count > 0 ? after : null; // as interactItem does
            int stews = 0, bowls = 0;
            for (ItemStack s : inv.main) if (s != null) { if (s.itemId == 282) stews += s.count; if (s.itemId == 281) bowls += s.count; }
            check(stews == 7 && bowls == 1, "eating one of 8 mushroom stews leaves 7 and a bowl (left " + stews + " stew, " + bowls + " bowl)");
            check(mc.player.health > 10, "the stew healed (health " + mc.player.health + ")");
        } finally {
            System.arraycopy(saved, 0, inv.main, 0, saved.length);
            mc.player.health = 20;
        }
    }
}
