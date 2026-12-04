package com.mrmcclean.eebalance.bots;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.*;

/**
 * Cross-version Bot Roster export and import (/bot export [name], /bot import [name]).
 * Writes a portable .properties file (default: ~/.minecraft-through-the-ages/bot-roster.properties) so the same bots
 * carry their name, personality, diary highlights, chapters visited, and a keepsake item across Classic, Indev,
 * Alpha, Beta, Beta Modpack, and Tekkit (Foundation 4 for Through the Ages).
 */
public final class BotRoster {
    private BotRoster() {}

    public static final String ERA_NAME = "Beta 1.7.3 Modpack";

    /** Portable keepsake mapping (symbolic name -> Beta item id), ordered from most memorable to simplest. */
    private static final String[][] KEEPSAKES = {
            {"diamond_pickaxe", "278"}, {"diamond_sword", "276"}, {"diamond", "264"},
            {"golden_apple", "322"}, {"gold_ingot", "266"}, {"iron_pickaxe", "257"},
            {"iron_sword", "267"}, {"iron_ingot", "265"}, {"compass", "345"},
            {"clock", "347"}, {"bow", "261"}, {"bread", "297"},
            {"stone_pickaxe", "274"}, {"torch", "50"}, {"wooden_pickaxe", "270"}
    };

    public static File rosterFile() {
        if (BotConfig.rosterFile != null && !BotConfig.rosterFile.isEmpty()) {
            return new File(BotConfig.rosterFile);
        }
        return new File(new File(System.getProperty("user.home"), ".minecraft-through-the-ages"), "bot-roster.properties");
    }

    public static String exportBots(World w, PlayerEntity p, String filterName) {
        if (w == null || w.isRemote) return "Export runs on the world host (single player or server).";
        List<BotEntity> all = Bots.bots(w);
        List<BotEntity> picked = new ArrayList<>();
        for (BotEntity b : all) {
            if (p != null && !b.owner.equalsIgnoreCase(p.name) && !BotConfig.anyoneCommands) continue;
            if (filterName != null && !b.botName().equalsIgnoreCase(filterName)) continue;
            picked.add(b);
        }
        if (picked.isEmpty()) return filterName == null ? "No bots of yours to export." : "No bot named " + filterName + " found.";

        File f = rosterFile();
        Properties pr = loadProps(f);
        Map<String, Map<String, String>> entries = readEntries(pr);
        for (BotEntity b : picked) {
            String key = b.botName().toLowerCase(Locale.ROOT);
            Map<String, String> row = entries.computeIfAbsent(key, k -> new LinkedHashMap<>());
            row.put("name", b.botName());
            row.put("owner", b.owner == null ? "" : b.owner);
            row.put("archetype", b.brain.personality().archetype.label);
            row.put("origin", ERA_NAME);
            String keepsake = pickKeepsake(b);
            if (!keepsake.isEmpty()) row.put("keepsake", keepsake);
            String diary = recentDiary(b);
            if (!diary.isEmpty()) row.put("diary", diary);
            String chapters = mergeChapter(row.getOrDefault("chapters", ""), ERA_NAME);
            row.put("chapters", chapters);
            long worldDays = Math.max(1L, (w.getTime() / 24000L) + 1L);
            String townOwner = p != null ? p.name : b.owner;
            int townBldgs = townOwner == null || townOwner.isEmpty() ? 0 : Town.buildingCount(w, townOwner);
            String stats = "days=" + worldDays + ",buildings=" + townBldgs + ",entries=" + b.brain.diary.size();
            row.put("stats", stats);
        }
        if (!writeEntries(f, entries)) return "Could not write roster file: " + f.getAbsolutePath();
        return "Exported " + picked.size() + " bot" + (picked.size() == 1 ? "" : "s") + " to " + f.getName() + " (Through the Ages roster).";
    }

