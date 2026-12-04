package com.mrmcclean.eebalance;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.WeakHashMap;

/**
 * Two small extras, set in config/eebalance.properties (single player) or server.properties (server):
 *
 *   Bonus chest: a chest with a few starting items appears beside the spawn point of a new world (or, when the
 *     Twilight Forest has put its supply chest there, the items go in that one).
 *     bonusChest=true|false, bonusChestItems=id:count,id:count,... (single player; on by default)
 *     bonus-chest=true|false, bonus-chest-items=... (server; off by default)
 *   Death chest: when you die, your items go in a chest where you died (two side by side if need be) instead of
 *     scattering; if there's no room for the chest, they drop as usual.
 *     deathChest=true|false (single player; on by default), death-chest=true|false (server; on by default)
 */
public final class Extras {
    private Extras() {}

    static final String DEFAULT_ITEMS = "270:1,271:1,269:1,17:12,50:16,297:8"; // wooden pickaxe, axe, shovel, logs, torches, bread
    public static boolean bonusChest = true, deathChest = true;
    /** Percentage of carried stacks kept in the death chest (100 = keep all; <100 for hardcore partial loss). */
    public static int deathChestKeepPercent = 100;
    public static String bonusItems = DEFAULT_ITEMS;
    private static boolean server;

    static void load(boolean isServer, Path gameDir) {
        server = isServer;
        Properties p = new Properties();
        Path f = server ? Path.of("server.properties") : FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        try {
            if (Files.exists(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); }
        } catch (Exception e) {
            EEBalance.LOG.warn("Extras: couldn't read {}: {}", f, e.toString());
        }
        String bk = server ? "bonus-chest" : "bonusChest", dk = server ? "death-chest" : "deathChest", ik = server ? "bonus-chest-items" : "bonusChestItems";
        String kk = server ? "death-chest-keep-percent" : "deathChestKeepPercent";
        bonusChest = bool(p.getProperty(bk), !server);
        deathChest = bool(p.getProperty(dk), true);
        deathChestKeepPercent = clampPercent(p.getProperty(kk), 100);
        bonusItems = p.getProperty(ik, DEFAULT_ITEMS).trim();
        if (server && Files.exists(f) && (p.getProperty(bk) == null || p.getProperty(dk) == null)) {
            try {
                Files.writeString(f, "\n# Extras (EE Balance): a chest of starting items at a new world's spawn, and your items kept in a chest where you die\n"
                        + (p.getProperty(bk) == null ? bk + "=false\n" + ik + "=" + DEFAULT_ITEMS + "\n" : "")
                        + (p.getProperty(dk) == null ? dk + "=true\n" + kk + "=100\n" : ""), java.nio.file.StandardOpenOption.APPEND);
            } catch (Exception ignored) {}
        }
        EEBalance.LOG.info("Extras: bonus chest {}, death chest {} (keep {}%)", bonusChest ? "on" : "off", deathChest ? "on" : "off", deathChestKeepPercent);
    }

    /** The lines for config/eebalance.properties (single player). */
    static String configLines() {
        return "# a chest of starting items beside the spawn point of a new world (true or false), and what's in it: id:count,id:count\\n".replace("\\n", "\n")
                + "bonusChest=" + bonusChest + "\nbonusChestItems=" + bonusItems + "\n"
                + "# your items go in a chest where you die, instead of scattering (true or false); deathChestKeepPercent=100 keeps all (lower for hardcore)\n"
                + "deathChest=" + deathChest + "\ndeathChestKeepPercent=" + deathChestKeepPercent + "\n";
    }

    private static boolean bool(String v, boolean def) { return v == null ? def : v.trim().equalsIgnoreCase("true"); }
    private static int clampPercent(String v, int def) {
        if (v == null) return def;
        try { return Math.max(0, Math.min(100, Integer.parseInt(v.trim()))); } catch (NumberFormatException e) { return def; }
    }

    // ------------------------------------------------------------------ bonus chest

    private static final WeakHashMap<World, Boolean> done = new WeakHashMap<>();

