package com.mrmcclean.eebalance;

import net.minecraft.block.Block;

/**
 * The number sent with the block break effect (world event 2001). StationAPI moved the metadata from bit 8 to bit 28
 * (block numbers can be far past 255 there), so Beta's {@code id + meta * 256} reads as one huge block number and
 * crashes the client that draws it: oak leaves with meta 8 came out as block 2066.
 */
public final class BreakEffect {
    private BreakEffect() {}

    public static int data(int id, int meta) {
        return id | (meta & 7) << 28; // (meta 8 and up are leaf decay flags: no part of how the bits look)
    }

    /** A number that can't be read the StationAPI way (no such block), read Beta's way instead; else unchanged. */
    public static int safe(int data) {
        int id = data & 0x0FFFFFFF;
        if (id == 0 || id < Block.BLOCKS.length && Block.BLOCKS[id] != null) return data;
        int old = data & 0xFF, meta = data >> 8 & 0xFF;
        return old > 0 && old < Block.BLOCKS.length && Block.BLOCKS[old] != null ? data(old, meta) : 0;
    }
}
