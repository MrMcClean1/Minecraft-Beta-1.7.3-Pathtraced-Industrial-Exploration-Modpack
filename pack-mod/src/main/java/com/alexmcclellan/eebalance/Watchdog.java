package com.alexmcclellan.eebalance;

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
 * waits for the next ticks, so the server keeps answering. server.properties "lighting-budget-ms" (default 40,
 * 0 = Beta's way).
 */
public final class Watchdog {
    private Watchdog() {}

    private static final Logger LOG = Logger.getLogger("Minecraft");
    private static final long FIRST = 5_000_000_000L, AGAIN = 10_000_000_000L;
    private static final int MAX_REPORTS = 60;

    private static volatile long tickStart;
    private static volatile Thread main;
    private static volatile MinecraftServer server;
    private static int reports;
    public static long budgetNanos = 40_000_000L;

    /** The start of every server tick (ServerTickMixin). */
    public static void tick(MinecraftServer s) {
        tickStart = System.nanoTime();
        if (main == null) {
            main = Thread.currentThread();
            server = s;
            budgetNanos = readBudget() * 1_000_000L;
            Thread t = new Thread(Watchdog::watch, "EE Balance server watchdog");
            t.setDaemon(true);
            t.start();
            LOG.info("[EE Balance] Server watchdog on; lighting budget " + (budgetNanos > 0 ? budgetNanos / 1_000_000 + " ms a tick" : "off"));
        }
    }

    private static long readBudget() {
        try {
            java.util.Properties p = new java.util.Properties();
            java.nio.file.Path f = java.nio.file.Path.of("server.properties");
            if (java.nio.file.Files.exists(f)) try (var r = java.nio.file.Files.newBufferedReader(f)) { p.load(r); }
            return Long.parseLong(p.getProperty("lighting-budget-ms", "40").trim());
        } catch (Exception e) {
            return 40;
        }
    }

    // ------------------------------------------------------------------ lighting budget

    private static long lightStart;
    private static int lightWorld = -1;
    private static long lastLightNote;

    /** Replaces the server tick's "while (world.doLightingUpdates());" test. */
    public static boolean lighting(ServerWorld w) {
        boolean more = w.doLightingUpdates();
        int id = w.dimension != null ? w.dimension.id : 0;
        long now = System.nanoTime();
        if (!more || budgetNanos <= 0) { lightWorld = -1; return more; }
        if (lightWorld != id) { lightWorld = id; lightStart = now; return true; }
        if (now - lightStart < budgetNanos) return true;
        lightWorld = -1;
        if (now - lastLightNote > 30_000_000_000L) {
            lastLightNote = now;
            LOG.info("[EE Balance] Lighting in dimension " + id + " took over " + budgetNanos / 1_000_000 + " ms this tick; the rest carries on next tick ("
                    + queue(w) + " updates queued)");
        }
        return false;
    }

    private static String queue(ServerWorld w) {
        try {
            java.util.List<?> q = ((com.alexmcclellan.eebalance.mixin.WorldLightingAccessor) w).eebalance$lightingQueue();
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