    public static String importBots(World w, PlayerEntity p, String filterName) {
        if (w == null || p == null || w.isRemote) return "Import runs on the world host (single player or server).";
        File f = rosterFile();
        if (!f.isFile()) return "No bot roster found yet (" + f.getAbsolutePath() + "). Use /bot export in another version first.";
        Map<String, Map<String, String>> entries = readEntries(loadProps(f));
        if (entries.isEmpty()) return "The bot roster file is empty.";

        Set<String> existing = new HashSet<>();
        int mineCount = 0;
        for (BotEntity b : Bots.bots(w)) {
            existing.add(b.botName().toLowerCase(Locale.ROOT));
            if (b.owner.equalsIgnoreCase(p.name)) mineCount++;
        }

        int imported = 0;
        StringBuilder names = new StringBuilder();
        for (Map<String, String> row : entries.values()) {
            String name = row.getOrDefault("name", "").trim();
            if (name.isEmpty()) continue;
            if (filterName != null && !name.equalsIgnoreCase(filterName)) continue;
            if (existing.contains(name.toLowerCase(Locale.ROOT))) continue;
            if (mineCount >= BotConfig.maxBotsPerPlayer) break;

            BotEntity b = Bots.factory.apply(w);
            b.setBotName(name);
            b.owner = p.name;
            double ang = Math.toRadians(p.yaw) + imported * 0.6;
            b.setPositionAndAngles(p.x - Math.sin(ang) * 2.2, p.y - p.standingEyeHeight + 0.1, p.z + Math.cos(ang) * 2.2, p.yaw + 180, 0);
            String origin = row.getOrDefault("origin", "another age");
            String keepsake = row.getOrDefault("keepsake", "");
            ItemStack ks = resolveKeepsake(keepsake);
            if (ks != null) { b.inv[0] = ks; b.hold(ks); }
            String diary = row.getOrDefault("diary", "");
            if (!diary.isEmpty()) {
                for (String note : diary.split("\\|")) {
                    String trimmed = note.trim();
                    if (!trimmed.isEmpty()) b.brain.remember(trimmed);
                }
            }
            b.brain.remember("Arrived from " + origin);
            w.spawnEntity(b);
            existing.add(name.toLowerCase(Locale.ROOT));
            mineCount++;
            imported++;
            if (names.length() > 0) names.append(", ");
            names.append(name);
            String ksText = ks == null ? "" : " Still got my " + keepsake.replace('_', ' ') + ".";
            String chaptersVisited = row.getOrDefault("chapters", "");
            String chText = chaptersVisited.contains(",") ? " Been through: " + chaptersVisited + "." : "";
            b.brain.say("Made it here from " + origin + ", " + p.name + "!" + ksText + chText);
        }
        if (imported == 0) {
            return filterName != null ? "Could not import " + filterName + " (already here, not in roster, or maxBotsPerPlayer reached)."
                    : "No new bots to import (already here or maxBotsPerPlayer reached).";
        }
        BotState.save(w);
        return "Imported " + imported + " bot" + (imported == 1 ? "" : "s") + ": " + names + ".";
    }

    private static String pickKeepsake(BotEntity b) {
        // Prefer the highest-tier portable keepsake the bot actually carries
        for (String[] pair : KEEPSAKES) {
            int id = Integer.parseInt(pair[1]);
            for (ItemStack s : b.inv) if (s != null && s.itemId == id) return pair[0];
        }
        // Check for boss trophies by translation key
        for (ItemStack s : b.inv) {
            if (s == null) continue;
            try {
                String k = s.getTranslationKey();
                if (k != null && k.contains("trophy")) return k;
            } catch (Throwable ignored) {}
        }
        return "wooden_pickaxe";
    }

    private static ItemStack resolveKeepsake(String keepsake) {
        if (keepsake == null || keepsake.isEmpty()) return null;
        for (String[] pair : KEEPSAKES) {
            if (pair[0].equalsIgnoreCase(keepsake)) {
                int id = Integer.parseInt(pair[1]);
                if (id > 0 && id < Item.ITEMS.length && Item.ITEMS[id] != null) return new ItemStack(id, 1, 0);
            }
        }
        // Try EndGame translation key lookup (e.g., boss trophy carried between Beta packs)
        ItemStack modStack = com.mrmcclean.eebalance.endgame.EndGame.stack(keepsake, 1);
        if (modStack != null) return modStack;
        return new ItemStack(270, 1, 0); // wooden pickaxe fallback across any era
    }

    private static String recentDiary(BotEntity b) {
        List<String> list = new ArrayList<>(b.brain.diary);
        int from = Math.max(0, list.size() - 3);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < list.size(); i++) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(list.get(i).replace('\n', ' '));
        }
        return sb.toString();
    }

    private static String mergeChapter(String prev, String era) {
        Set<String> set = new LinkedHashSet<>();
        for (String s : prev.split(",")) if (!s.trim().isEmpty()) set.add(s.trim());
        set.add(era);
        return String.join(", ", set);
    }

    private static Properties loadProps(File f) {
        Properties pr = new Properties();
        if (f.isFile()) try (FileInputStream in = new FileInputStream(f)) { pr.load(in); } catch (Exception ignored) {}
        return pr;
    }

    private static Map<String, Map<String, String>> readEntries(Properties pr) {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        int count = 0;
        try { count = Integer.parseInt(pr.getProperty("count", "0").trim()); } catch (Exception ignored) {}
        for (int i = 0; i < count; i++) {
            String pre = "bot." + i + ".";
            String name = pr.getProperty(pre + "name", "").trim();
            if (name.isEmpty()) continue;
            Map<String, String> row = new LinkedHashMap<>();
            for (String k : new String[]{"name", "owner", "archetype", "origin", "keepsake", "diary", "chapters", "stats"}) {
                String v = pr.getProperty(pre + k);
                if (v != null) row.put(k, v);
            }
            out.put(name.toLowerCase(Locale.ROOT), row);
        }
        return out;
    }

    private static boolean writeEntries(File f, Map<String, Map<String, String>> entries) {
        Properties pr = new Properties();
        pr.setProperty("count", String.valueOf(entries.size()));
        int i = 0;
        for (Map<String, String> row : entries.values()) {
            String pre = "bot." + i + ".";
            for (Map.Entry<String, String> e : row.entrySet()) pr.setProperty(pre + e.getKey(), e.getValue());
            i++;
        }
        File parent = f.getParentFile();
        if (parent != null) parent.mkdirs();
        try (FileOutputStream out = new FileOutputStream(f)) {
            pr.store(out, "Through the Ages: portable cross-version bot roster (/bot export, /bot import)");
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
