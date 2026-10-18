package com.mrmcclean.eebalance.server;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.world.World;

/**
 * Sleep vote: Beta only skips the night when every player is asleep, so one player online and awake holds it for
 * everyone. With sleep-vote=true (the default) the night is skipped once sleep-vote-percent (75) of the players in
 * that world are fully asleep. Everyone in bed is woken and told. Settings in server.properties.
 */
public final class SleepVote {
    private SleepVote() {}

    public static boolean enabled = true;
    public static int percent = 75;
    private static boolean loaded;
    private static int ticks;

    public static void load() {
        ServerSettings.addDefaults("Sleep vote (EE Balance): the night is skipped once this share of the players are in bed",
                "sleep-vote=true", "sleep-vote-percent=75");
        enabled = ServerSettings.bool("sleep-vote", true);
        percent = Math.max(1, Math.min(100, ServerSettings.integer("sleep-vote-percent", 75)));
        loaded = true;
    }

    /** Each world tick (WorldExtrasMixin), server side. */
    public static void tick(World world) {
        if (world.isRemote || !loaded || !enabled || ++ticks % 20 != 0) return;
        long t = world.getTime() % 24000L;
        if (t < 12542L) return; // daytime: nobody can sleep
        int total = 0, asleep = 0;
        for (Object o : world.players) {
            if (!(o instanceof PlayerEntity p)) continue;
            total++;
            if (p.isSleeping() && p.isFullyAsleep()) asleep++;
        }
        // one player alone is Beta's own rule; the vote is for two or more
        if (total < 2 || asleep == 0 || asleep * 100 < percent * total) return;
        world.setTime(world.getTime() - t + 24000L);
        for (Object o : world.players) {
            if (!(o instanceof PlayerEntity p)) continue;
            if (p.isSleeping()) p.wakeUp(true, true, false);
            if (o instanceof ServerPlayerEntity sp) Chat.send(sp, "§e" + asleep + " of " + total + " players slept: the night is skipped.");
        }
    }
}
