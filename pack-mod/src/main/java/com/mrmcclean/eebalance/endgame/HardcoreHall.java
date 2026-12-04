package com.mrmcclean.eebalance.endgame;

import com.mrmcclean.eebalance.EEBalance;
import com.mrmcclean.eebalance.Extras;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;

/**
 * Hardcore & Survival Hall of Fame (/hof, /halloffame).
 * Records runs on player death (player, days survived, goals reached, mode, timestamp)
 * into hardcore-hall-of-fame.properties so seasonal singleplayer and Pi server runs are preserved.
 */
public final class HardcoreHall {
    private HardcoreHall() {}

    public record Entry(String player, long days, int goalsDone, int goalsTotal, String mode, String when) {}

    private static Path file(boolean server) {
        return server
                ? Path.of("hardcore-hall-of-fame.properties")
                : FabricLoader.getInstance().getConfigDir().resolve("hardcore-hall-of-fame.properties");
    }

    public static void recordDeath(PlayerEntity p) {
        if (p == null || p.world == null || p.world.isRemote) return;
        try {
            boolean isServer = FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER;
            World w = p.world;
            long days = Math.max(1L, (w.getTime() / 24000L) + 1L);
            Map<String, Long> reached = Goals.reached(w, p.name);
            int done = reached.size();
            int total = Goals.ALL.size();
            boolean hcMod = FabricLoader.getInstance().isModLoaded("hardcore");
            String mode = hcMod ? "Hardcore 1-Life" : (!Extras.deathChest ? "No Death Chest" : "Survival");
            record(file(isServer), new Entry(p.name == null ? "Player" : p.name, days, done, total, mode, Instant.now().toString()));
        } catch (Throwable t) {
            EEBalance.LOG.warn("HardcoreHall recordDeath failed: {}", t.toString());
        }
    }

    public static synchronized void record(Path path, Entry e) {
        List<Entry> list = read(path);
        list.add(e);
        list.sort(Comparator.comparingInt(Entry::goalsDone).reversed()
                .thenComparingLong(Entry::days).reversed());
        if (list.size() > 30) list = new ArrayList<>(list.subList(0, 30));
        Properties pr = new Properties();
        pr.setProperty("count", String.valueOf(list.size()));
        for (int i = 0; i < list.size(); i++) {
            Entry x = list.get(i);
            String pre = "run." + i + ".";
            pr.setProperty(pre + "player", x.player());
            pr.setProperty(pre + "days", String.valueOf(x.days()));
            pr.setProperty(pre + "goalsDone", String.valueOf(x.goalsDone()));
            pr.setProperty(pre + "goalsTotal", String.valueOf(x.goalsTotal()));
            pr.setProperty(pre + "mode", x.mode());
            pr.setProperty(pre + "when", x.when());
        }
        try {
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            try (var w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                pr.store(w, "EE Balance Hall of Fame");
            }
        } catch (Throwable ignored) {}
    }

    public static List<Entry> read(Path path) {
        List<Entry> out = new ArrayList<>();
        if (!Files.isRegularFile(path)) return out;
        Properties pr = new Properties();
        try (var r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            pr.load(r);
        } catch (Throwable ignored) {
            return out;
        }
        int n = 0;
        try { n = Integer.parseInt(pr.getProperty("count", "0").trim()); } catch (Exception ignored) {}
        for (int i = 0; i < n; i++) {
            String pre = "run." + i + ".";
            String pl = pr.getProperty(pre + "player", "").trim();
            if (pl.isEmpty()) continue;
            long days = parseLong(pr.getProperty(pre + "days"), 1L);
            int gd = (int) parseLong(pr.getProperty(pre + "goalsDone"), 0L);
            int gt = (int) parseLong(pr.getProperty(pre + "goalsTotal"), 12L);
            String mode = pr.getProperty(pre + "mode", "Survival");
            String when = pr.getProperty(pre + "when", "");
            out.add(new Entry(pl, days, gd, gt, mode, when));
        }
        return out;
    }

    public static List<String> summaryLines(boolean server, int max) {
        List<Entry> list = read(file(server));
        List<String> lines = new ArrayList<>();
        if (list.isEmpty()) {
            lines.add("Hall of Fame: no finished runs recorded yet.");
            return lines;
        }
        lines.add("Hall of Fame (top " + Math.min(max, list.size()) + " runs):");
        for (int i = 0; i < Math.min(max, list.size()); i++) {
            Entry e = list.get(i);
            lines.add(" " + (i + 1) + ". " + e.player() + " - " + e.goalsDone() + "/" + e.goalsTotal()
                    + " goals, Day " + e.days() + " (" + e.mode() + ")");
        }
        return lines;
    }

    private static long parseLong(String s, long def) {
        if (s == null) return def;
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return def; }
    }
}
