package com.alexmcclellan.eebalance;

import com.alexmcclellan.eebalance.mixin.BlockItemAccessor;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;

/**
 * Pack fix for classic ModLoader mods under StationAPI (IndustrialCraft 2): their blocks get numbers above 255
 * and their block items are stored under different numbers, but the mod still makes item stacks from the block
 * number (what a block drops, recipe ingredients, smelting inputs). Those stacks named an item that doesn't exist:
 * copper and tin ore, rubber wood and machines dropped nothing usable, and recipes needing a machine casing or
 * rubber wood could never be made. This turns such a block number into its block item's number.
 */
public final class ItemIds {
    private ItemIds() {}

    private static int[] blockToItem = new int[0];
    private static int knownItems = -1;

    /** The item number to use for this one: unchanged when it's a real item, else the item that places block {@code id}. */
    public static int fix(int id) {
        Item[] items = Item.ITEMS;
        if (id < 0 || id >= items.length || items[id] != null) return id;
        if (id >= Block.BLOCKS.length || Block.BLOCKS[id] == null) return id;
        int found = lookup(id);
        if (found <= 0) { rebuild(); found = lookup(id); } // items made since the last look
        return found > 0 ? found : id;
    }

    private static int lookup(int block) { return block < blockToItem.length ? blockToItem[block] : 0; }

    private static synchronized void rebuild() {
        Item[] items = Item.ITEMS;
        int count = 0;
        for (Item it : items) if (it != null) count++;
        if (count == knownItems) return; // nothing new since last time
        knownItems = count;
        int[] map = new int[Block.BLOCKS.length];
        for (int i = items.length - 1; i >= 0; i--) { // lowest number wins
            if (!(items[i] instanceof BlockItem bi)) continue;
            int b = ((BlockItemAccessor) bi).eebalance$blockId();
            if (b > 0 && b < map.length && items[b] == null) map[b] = i;
        }
        blockToItem = map;
    }
}
