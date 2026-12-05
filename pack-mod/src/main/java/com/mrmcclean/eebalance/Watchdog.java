package com.mrmcclean.eebalance;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ServerWorld;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Server only. Two things for a slow server (a Raspberry Pi):
 *
 * The watchdog: if a server tick takes more than 5 s (clients time out after 30 s), it writes to server.log
 * where the server thread is stuck, with memory and garbage collection figures and each dimension's lighting
 * queue, then again every 10 s while it stays stuck. That says why a server froze.
 *
 * The lighting budget: Beta's server works through all of a world's queued lighting updates every tick, however
 * long that takes. A newly generated dimension can queue enough to stop the server for longer than a client waits
 * (the Skylands dimension queued over 400,000 on a Raspberry Pi). Past lighting-budget-ms in one tick the rest
 * waits for the next ticks, so the server keeps answering. server.properties "lighting-budget-ms" (default 15,
 * 0 = Beta's way).
 */
public final class Watchdog {
    private Watchdog() {}

    private static final Logger LOG = Logger.getLogger("Minecraft");
    private static final long FIRST = 5_000_000_000L, AGAIN = 10_000_000_000L;
    private static final int MAX_REPORTS = 60;
    private static final long DEFAULT_BUDGET_MS = 15L;
    private static final int DEFAULT_EAR = 32;
    private static final int MAX_SLICE_BLOCKS = 1024;
    private static final long TICK_HEADROOM_CAP_NS = 36_000_000L;

    private static volatile long tickStart;
    private static long lightingUsedNanos;
    private static volatile Thread main;
    private static volatile MinecraftServer server;
    private static volatile Throwable crashed;
    private static int reports;
    public static long budgetNanos = DEFAULT_BUDGET_MS * 1_000_000L;
    public static int entityActivationRange = DEFAULT_EAR;

    /** Called when MinecraftServer.run catches an unexpected exception and stops ticking (ServerTickMixin). */
    public static void serverCrashed(MinecraftServer s, Throwable t) {
        crashed = t != null ? t : new RuntimeException("unknown server crash");
        Throwable root = crashed;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String cause = root.toString();
        StringBuilder b = new StringBuilder("[EE Balance] The server crashed and stopped ticking: ").append(cause);
        StackTraceElement[] st = root.getStackTrace();
        for (int i = 0; i < Math.min(st.length, 20); i++) b.append("\n  at ").append(st[i]);
        LOG.log(Level.SEVERE, b.toString());
        if (s != null) {
            try {
                com.mrmcclean.eebalance.server.Chat.ops(s, "§c[Watchdog] The server crashed and stopped ticking: §f" + cause);
            } catch (Throwable ignored) {}
        }
    }

    // the last 100 ticks: when each started and how long it took (for /pt tps)
    private static final long[] tickStarts = new long[100], tickLengths = new long[100];
    private static int tickCount;

    /** The end of every server tick (ServerTickMixin). */
    public static void tickEnd() {
        int i = tickCount++ % 100;
        tickStarts[i] = tickStart;
        tickLengths[i] = System.nanoTime() - tickStart;
    }

    /** Server health for /pt tps: ticks a second, tick times, memory, then each dimension's chunks and lighting queue (one line each). */
    public static String health(MinecraftServer s) {
        int n = Math.min(tickCount, 100);
        if (n < 2) return "pt tps: not enough ticks yet";
        int newest = (tickCount - 1) % 100, oldest = (tickCount - n) % 100;
        double span = (tickStarts[newest] - tickStarts[oldest]) / 1e9;
        double sum = 0, worst = 0;
        for (int i = 0; i < n; i++) { sum += tickLengths[i] / 1e6; worst = Math.max(worst, tickLengths[i] / 1e6); }
        Runtime rt = Runtime.getRuntime();
        StringBuilder b = new StringBuilder(String.format(java.util.Locale.ROOT, "pt tps: %.1f tps, tick %.1f ms avg, %.0f ms worst (last %d), heap %d/%d MB",
                span > 0 ? (n - 1) / span : 0, sum / n, worst, n, (rt.totalMemory() - rt.freeMemory()) >> 20, rt.maxMemory() >> 20));
        if (s != null && s.worlds != null)
            for (ServerWorld w : s.worlds) {
                if (w == null) continue;
                int chunks = -1;
                try { chunks = ((com.mrmcclean.eebalance.mixin.ServerChunkCacheAccessor) w.chunkCache).eebalance$chunks().size(); } catch (Throwable ignored) {}
                // one chat line each: Beta's chat drops a client on a line over 119 characters
                b.append("\npt tps dim ").append(w.dimension != null ? w.dimension.id : "?").append(": ").append(chunks).append(" chunks, lighting queue ").append(queue(w));
            }
        return b.toString();
    }

    /** The start of every server tick (ServerTickMixin). */
    public static void tick(MinecraftServer s) {
        tickStart = System.nanoTime();
        lightingUsedNanos = 0L;
        if (main == null) {
            main = Thread.currentThread();
            server = s;
            budgetNanos = readLongProp("lighting-budget-ms", DEFAULT_BUDGET_MS) * 1_000_000L;
            entityActivationRange = (int) Math.max(0L, Math.min(128L, readLongProp("entity-activation-range", DEFAULT_EAR)));
            Thread t = new Thread(Watchdog::watch, "EE Balance server watchdog");
            t.setDaemon(true);
            t.start();
            LOG.info("[EE Balance] Server watchdog on; lighting budget " + (budgetNanos > 0 ? budgetNanos / 1_000_000 + " ms a tick" : "off")
                    + "; entity-activation-range " + (entityActivationRange > 0 ? entityActivationRange + " blocks" : "off"));
        }
    }

    private static long readLongProp(String key, long def) {
        try {
            java.util.Properties p = new java.util.Properties();
            java.nio.file.Path f = java.nio.file.Path.of("server.properties");
            if (java.nio.file.Files.exists(f)) try (var r = java.nio.file.Files.newBufferedReader(f)) { p.load(r); }
            return Long.parseLong(p.getProperty(key, Long.toString(def)).trim());
        } catch (Exception e) {
            return def;
        }
    }

    // ------------------------------------------------------------------ lighting budget

    private static long lastLightNote;

    /**
     * Replaces the server tick's "while (world.doLightingUpdates());" test. Beta's version works through 500
     * updates a call (each up to 32,768 blocks) until none are left; this one takes them one at a time, cuts big
     * ones into slices of at most 1,024 blocks, shares lighting-budget-ms across all dimensions in the tick, and
     * leaves headroom inside the 50 ms tick so slow CPUs (Raspberry Pi) avoid "Can't keep up!" spikes. Returns false
     * so the tick's loop ends after one call.
     */
    @SuppressWarnings("unchecked")
    public static boolean lighting(ServerWorld w) {
        if (budgetNanos <= 0) return w.doLightingUpdates();
        java.util.List<Object> q;
        try { q = (java.util.List<Object>) ((com.mrmcclean.eebalance.mixin.WorldLightingAccessor) w).eebalance$lightingQueue(); }
        catch (Throwable t) { return w.doLightingUpdates(); }
        if (q.isEmpty()) return false;
        long start = System.nanoTime();
        long remainingBudget = budgetNanos - lightingUsedNanos;
        long tickCap = tickStart + Math.max(TICK_HEADROOM_CAP_NS, budgetNanos);
        long end = Math.min(start + Math.max(0L, remainingBudget), tickCap);
        // Always drain at least 1 small slice when the tick still has time, so no dimension starves.
        boolean doneOne = false;
        while (!q.isEmpty()) {
            if (doneOne && System.nanoTime() > end) break;
            if (!doneOne && remainingBudget <= 0L && start > tickCap) break;
            net.minecraft.world.chunk.light.LightUpdate u = (net.minecraft.world.chunk.light.LightUpdate) q.remove(q.size() - 1);
            long sx = u.maxX - u.minX + 1L, sy = u.maxY - u.minY + 1L, sz = u.maxZ - u.minZ + 1L;
            int sliceCap = q.size() > 8000 ? MAX_SLICE_BLOCKS * 2 : MAX_SLICE_BLOCKS;
            if (sx > 0 && sy > 1 && sz > 0 && sx * sy * sz > sliceCap) {
                int rows = (int) Math.max(1, sliceCap / (sx * sz));
                for (int y = u.minY + rows; y <= u.maxY; y += rows)
                    q.add(new net.minecraft.world.chunk.light.LightUpdate(u.lightType, u.minX, y, u.minZ, u.maxX, Math.min(u.maxY, y + rows - 1), u.maxZ));
                u = new net.minecraft.world.chunk.light.LightUpdate(u.lightType, u.minX, u.minY, u.minZ, u.maxX, Math.min(u.maxY, u.minY + rows - 1), u.maxZ);
            }
            u.updateLight(w);
            doneOne = true;
            if (System.nanoTime() > end) break;
        }
        long now = System.nanoTime();
        lightingUsedNanos += Math.max(0L, now - start);
        if (!q.isEmpty() && now - lastLightNote > 30_000_000_000L) {
            lastLightNote = now;
            int id = w.dimension != null ? w.dimension.id : 0;
            long tickElapsedMs = Math.max(0L, now - tickStart) / 1_000_000L;
            long lightMs = lightingUsedNanos / 1_000_000L;
            if (lightingUsedNanos >= budgetNanos) {
                LOG.info("[EE Balance] Lighting in dimension " + id + " took " + lightMs + " ms (budget "
                        + budgetNanos / 1_000_000 + " ms, tick " + tickElapsedMs + " ms); the rest carries on next tick ("
                        + q.size() + " updates queued)");
            } else {
                LOG.info("[EE Balance] Deferred " + q.size() + " lighting updates in dimension " + id
                        + " to keep tick headroom (lighting " + lightMs + " ms, tick " + tickElapsedMs + " ms)");
            }
        }
        return false;
    }

    private static String queue(ServerWorld w) {
        try {
            java.util.List<?> q = ((com.mrmcclean.eebalance.mixin.WorldLightingAccessor) w).eebalance$lightingQueue();
            return q == null ? "?" : String.valueOf(q.size());
        } catch (Throwable t) {
            return "?";
        }
    }

    // ------------------------------------------------------------------ watchdog

    private static void watch() {
        long reportedFor = 0, lastReport = 0, lastGcCount = gcCount(), lastGcTime = gcTime(), lastSample = System.nanoTime();
        while (true) {
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
            if (crashed != null) return; // crash already logged and reported to ops; do not spam "tick stuck"
            long start = tickStart, now = System.nanoTime(), stuck = now - start;
            if (reportedFor != 0 && start != reportedFor) {
                LOG.warning("[EE Balance] Server thread moving again after " + secs(start - reportedFor) + " s (or more)");
                reportedFor = 0;
            }
            if (stuck < FIRST || reports >= MAX_REPORTS) continue;
            if (start == reportedFor && now - lastReport < AGAIN) continue;
            reportedFor = start;
            lastReport = now;
            reports++;
            long gcc = gcCount(), gct = gcTime();
            StringBuilder b = new StringBuilder();
            b.append("[EE Balance] Server tick stuck for ").append(secs(stuck)).append(" s. ");
            Runtime rt = Runtime.getRuntime();
            long used = (rt.totalMemory() - rt.freeMemory()) >> 20;
            b.append("Heap ").append(used).append(" of ").append(rt.maxMemory() >> 20).append(" MB used; garbage collection ")
                    .append(gcc - lastGcCount).append(" times, ").append(gct - lastGcTime).append(" ms in the last ").append(secs(now - lastSample)).append(" s");
            b.append(memInfo());
            lastGcCount = gcc; lastGcTime = gct; lastSample = now;
            MinecraftServer s = server;
            if (s != null && s.worlds != null) {
                b.append("\n  dimensions:");
                for (ServerWorld w : s.worlds) {
                    if (w == null) continue;
                    b.append(" [").append(w.dimension != null ? w.dimension.id : "?").append(": ").append(w.players.size()).append(" players, ")
                            .append(w.entities.size()).append(" entities, lighting queue ").append(queue(w)).append(']');
                }
            }
            Thread t = main;
            if (t != null) {
                b.append("\n  server thread (").append(t.getState()).append("):");
                StackTraceElement[] st = t.getStackTrace();
                for (int i = 0; i < Math.min(st.length, 45); i++) b.append("\n    at ").append(st[i]);
                if (st.length > 45) b.append("\n    ... ").append(st.length - 45).append(" more");
            }
            if (reports == MAX_REPORTS) b.append("\n  (last watchdog report until the server restarts)");
            LOG.log(Level.WARNING, b.toString());
        }
    }

    private static String secs(long nanos) { return String.format(java.util.Locale.ROOT, "%.1f", nanos / 1e9); }

    private static long gcCount() {
        long n = 0;
        for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, g.getCollectionCount());
        return n;
    }

    private static long gcTime() {
        long n = 0;
        for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, g.getCollectionTime());
        return n;
    }

    /** The machine's free memory and swap (Linux), since a server that swaps stalls. */
    private static String memInfo() {
        try {
            long avail = -1, swapTotal = -1, swapFree = -1;
            for (String l : java.nio.file.Files.readAllLines(java.nio.file.Path.of("/proc/meminfo"))) {
                String[] p = l.split("\\s+");
                if (p.length < 2) continue;
                if (p[0].equals("MemAvailable:")) avail = Long.parseLong(p[1]) >> 10;
                else if (p[0].equals("SwapTotal:")) swapTotal = Long.parseLong(p[1]) >> 10;
                else if (p[0].equals("SwapFree:")) swapFree = Long.parseLong(p[1]) >> 10;
            }
            return "; machine: " + avail + " MB available, swap " + (swapTotal - swapFree) + " of " + swapTotal + " MB used";
        } catch (Throwable t) {
            return "";
        }
    }
}
