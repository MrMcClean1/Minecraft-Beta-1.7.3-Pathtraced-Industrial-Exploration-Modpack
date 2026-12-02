package com.mrmcclean.packtest;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;

import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;

/**
 * The bots' crafting planner, timed for every item in the pack with an empty-handed bot (the worst case: every part
 * has to be planned). On the Pi one plan held up the server's tick for 5.7 s (recipes in loops, exponential search).
 */
final class PlannerTime {
    private PlannerTime() {}

    static void run(Minecraft mc) {
        try {
            Class<?> botC = Class.forName("com.mrmcclean.eebalance.bots.BotEntity");
            Object bot = botC.getConstructor(net.minecraft.world.World.class).newInstance(mc.world);
            Class<?> rc = Class.forName("com.mrmcclean.eebalance.bots.Recipes");
            java.lang.reflect.Method make = rc.getDeclaredMethod("make", botC, int.class, int.class);
            make.setAccessible(true);
            make.invoke(null, bot, 1, 1); // the first plan also builds the recipe index (once a game): not counted
            java.util.Arrays.fill((Object[]) botC.getField("inv").get(bot), null);
            long worst = 0, total = 0; int worstId = 0, n = 0;
            for (int id = 1; id < Item.ITEMS.length; id++) {
                if (Item.ITEMS[id] == null) continue;
                long t0 = System.nanoTime();
                make.invoke(null, bot, id, 1);
                long t = System.nanoTime() - t0;
                total += t; n++;
                if (t > worst) { worst = t; worstId = id; }
                java.util.Arrays.fill((Object[]) botC.getField("inv").get(bot), null); // empty-handed again
            }
            note(String.format(java.util.Locale.ROOT, "%d items planned in %.0f ms; slowest %s: %.1f ms", n, total / 1e6, PackTest.name(worstId, 0), worst / 1e6));
            check(worst < 50_000_000L, String.format(java.util.Locale.ROOT, "the bots' slowest crafting plan takes %.1f ms here (under 50 ms, so a few times that on a Pi)", worst / 1e6));
        } catch (Throwable t) { check(false, "planner timing: " + t); }
    }
}
