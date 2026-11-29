package com.mrmcclean.eebalance.blocks;

/**
 * Spawn areas on a server: Beta keeps every dimension's spawn area loaded (128 blocks around it, never unloaded),
 * which on a Raspberry Pi is about 870 chunks for the Nether, Skylands and Aether with nobody there. Only the
 * Overworld's stays; the others are neither prepared at startup nor kept (ServerSpawnAreasMixin, ChunkLoaderKeepMixin).
 * other-dimension-spawns=true in server.properties keeps Beta's way.
 */
public final class SpawnAreas {
    private SpawnAreas() {}

    public static volatile boolean keepOthers = false;
}
