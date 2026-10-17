package com.mrmcclean.eebalance.endgame;

import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Goals (End game): big steps across the pack's mods. Reaching one (having its item, or for the bosses, their
 * trophy) gives its reward once per player, and tells everyone on a server. Kept per world in
 * data/eebalance-goals.dat (player, goal, world time). /goals and /goals top on a server; Pack Options > End game >
 * Goals in single player.
 */
public final class Goals {
    private Goals() {}

    public record Goal(String id, String title, String[] items, String reward) {}

    /** Any one of the items reaches the goal. Rewards: item name:count, by English name. */
    public static final List<Goal> ALL = List.of(
            new Goal("macerator", "Industrial start: a Macerator", new String[]{"blockMacerator"}, "itemCable:16,item.redstone:16"),
            new Goal("quarry", "Dig without digging: a Quarry", new String[]{"tile.buildcraft.quarry"}, "item.emerald:2"),
            new Goal("mfe", "Store power: an MFE", new String[]{"blockMFE"}, "item.itemPartCircuitAdv:2"),
            new Goal("reactor", "Nuclear power: a Nuclear Reactor", new String[]{"blockNuclearReactor"}, "item.itemReactorPlating:4,item.emerald:4"),
            new Goal("massfab", "Matter from energy: a Mass Fabricator", new String[]{"blockMatter"}, "item.itemMatter:8"),
            new Goal("uu", "First UU-Matter", new String[]{"item.itemMatter"}, "item.emerald:4"),
            new Goal("quantum", "Quantum suit (any piece)", new String[]{"item.itemArmorQuantumHelmet", "item.itemArmorQuantumChestplate", "item.itemArmorQuantumLegs", "item.itemArmorQuantumBoots"}, "tile.blockDiamond:2"),
            new Goal("darkmatter", "Dark Matter", new String[]{"item.darkMatter"}, "item.emerald:4"),
            new Goal("darktools", "Dark Matter tools", new String[]{"item.darkPickaxe", "item.darkHammer", "item.darkAxe"}, "item.darkMatter:2"),
            new Goal("darkarmor", "Dark Matter armour (any piece)", new String[]{"item.darkMatterHelmet", "item.darkMatterArmor", "item.darkMatterGreaves", "item.darkMatterBoots"}, "tile.blockDiamond:2"),
            new Goal("aether", "Into the Aether: Zanite", new String[]{"item.aether.zanite"}, "item.appleGold:2"),
            new Goal("bronze", "Beat the Slider (Bronze Boss Trophy)", new String[]{"item.eebalance.bronze_trophy"}, "item.emerald:3"),
            new Goal("silver", "Beat the Valkyrie Queen (Silver Boss Trophy)", new String[]{"item.eebalance.silver_trophy"}, "item.emerald:6"),
            new Goal("gold", "Beat the Sun Spirit (Gold Boss Trophy)", new String[]{"item.eebalance.gold_trophy"}, "tile.blockDiamond:3"));

    private static final WeakHashMap<Object, Map<String, Map<String, Long>>> perWorld = new WeakHashMap<>();
    private static int ticks;

    /** Each world tick (WorldExtrasMixin): every few seconds, each player's inventory against the goals. */
    public static void tick(World world) {
        if (!EndGame.goals || world.isRemote || ++ticks % 40 != 0) return;
        for (Object o : world.players) if (o instanceof PlayerEntity p) check(world, p);
    }

    public static void check(World world, PlayerEntity p) {
        Map<String, Map<String, Long>> done = done(world);
        Map<String, Long> mine = done.computeIfAbsent(p.name.toLowerCase(Locale.ROOT), k -> new LinkedHashMap<>());
        for (Goal g : ALL) {
            if (mine.containsKey(g.id()) || !has(p, g)) continue;
            mine.put(g.id(), world.getTime());
            save(world);
            String rewardText = EndGame.goalRewards ? give(p, g.reward()) : "";
            EndGame.tell.accept(p, "§6Goal reached: §f" + g.title() + (rewardText.isEmpty() ? "" : "§6. Reward: §f" + rewardText));
            if (EndGame.goalsAnnounce) EndGame.announce.accept("§6" + p.name + " reached a goal: §f" + g.title() + " §7(" + mine.size() + " of " + ALL.size() + ")");
        }
    }

    static boolean has(PlayerEntity p, Goal g) {
        for (String k : g.items()) {
            int[] it = EndGame.find(k);
            if (it == null) continue;
            for (ItemStack s : p.inventory.main) if (EndGame.matches(s, it)) return true;
            for (ItemStack s : p.inventory.armor) if (EndGame.matches(s, it)) return true;
        }
        return false;
    }

    static String give(PlayerEntity p, String reward) {
        int n = 0;
        for (String r : reward.split(",")) {
            int c = r.lastIndexOf(':');
            ItemStack s = EndGame.stack(r.substring(0, c).trim(), Integer.parseInt(r.substring(c + 1).trim()));
            if (s == null) continue;
            n += s.count;
            if (!p.inventory.addStack(s) || s.count > 0) p.dropItem(s, 0f);
        }
        return n == 0 ? "" : n + " item" + (n == 1 ? "" : "s");
    }

    /** Readable names of a goal's reward, for a list (client: the game's own names). */
    public static String rewardText(Goal g) {
        List<String> out = new ArrayList<>();
        for (String r : g.reward().split(",")) {
            int c = r.lastIndexOf(':');
            ItemStack s = EndGame.stack(r.substring(0, c).trim(), 1);
            String name = r.substring(0, c);
            try { if (s != null) name = s.getItem().getTranslatedName(); } catch (Throwable ignored) {}
            out.add(r.substring(c + 1) + " " + name);
        }
        return String.join(", ", out);
    }

    /** Goals a player reached (goal id -> world time). */
    public static Map<String, Long> reached(World world, String player) {
        Map<String, Long> m = done(world).get(player.toLowerCase(Locale.ROOT));
        return m == null ? Map.of() : m;
    }

    /** Players by goals reached, most first. */
    public static List<Map.Entry<String, Integer>> leaderboard(World world) {
        List<Map.Entry<String, Integer>> out = new ArrayList<>();
        for (var e : done(world).entrySet()) out.add(Map.entry(e.getKey(), e.getValue().size()));
        out.sort((a, b) -> b.getValue() - a.getValue());
        return out;
    }

    private static Map<String, Map<String, Long>> done(World world) {
        Object key = WorldGenAmounts.storageKey(world);
        synchronized (perWorld) {
            Map<String, Map<String, Long>> d = perWorld.get(key);
            if (d != null) return d;
            d = new LinkedHashMap<>();
            File f = file(world);
            if (f != null && f.exists()) {
                try {
                    for (String line : Files.readAllLines(f.toPath())) {
                        String[] c = line.split("\t");
                        if (c.length >= 3) d.computeIfAbsent(c[0], k -> new LinkedHashMap<>()).put(c[1], Long.parseLong(c[2]));
                    }
                } catch (Exception ignored) {}
            }
            perWorld.put(key, d);
            return d;
        }
    }

    private static void save(World world) {
        File f = file(world);
        if (f == null) return;
        StringBuilder b = new StringBuilder();
        for (var p : done(world).entrySet()) for (var g : p.getValue().entrySet()) b.append(p.getKey()).append('\t').append(g.getKey()).append('\t').append(g.getValue()).append('\n');
        try { Files.writeString(f.toPath(), b); } catch (Exception ignored) {}
    }

    private static File file(World world) {
        File w = WorldGenAmounts.file(world);
        return w == null ? null : new File(w.getParentFile(), "eebalance-goals.dat");
    }
}