    /** The Create New World screen's "Bonus chest" button (client only): what the next new world gets. */
    public static final String[] PRESET_NAMES = {"Settings file", "Off", "Starter", "Diamond kit", "Survival kit"};
    private static final String[] PRESET_ITEMS = {null, "",
            DEFAULT_ITEMS,
            "322:1,278:1,277:1,279:1,276:1,259:1,49:20,50:64,297:16", // golden apple, diamond pickaxe, shovel, axe, sword, flint and steel, obsidian, torches, bread
            "274:1,273:1,275:1,272:1,17:32,50:32,320:16,58:1,61:1,54:1"}; // stone tools, logs, torches, pork, crafting table, furnace, chest
    /** Index into PRESET_NAMES chosen on the Create New World screen; 0 = whatever the settings file says. Reset each time the screen opens. */
    public static int newWorldPreset = 0;

    /** Every world tick (WorldExtrasMixin): a new world's chest, once, in its first half minute. */
    public static void worldTick(World w) {
        if (w.isRemote || w.dimension == null || w.dimension.id != 0) return;
        long t = w.getTime();
        if (t > 600 && t % 200 == 0) tfRefills(w);
        if (t < 20 || t > 600 || done.containsKey(w)) return;
        done.put(w, true);
        boolean chosen = newWorldPreset > 0 && newWorldPreset < PRESET_ITEMS.length;
        boolean off = chosen ? PRESET_ITEMS[newWorldPreset].isEmpty() : !bonusChest;
        try {
            List<ItemStack> items = off ? new ArrayList<>() : parse(chosen ? PRESET_ITEMS[newWorldPreset] : bonusItems);
            int[] at = new int[3];
            ChestBlockEntity supply = supplyChest(w, at);
            if (supply != null) {
                // The Twilight Forest's supply chest (its own golden apple and diamond tools) follows the pack's bonus
                // chest setting: it holds the chosen items instead of its own, or is gone when the bonus chest is off.
                for (int i = 0; i < supply.size(); i++) supply.setStack(i, null);
                if (off) {
                    w.setBlock(at[0], at[1], at[2], 0);
                    EEBalance.LOG.info("Bonus chest off: the Twilight Forest's supply chest removed");
                } else {
                    fill(supply, 0, items);
                    EEBalance.LOG.info("Bonus chest items put in the Twilight Forest's supply chest (instead of its own)");
                }
                tfRefills(w); // it may have made two (the spawn point on a chunk's edge): the other one goes now
                return;
            }
            if (off) return;
            int x = w.getProperties().getSpawnX() + 2, z = w.getProperties().getSpawnZ() + 2;
            w.getChunkSource().getChunk(x >> 4, z >> 4);
            int y = w.getTopSolidBlockY(x, z);
            if (y < 2 || y > 120 || w.getBlockId(x, y, z) == 54 || w.getBlockId(x, y - 1, z) == 54) return;
            if (!w.setBlock(x, y, z, 54)) return;
            if (w.getBlockEntity(x, y, z) instanceof ChestBlockEntity chest) fill(chest, 0, items);
            EEBalance.LOG.info("Bonus chest at {} {} {}", x, y, z);
        } catch (Throwable t2) {
            EEBalance.LOG.warn("Bonus chest failed: {}", t2.toString());
        }
    }

    /**
     * The Twilight Forest makes its supply chest again whenever another chunk touching the spawn point is decorated
     * (its check takes a chunk's edge as inside it, so up to four chunks qualify): later on, it filled a chest by spawn
     * with its golden apple, diamond tools and the rest a second time, over the bonus chest's items or in a new chest.
     * Its exact eight stacks (slot 0 a golden apple, slot 5 fourteen, slot 7 sixty-four) are taken out again; a chest
     * left empty by that, which it put there, goes too.
     */
    private static void tfRefills(World w) {
        int sx = w.getProperties().getSpawnX(), sz = w.getProperties().getSpawnZ();
        List<ChestBlockEntity> candidates = new ArrayList<>();
        for (Object o : w.blockEntities) {
            if (!(o instanceof ChestBlockEntity c)) continue;
            if (Math.abs(c.x - sx) <= 9 && Math.abs(c.z - sz) <= 9 && c.y >= 40 && c.y <= 127 && c.size() >= 8) {
                candidates.add(c);
            }
        }
        for (ChestBlockEntity c : candidates) {
            if (w.getBlockId(c.x, c.y, c.z) != 54) continue;
            ItemStack a = c.getStack(0), f = c.getStack(5), h = c.getStack(7);
            if (a == null || a.itemId != 322 || f == null || f.count != 14 || h == null || h.count != 64) continue;
            for (int i = 0; i < 8; i++) c.setStack(i, null);
            boolean empty = true;
            for (int i = 0; i < c.size(); i++) if (c.getStack(i) != null) { empty = false; break; }
            if (empty) w.setBlock(c.x, c.y, c.z, 0);
            EEBalance.LOG.info("The Twilight Forest made its supply chest again at {} {} {}: its items taken out{}", c.x, c.y, c.z, empty ? ", chest removed" : "");
        }
    }

