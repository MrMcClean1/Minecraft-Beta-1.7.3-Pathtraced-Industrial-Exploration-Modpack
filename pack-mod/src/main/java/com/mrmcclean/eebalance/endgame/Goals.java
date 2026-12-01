package com.mrmcclean.eebalance.endgame;

import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Goals (End game): big steps across the pack's mods. Reaching one (having its item, or for the bosses, their
 * trophy) gives its reward once per player, and tells everyone on a server. Kept per world in
 * data/eebalance-goals.dat (player, goal, world time). /goals and /goals top on a server; Pack Options > End game >
 * Goals in single player.
 */
public final class Goals {
    private Goals() {}

    /** stage: "Early", "Mid" or "Late" (the list is in the order to do them: /goals and the K screen suggest the next). */
    public record Goal(String id, String title, String[] items, String reward, String stage) {}

    private static Goal early(String id, String title, String items, String reward) { return new Goal(id, title, items.split(" "), reward, "Early"); }
    private static Goal mid(String id, String title, String items, String reward) { return new Goal(id, title, items.split(" "), reward, "Mid"); }
    private static Goal late(String id, String title, String items, String reward) { return new Goal(id, title, items.split(" "), reward, "Late"); }

    public static final String[] STAGES = {"Early", "Mid", "Late"};

    /** Any one of the items reaches the goal. Rewards: item name:count, by English name (Beta calls diamonds "emerald"). */
    public static final List<Goal> ALL = List.of(
            // early: the first days, then IndustrialCraft's first steps
            early("table", "A crafting table", "tile.workbench", "tile.torch:8"),
            early("stonepick", "Stone tools: a stone pickaxe", "item.pickaxeStone", "tile.torch:8"),
            early("iron", "Smelt iron: an iron ingot", "item.ingotIron", "item.coal:8"),
            early("ironpick", "Iron tools: an iron pickaxe", "item.pickaxeIron", "item.bread:4"),
            early("resin", "Tap a rubber tree: Sticky Resin", "item.itemHarz", "item.itemRubber:4"),
            early("copper", "Copper or tin from their ores", "item.itemIngotCopper item.itemIngotTin item.notcoppertools.copper_ingot", "item.ingotIron:4"),
            early("diamond", "Diamonds", "item.emerald", "item.ingotIron:8"),
            early("ironchest", "More room: an Iron Chest", "tile.ironchests.iron_chest", "tile.torch:16"),
            // mid: power, machines, pipes, the Aether, Equivalent Exchange
            mid("generator", "Power: a Generator", "blockGenerator", "item.itemBatRE:1"),
            mid("macerator", "Industrial start: a Macerator", "blockMacerator", "itemCable:16,item.redstone:16"),
            mid("circuit", "Electronics: an Electronic Circuit", "item.itemPartCircuit", "item.redstone:16"),
            mid("elecfurnace", "Faster smelting: an Electric Furnace", "blockElecFurnace", "item.itemPartCircuit:1"),
            mid("batbox", "Keep power: a BatBox", "blockBatBox", "item.itemBatRE:1"),
            mid("bronzetools", "Bronze tools (any)", "item.itemToolBronzePickaxe item.itemToolBronzeAxe item.itemToolBronzeSword item.itemToolBronzeSpade", "item.itemIngotTin:4"),
            mid("drill", "A Mining Drill", "item.itemToolDrill", "item.itemBatRE:1"),
            mid("engine", "BuildCraft: a Redstone Engine", "tile.buildcraft.redstone_engine", "tile.buildcraft.wooden_item_pipe:8"),
            mid("pipes", "Move items: Wooden Transport Pipe", "tile.buildcraft.wooden_item_pipe", "tile.buildcraft.cobblestone_item_pipe:16"),
            mid("ambrosium", "Into the Aether: Ambrosium", "item.aether.ambrosium", "item.appleGold:1"),
            mid("aether", "Aether tools: Zanite", "item.aether.zanite", "item.appleGold:2"),
            mid("philstone", "Equivalent Exchange: Philosopher's Stone", "item.philStoneC", "item.yellowDust:16"),
            mid("mfe", "Store more power: an MFE", "blockMFE", "item.itemPartCircuitAdv:2"),
            // late: the end game
            late("quarry", "Dig without digging: a Quarry", "tile.buildcraft.quarry", "item.emerald:2"),
            late("reactor", "Nuclear power: a Nuclear Reactor", "blockNuclearReactor", "item.itemReactorPlating:4,item.emerald:4"),
            late("massfab", "Matter from energy: a Mass Fabricator", "blockMatter", "item.itemMatter:8"),
            late("uu", "First UU-Matter", "item.itemMatter", "item.emerald:4"),
            late("quantum", "Quantum suit (any piece)", "item.itemArmorQuantumHelmet item.itemArmorQuantumChestplate item.itemArmorQuantumLegs item.itemArmorQuantumBoots", "tile.blockDiamond:2"),
            late("darkmatter", "Dark Matter", "item.darkMatter", "item.emerald:4"),
            late("darktools", "Dark Matter tools", "item.darkPickaxe item.darkHammer item.darkAxe", "item.darkMatter:2"),
            late("darkarmor", "Dark Matter armour (any piece)", "item.darkMatterHelmet item.darkMatterArmor item.darkMatterGreaves item.darkMatterBoots", "tile.blockDiamond:2"),
            late("bronze", "Beat the Slider (Bronze Boss Trophy)", "item.eebalance.bronze_trophy", "item.emerald:3"),
            late("silver", "Beat the Valkyrie Queen (Silver Boss Trophy)", "item.eebalance.silver_trophy", "item.emerald:6"),
            late("gold", "Beat the Sun Spirit (Gold Boss Trophy)", "item.eebalance.gold_trophy", "tile.blockDiamond:3"));

