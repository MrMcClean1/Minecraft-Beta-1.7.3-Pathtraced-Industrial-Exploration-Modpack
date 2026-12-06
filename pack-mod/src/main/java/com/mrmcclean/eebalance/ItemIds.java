package com.mrmcclean.eebalance;

import com.mrmcclean.eebalance.mixin.BlockItemAccessor;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;

/**
 * Pack fix for classic ModLoader mods under StationAPI (IndustrialCraft 2, Equivalent Exchange, etc.):
 * their blocks get numbers above 255 and their block items are stored under different numbers,
 * and StationAPI remaps those IDs again when loading an existing world. This turns a raw block ID
 * (where Item.ITEMS[id] == null) into its current post-remap BlockItem ID.
 */
public final class ItemIds {
    private ItemIds() {}

    private static volatile int[] blockToItem = new int[0];

    /** The item number to use for this one: unchanged when it's a real item, else the item that places block {@code id}. */
    public static int fix(int id) {
        Item[] items = Item.ITEMS;
        if (id <= 0 || id >= items.length || items[id] != null) return id;
        Block[] blocks = Block.BLOCKS;
        if (id >= blocks.length || blocks[id] == null) return id;

        // 1. StationAPI's Block.asItem() is always post-remap accurate in O(1)
        try {
            Item asItem = blocks[id].asItem();
            if (asItem != null && asItem.id > 0 && asItem.id < items.length && items[asItem.id] != null) {
                return asItem.id;
            }
        } catch (Throwable ignored) {}

        // 2. Fallback table scan, validating cached entry against current post-remap Item.ITEMS
        int found = lookupValid(id, items);
        if (found <= 0) {
            rebuild();
            found = lookupValid(id, items);
        }
        return found > 0 ? found : id;
    }

    private static int lookupValid(int blockId, Item[] items) {
        int[] map = blockToItem;
        if (blockId >= map.length) return 0;
        int itemId = map[blockId];
        if (itemId <= 0 || itemId >= items.length) return 0;
        Item it = items[itemId];
        if (!(it instanceof BlockItem bi)) return 0;
        return ((BlockItemAccessor) bi).eebalance$blockId() == blockId ? itemId : 0;
    }

    private static synchronized void rebuild() {
        Item[] items = Item.ITEMS;
        int[] map = new int[Block.BLOCKS.length];
        for (int i = items.length - 1; i >= 0; i--) { // lowest number wins
            if (!(items[i] instanceof BlockItem bi)) continue;
            int b = ((BlockItemAccessor) bi).eebalance$blockId();
            if (b > 0 && b < map.length && items[b] == null) map[b] = i;
        }
        blockToItem = map;
    }
}
