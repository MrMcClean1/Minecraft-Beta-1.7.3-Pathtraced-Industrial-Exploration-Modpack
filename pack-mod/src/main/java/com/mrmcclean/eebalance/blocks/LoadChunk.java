package com.mrmcclean.eebalance.blocks;

import net.minecraft.world.World;

/** Loads a chunk if it isn't. A server's getChunk only hands back an empty stand-in for an unloaded chunk: load it there. */
public final class LoadChunk {
    private LoadChunk() {}

    public static void at(World w, int cx, int cz) {
        try {
            if (w.isPosLoaded(cx << 4, 64, cz << 4)) return;
            if (w instanceof net.minecraft.world.ServerWorld sw && sw.chunkCache != null) sw.chunkCache.loadChunk(cx, cz);
            else w.getChunk(cx, cz);
        } catch (Throwable ignored) {}
    }
}