    /** The first goals in the list a player hasn't reached yet (what to do next), up to n. */
    public static List<Goal> next(Map<String, Long> mine, int n) {
        List<Goal> out = new ArrayList<>();
        for (Goal g : ALL) { if (!mine.containsKey(g.id())) out.add(g); if (out.size() >= n) break; }
        return out;
    }

    private static final WeakHashMap<Object, Map<String, Map<String, Long>>> perWorld = new WeakHashMap<>();
    private static int ticks;

    /** Each world tick (WorldExtrasMixin): every few seconds, each player's inventory against the goals. */
    public static void tick(World world) {
        if (!EndGame.goals || world.isRemote || ++ticks % 40 != 0) return;
        for (Object o : world.players) if (o instanceof PlayerEntity p) check(world, p);
    }

    /** Earlier goals a later one means you did: a stone pickaxe means a crafting table, and so on. */
    private static final String[][] IMPLIES = {
            {"ironpick", "iron", "stonepick", "table"}, {"stonepick", "table"}, {"iron", "table"},
            {"bronzetools", "copper"}, {"elecfurnace", "circuit", "generator"}, {"macerator", "generator"}, {"batbox", "circuit"},
            {"mfe", "batbox", "circuit"}, {"drill", "circuit"}, {"pipes", "table"}, {"engine", "pipes"},
            {"quarry", "engine"}, {"reactor", "circuit"}, {"massfab", "circuit"}, {"uu", "massfab"},
            {"quantum", "circuit"}, {"darktools", "darkmatter"}, {"darkarmor", "darkmatter"}};

    private static final WeakHashMap<Object, Set<String>> caughtUp = new WeakHashMap<>();

    /**
     * Once per player each time they join: goals already done before are marked quietly, with no reward and no
     * announcement. Looks at what they carry, what is in the chests and machines loaded around (every block entity
     * in the loaded chunks), the machines and engines standing in the world, and the earlier steps those imply.
     * Returns how many it found.
     */
    static int catchUp(World world, PlayerEntity p, Map<String, Long> mine) {
        Set<Integer> blocks = new HashSet<>();
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack s : p.inventory.main) if (s != null) stacks.add(s);
        for (ItemStack s : p.inventory.armor) if (s != null) stacks.add(s);
        try {
            for (Object o : new ArrayList<>(world.blockEntities)) {
                if (!(o instanceof BlockEntity be)) continue;
                try { blocks.add(world.getBlockId(be.x, be.y, be.z)); } catch (Throwable ignored) {}
                if (be instanceof Inventory inv) for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.getStack(i); if (s != null) stacks.add(s); }
            }
        } catch (Throwable ignored) {}
        int found = 0;
        for (Goal g : ALL) {
            if (mine.containsKey(g.id())) continue;
            boolean ok = false;
            for (String k : g.items()) {
                int[] it = EndGame.find(k);
                if (it == null) continue;
                if (blocks.contains(it[0])) ok = true;
                for (ItemStack s : stacks) if (EndGame.matches(s, it)) { ok = true; break; }
                if (ok) break;
            }
            if (ok) { mine.put(g.id(), world.getTime()); found++; }
        }
        boolean more = true;
        while (more) {
            more = false;
            for (String[] im : IMPLIES) {
                if (!mine.containsKey(im[0])) continue;
                for (int i = 1; i < im.length; i++) if (!mine.containsKey(im[i])) { mine.put(im[i], world.getTime()); found++; more = true; }
            }
        }
        if (found > 0) save(world);
        return found;
    }

    public static void check(World world, PlayerEntity p) {
        Map<String, Map<String, Long>> done = done(world);
        Map<String, Long> mine = done.computeIfAbsent(p.name.toLowerCase(Locale.ROOT), k -> new LinkedHashMap<>());
        if (caughtUp.computeIfAbsent(world, k -> new HashSet<>()).add(p.name.toLowerCase(Locale.ROOT))) {
            int n = catchUp(world, p, mine);
            if (n > 0) EndGame.tell.accept(p, "§6Goals: " + n + " you had already done " + (n == 1 ? "is" : "are") + " ticked off §8(K: your goals)");
        }
        for (Goal g : ALL) {
            if (mine.containsKey(g.id()) || !has(p, g)) continue;
            mine.put(g.id(), world.getTime());
            save(world);
            String rewardText = EndGame.goalRewards ? give(p, g.reward()) : "";
            EndGame.tell.accept(p, "§6Goal reached: §f" + g.title() + (rewardText.isEmpty() ? "" : "§6. Reward: §f" + rewardText));
            List<Goal> nx = next(mine, 1);
            if (!nx.isEmpty()) EndGame.tell.accept(p, "§7Next goal: " + nx.get(0).title() + " §8(K: all goals)");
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
