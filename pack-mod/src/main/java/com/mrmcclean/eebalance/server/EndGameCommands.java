package com.mrmcclean.eebalance.server;

import com.mrmcclean.eebalance.WorldGenAmounts;
import com.mrmcclean.eebalance.endgame.EndGame;
import com.mrmcclean.eebalance.endgame.Goals;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The end game's server commands: /goals (yours), /goals top (everyone's), /endgame status and /endgame reload (ops:
 * re-read server.properties), /worldamounts (see) and /worldamounts <ores|blocks|structures|loot|mobs> <0-3> or
 * /worldamounts preset <normal|plenty|scarce|hardcore> (ops: this world's amounts, for chunks made from now on).
 */
public final class EndGameCommands {
    private EndGameCommands() {}

    public static boolean handles(String cmd) { return cmd.equals("goals") || cmd.equals("endgame") || cmd.equals("worldamounts") || cmd.equals("hof") || cmd.equals("halloffame"); }

    /** Server start: how the end game talks to players. */
    public static void start(MinecraftServer server) {
        EndGame.tell = (p, m) -> { if (p instanceof ServerPlayerEntity sp) Chat.send(sp, m); };
        EndGame.announce = m -> {
            Chat.LOG.info(m.replaceAll("§.", ""));
            for (Object o : server.playerManager.players) if (o instanceof ServerPlayerEntity p) Chat.send(p, m);
        };
    }

    public static void command(MinecraftServer server, ServerPlayerEntity p, String cmd, String[] a) {
        boolean op = server.playerManager.isOperator(p.name);
        switch (cmd) {
            case "hof", "halloffame" -> {
                for (String line : com.mrmcclean.eebalance.endgame.HardcoreHall.summaryLines(true, 10)) Chat.send(p, "§6" + line);
                return;
            }
            case "goals" -> {
                if (!EndGame.goals) { Chat.send(p, "§eGoals are off on this server (goals in server.properties)"); return; }
                if (a.length >= 2 && a[1].equalsIgnoreCase("export")) {
                    if (!op) { Chat.send(p, "§cOnly ops can do that"); return; }
                    try {
                        java.nio.file.Path dest = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("eebalance-goals.json");
                        Goals.exportJson(dest);
                        Chat.send(p, "§aExported " + Goals.ALL.size() + " goals to " + dest);
                    } catch (Exception e) { Chat.send(p, "§cCouldn't export goals: " + e.getMessage()); }
                    return;
                }
                if (a.length >= 3 && a[1].equalsIgnoreCase("preset")) {
                    if (!op) { Chat.send(p, "§cOnly ops can do that"); return; }
                    String pr = a[2].toLowerCase(Locale.ROOT);
                    if (!pr.equals("auto") && !pr.equals("default") && !pr.equals("adventure") && !pr.equals("hardcore")) {
                        Chat.send(p, "§cPresets: auto, default, adventure, hardcore");
                        return;
                    }
                    EndGame.goalsPreset = pr;
                    Goals.load(null, pr);
                    Chat.send(p, "§aGoals preset set to " + Goals.activeSource + " (" + Goals.ALL.size() + " goals)");
                    return;
                }
                if (a.length >= 2 && a[1].equalsIgnoreCase("top")) {
                    Chat.send(p, "§6Goals reached:");
                    int i = 0;
                    for (var e : Goals.leaderboard(p.world)) { if (++i > 10) break; Chat.send(p, " " + i + ". " + e.getKey() + ": " + e.getValue() + " of " + Goals.ALL.size()); }
                    if (i == 0) Chat.send(p, " nobody yet");
                    return;
                }
                Map<String, Long> mine = Goals.reached(p.world, p.name);
                boolean all = a.length >= 2 && a[1].equalsIgnoreCase("all");
                StringBuilder per = new StringBuilder();
                for (String st : Goals.STAGES) {
                    int have = 0, of = 0;
                    for (Goals.Goal g : Goals.ALL) if (g.stage().equals(st)) { of++; if (mine.containsKey(g.id())) have++; }
                    per.append(per.length() == 0 ? "" : ", ").append(st.toLowerCase()).append(' ').append(have).append('/').append(of);
                }
                Chat.send(p, "§6Your goals: " + mine.size() + " of " + Goals.ALL.size() + " §7(" + per + ")");
                if (all) for (Goals.Goal g : Goals.ALL) Chat.send(p, (mine.containsKey(g.id()) ? " §a+ " : " §7- ") + g.title());
                else {
                    List<Goals.Goal> nx = Goals.next(mine, 4);
                    if (nx.isEmpty()) Chat.send(p, " §aAll done!");
                    else { Chat.send(p, "§7Next:"); for (Goals.Goal g : nx) Chat.send(p, " §f- " + g.title() + " §8(" + g.stage().toLowerCase() + ")"); }
                    Chat.send(p, "§7/goals all: the whole list. /goals top: everyone");
                }
            }
            case "endgame" -> {
                if (a.length >= 2 && a[1].equalsIgnoreCase("reload")) {
                    if (!op) { Chat.send(p, "§cOnly ops can do that"); return; }
                    EndGame.load(true);
                    com.mrmcclean.eebalance.Timber.reload(true);
                    com.mrmcclean.eebalance.LargeCaverns.reload(true);
                }
                Chat.send(p, "§6End game: §fboss trophies " + onOff(EndGame.bossTrophies) + ", goals " + onOff(EndGame.goals)
                        + ", goal rewards " + onOff(EndGame.goalRewards) + ", Twilight treasure " + onOff(EndGame.twilightTreasure) + ", faction wars " + onOff(EndGame.factionWars)
                        + (op ? " §7(/endgame reload re-reads server.properties)" : ""));
            }
            case "worldamounts" -> {
                float[] am = WorldGenAmounts.of(p.world);
                if (a.length >= 3) {
                    if (!op) { Chat.send(p, "§cOnly ops can do that"); return; }
                    String what = a[1].toLowerCase(Locale.ROOT);
                    if (what.equals("preset")) {
                        float[] pr = WorldGenAmounts.preset(a[2]);
                        if (pr == null) { Chat.send(p, "§cPresets: normal, plenty, scarce, hardcore"); return; }
                        System.arraycopy(pr, 0, am, 0, am.length);
                    } else {
                        int i = WorldGenAmounts.index(what);
                        float v;
                        try { v = Float.parseFloat(a[2].replace("%", "")); if (a[2].endsWith("%")) v /= 100f; } catch (NumberFormatException e) { v = -1; }
                        if (i < 0 || v < 0 || v > 10) { Chat.send(p, "§c/worldamounts <ores|blocks|structures|loot|mobs> <0 to 3, or 50%>"); return; }
                        am[i] = v;
                    }
                    WorldGenAmounts.save(p.world);
                }
                StringBuilder b = new StringBuilder("§6This world's amounts (new chunks): §f");
                for (int i = 0; i < 5; i++) b.append(i == 0 ? "" : ", ").append(WorldGenAmounts.NAMES[i]).append(' ').append(WorldGenAmounts.percent(am[i]));
                Chat.send(p, b.toString());
            }
            default -> {}
        }
    }

    private static String onOff(boolean b) { return b ? "on" : "off"; }
}