    /**
     * Twilight Forest 1.4 puts a supply chest on the ground near a new world's spawn point (a golden apple, diamond
     * tools, flint and steel, obsidian and red mushrooms: what its portal and the trip need). It's there before the
     * world's first tick. Returns it when there is one, so the pack's items go in it instead of a second chest.
     */
    private static ChestBlockEntity supplyChest(World w, int[] at) {
        int sx = w.getProperties().getSpawnX(), sz = w.getProperties().getSpawnZ();
        for (Object o : w.blockEntities) {
            if (!(o instanceof ChestBlockEntity c)) continue;
            if (Math.abs(c.x - sx) > 9 || Math.abs(c.z - sz) > 9 || c.y < 40 || c.y > 127) continue;
            if (w.getBlockId(c.x, c.y, c.z) != 54) continue;
            for (int i = 0; i < c.size(); i++)
                if (c.getStack(i) != null && c.getStack(i).itemId == 322) { at[0] = c.x; at[1] = c.y; at[2] = c.z; return c; } // its golden apple
        }
        return null;
    }

    static List<ItemStack> parse(String s) {
        List<ItemStack> out = new ArrayList<>();
        for (String part : s.split("[,;]")) {
            String[] f = part.trim().split(":");
            try {
                int id = Integer.parseInt(f[0].trim()), n = f.length > 1 ? Integer.parseInt(f[1].trim()) : 1, meta = f.length > 2 ? Integer.parseInt(f[2].trim()) : 0;
                if (id <= 0 || id >= net.minecraft.item.Item.ITEMS.length || net.minecraft.item.Item.ITEMS[id] == null) continue;
                int max = Math.max(1, net.minecraft.item.Item.ITEMS[id].getMaxCount());
                while (n > 0) { int c = Math.min(n, max); out.add(new ItemStack(id, c, meta)); n -= c; }
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    private static int fill(ChestBlockEntity chest, int from, List<ItemStack> stacks) {
        int i = from;
        for (ItemStack s : stacks) { if (i >= chest.size()) break; chest.setStack(i++, s); }
        return i;
    }

    // ------------------------------------------------------------------ death chest

    /** Puts the player's items in a chest (or two) where they stand. True when it did (nothing is left to drop). */
    public static boolean deathChest(PlayerEntity p) {
        if (!deathChest || p.world == null || p.world.isRemote) return false;
        List<ItemStack> all = new ArrayList<>();
        for (ItemStack s : p.inventory.main) if (s != null) all.add(s);
        for (ItemStack s : p.inventory.armor) if (s != null) all.add(s);
        if (all.isEmpty()) return false;
        World w = p.world;
        int originalCount = all.size();
        if (deathChestKeepPercent <= 0) return false;
        if (deathChestKeepPercent < 100) {
            int keep = Math.max(1, (int) Math.round(originalCount * (deathChestKeepPercent / 100.0)));
            java.util.Collections.shuffle(all, w.random);
            all = new ArrayList<>(all.subList(0, Math.min(keep, originalCount)));
        }
        int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
        int y0 = Math.max(2, Math.min(120, (int) Math.floor(p.boundingBox.minY + 0.01))); // feet (a player's y is its eyes)
        int[][] around = {
                {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {1, -1}, {-1, 1}, {-1, -1},
                {2, 0}, {-2, 0}, {0, 2}, {0, -2}
        };
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int pass = 0; pass < 2; pass++) {
            boolean needSupport = (pass == 0);
            for (int dy = 0; dy <= 3; dy++) {
                for (int[] a : around) {
                    int cx = x + a[0], cz = z + a[1], cy = y0 + dy;
                    if (!canPlaceChest(w, cx, cy, cz, needSupport)) continue;
                    int[] second = null;
                    if (all.size() > 27) {
                        for (int[] b : dirs) {
                            if (canPlaceChest(w, cx + b[0], cy, cz + b[1], needSupport)) { second = b; break; }
                        }
                        if (second == null && pass == 0) continue;
                        if (second == null) {
                            // Fallback: place second chest at any nearby replaceable spot within radius 2
                            for (int[] b : around) {
                                int sx = x + b[0], sz = z + b[1];
                                if (sx == cx && sz == cz) continue;
                                if (canPlaceChest(w, sx, cy, sz, false)) { second = new int[]{sx - cx, sz - cz}; break; }
                            }
                            if (second == null) continue;
                        }
                    }
                    ensureSafeBase(w, cx, cy, cz);
                    w.setBlock(cx, cy, cz, 54);
                    if (second != null) {
                        ensureSafeBase(w, cx + second[0], cy, cz + second[1]);
                        w.setBlock(cx + second[0], cy, cz + second[1], 54);
                    }
                    if (!(w.getBlockEntity(cx, cy, cz) instanceof ChestBlockEntity c1)) {
                        w.setBlock(cx, cy, cz, 0);
                        if (second != null) w.setBlock(cx + second[0], cy, cz + second[1], 0);
                        continue;
                    }
                    ChestBlockEntity c2 = second == null ? null : w.getBlockEntity(cx + second[0], cy, cz + second[1]) instanceof ChestBlockEntity c ? c : null;
                    int cap = c1.size() + (c2 != null ? c2.size() : 0);
                    if (cap < all.size()) {
                        w.setBlock(cx, cy, cz, 0);
                        if (second != null) w.setBlock(cx + second[0], cy, cz + second[1], 0);
                        continue;
                    }
                    int n1 = 0, n2 = 0;
                    for (ItemStack s : all) {
                        if (n1 < c1.size()) c1.setStack(n1++, s);
                        else if (c2 != null && n2 < c2.size()) c2.setStack(n2++, s);
                    }
                    java.util.Arrays.fill(p.inventory.main, null);
                    java.util.Arrays.fill(p.inventory.armor, null);
                    EEBalance.LOG.info("Death chest for {} at {} {} {} ({} of {} stacks)", p.name, cx, cy, cz, all.size(), originalCount);
                    try {
                        String summary = all.size() == originalCount
                                ? all.size() + " stacks"
                                : "kept " + all.size() + " of " + originalCount + " stacks";
                        p.sendMessage("§eDeath chest at " + cx + ", " + cy + ", " + cz + " (" + summary + ")");
                    } catch (Throwable ignored) {}
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean replaceable(int id, boolean allowLava) {
        return id == 0 || id == 8 || id == 9 || id == 31 || id == 32 || id == 37 || id == 38 || id == 39 || id == 40 || id == 78
                || (allowLava && (id == 10 || id == 11));
    }

    private static boolean canPlaceChest(World w, int x, int y, int z, boolean needSupport) {
        if (y < 1 || y > 120) return false;
        if (!replaceable(w.getBlockId(x, y, z), !needSupport)) return false;
        if (w.getBlockEntity(x, y, z) != null) return false;
        // never beside another chest: Beta would join them (a death in your base would merge into your storage, or
        // make a chest three long that can't all be opened)
        if (w.getBlockId(x - 1, y, z) == 54 || w.getBlockId(x + 1, y, z) == 54
                || w.getBlockId(x, y, z - 1) == 54 || w.getBlockId(x, y, z + 1) == 54) return false;
        if (!needSupport) return true;
        int below = w.getBlockId(x, y - 1, z);
        return below != 0 && below != 8 && below != 9 && below != 10 && below != 11;
    }

    private static void ensureSafeBase(World w, int x, int y, int z) {
        if (y <= 1) return;
        int below = w.getBlockId(x, y - 1, z);
        if (below == 10 || below == 11) w.setBlock(x, y - 1, z, 4); // cobblestone under chest if dying in lava
    }
}
