package com.mrmcclean.eebalance.server;

import net.minecraft.server.MinecraftServer;

/** Starts the optional server features on the first server tick and runs their per-tick work. */
public final class ServerFeatures {
    private ServerFeatures() {}

    private static boolean started;
    private static long lastTick;

    public static void tick(MinecraftServer server) {
        long now = System.nanoTime();
        if (!started) {
            started = true;
            ServerSettings.load();
            AntiCheat.load(server);
            Factions.load(server);
            Essentials.load(server);
            SleepVote.load();
            EndGameCommands.start(server);
        }
        boolean slow = lastTick != 0 && now - lastTick > 200_000_000L; // a tick took a fifth of a second or more
        lastTick = now;
        AntiCheat.tick(slow);
        Essentials.tick();
    }
}
