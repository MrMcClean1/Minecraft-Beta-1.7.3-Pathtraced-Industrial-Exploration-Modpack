package com.mrmcclean.eebalance.server;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ServerWorld;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * New-land benchmark, for finding what makes generating land slow on a server: with a file named genbench next to the
 * server, the first tick generates 11 x 11 chunks far out in the Overworld (around x, z = 8000 or the number in the
 * file), then works through all the lighting that left, and writes genbench-result.txt: time per chunk, the worst
 * chunk, the lighting queue at its largest, and the time the lighting took. The file is used up.
 */
public final class GenBench {
    private GenBench() {}

    private static boolean checked;

    public static void tick(MinecraftServer server) {
        if (checked) return;
        checked = true;
        Path trigger = Path.of("genbench");
        if (!Files.exists(trigger)) return;
        int center = 8000;
        try { String s = Files.readString(trigger).trim(); if (!s.isEmpty()) center = Integer.parseInt(s); } catch (Exception ignored) {}
        StringBuilder r = new StringBuilder();
        try {
            ServerWorld w = server.getWorld(0);
            List<?> q = ((com.mrmcclean.eebalance.mixin.WorldLightingAccessor) w).eebalance$lightingQueue();
            int cx = center >> 4, cz = center >> 4, n = 0, maxQueue = 0;
            long start = System.nanoTime(), worst = 0;
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
                long t0 = System.nanoTime();
                w.chunkCache.loadChunk(cx + dx, cz + dz);
                long t = System.nanoTime() - t0;
                worst = Math.max(worst, t);
                maxQueue = Math.max(maxQueue, q.size());
                n++;
            }
            long gen = System.nanoTime() - start;
            int queued = q.size();
            long l0 = System.nanoTime();
            int rounds = 0;
            while (w.doLightingUpdates() && rounds++ < 100_000) { maxQueue = Math.max(maxQueue, q.size()); }
            long light = System.nanoTime() - l0;
            r.append(String.format(java.util.Locale.ROOT,
                    "chunks %d at %d,%d: generating %.0f ms (%.1f ms a chunk, worst %.0f ms); lighting queued %d, at most %d; lighting %.0f ms%n",
                    n, center, center, gen / 1e6, gen / 1e6 / n, worst / 1e6, queued, maxQueue, light / 1e6));
        } catch (Throwable t) {
            r.append("failed: ").append(t).append('\n');
        }
        try { Files.writeString(Path.of("genbench-result.txt"), r.toString()); Files.deleteIfExists(trigger); } catch (Exception ignored) {}
        System.out.println("[EE Balance] genbench: " + r.toString().trim());
    }
}
