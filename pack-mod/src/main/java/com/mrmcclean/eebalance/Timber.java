package com.mrmcclean.eebalance;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

/**
 * Timber: chop the bottom of a tree and the whole trunk comes down (its logs drop as items; the leaves then decay
 * as usual). Single player reads config/eebalance.properties (and the Options screen's "Timber & Chests..."),
 * a server its server.properties: then it's the server's rule for everyone on it.
 *
 * Also here: shift-clicking items between your inventory and a modded chest or backpack (QuickMoveMixin), which
 * Beta only does for its own chest.
 */
public final class Timber {
    private Timber() {}

    public enum Mode { ALWAYS, SNEAKING }

    /** Modded trees by where they come from, each switched on its own (Options > Pack Options > Modded trees...). */
    public enum Kind {
        IC2("IndustrialCraft rubber trees", "timberIc2Trees", true), AETHER("Aether trees", "timberAetherTrees", true),
        TWILIGHT("Twilight Forest trees", "timberTwilightTrees", false),
        TROPICRAFT("Tropicraft palm trees", "timberTropicraftTrees", true),
        OTHER("Other mods' trees", "timberOtherTrees", true);
        public final String label, key;
        public final boolean byDefault;
        public boolean on;
        Kind(String label, String key, boolean byDefault) { this.label = label; this.key = key; this.byDefault = byDefault; this.on = byDefault; }
    }

    /** In the Twilight Forest's dimension (its trees are Beta's logs, so they're told apart by where they stand). */
    public static boolean inTwilight(World world) {
        try { return world.dimension != null && world.dimension.getClass().getName().toLowerCase(Locale.ROOT).contains("twilight"); } catch (Throwable t) { return false; }
    }

    /**
     * The Overworld's own trees: Beta's log, or a mod's that grows Beta's trees with its own logs (It's Not Copper
     * Tools: oak, birch, conifer and its new kinds). These follow the Vanilla trees switch, not Modded trees.
     */
    public static boolean overworldLog(int id) {
        if (id == Block.LOG.id) return true;
        Block b = id > 0 && id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
        if (b == null || !isLog(id)) return false;
        String key = "";
        try { key = String.valueOf(b.getTranslationKey()).toLowerCase(Locale.ROOT); } catch (Throwable ignored) {}
        return key.contains("notcoppertools"); // its logs are StationAPI's pillar blocks: only their name says whose
    }

    /** Which mod a log block comes from: its class's jar or package. */
    public static Kind kindOf(Block b) {
        String where = b.getClass().getName().toLowerCase(Locale.ROOT);
        try {
            var cs = b.getClass().getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) where += " " + cs.getLocation().getPath().toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {}
        if (where.contains("industrialcraft") || where.startsWith("ic2.")) return Kind.IC2;
        if (where.contains("aether")) return Kind.AETHER;
        if (where.contains("twilight") || b.getClass().getSimpleName().startsWith("BlockTF")) return Kind.TWILIGHT;
        if (where.contains("tropicraft")) return Kind.TROPICRAFT;
        return Kind.OTHER;
    }

    public static boolean enabled = true, vanilla = true, modded = true, needsAxe = true, shiftClickChests = true, nctLeafDrops = false;
    /** True on the current thread while a player is breaking a block with shears (LeafDropsMixin). */
    public static final ThreadLocal<Boolean> shearsBreaking = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static boolean holdingShears(PlayerEntity player) {
        return player != null && player.getHand() != null && player.getHand().getItem() instanceof net.minecraft.item.ShearsItem;
    }

    public static boolean isModdedLeafDropBlock(Block b) {
        if (b == null) return false;
        String n = b.getClass().getName();
        return "io.github.GlacialSkyfarer.notcoppertools.block.NCTLeavesBlock".equals(n)
                || "net.danygames2014.tropicraft.block.PalmLeavesBlock".equals(n)
                || "net.danygames2014.tropicraft.block.FruitTreeLeavesBlock".equals(n);
    }
    public static Mode mode = Mode.ALWAYS;
    /** Single player and client only: how loud mobs are (0 to 1), from the same Options screen (MobVolumeMixin). */
    public static float mobVolume = 1f;
    /** The most logs one tree may have: past this it's a build, or a giant, and is left alone. */
    static final int MAX_LOGS = 320;
    private static boolean server;

    /** /endgame reload on a server: read the settings again. */
    public static void reload(boolean isServer) { load(isServer); }

    static void load(boolean isServer) {
        server = isServer;
        Properties p = new Properties();
        Path f = server ? Path.of("server.properties") : FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        try {
            if (Files.exists(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); }
        } catch (Exception e) {
            EEBalance.LOG.warn("Timber: couldn't read {}: {}", f, e.toString());
        }
        enabled = bool(p, key("timber"), true);
        mode = "sneaking".equalsIgnoreCase(p.getProperty(key("timberMode"), "always").trim()) ? Mode.SNEAKING : Mode.ALWAYS;
        vanilla = bool(p, key("timberVanillaTrees"), true);
        modded = bool(p, key("timberModdedTrees"), false); // modded trees: switched on in the settings
        for (Kind k : Kind.values()) k.on = bool(p, key(k.key), k.byDefault); // and then each kind of them (the Twilight Forest's giants stand unless switched on)
        needsAxe = bool(p, key("timberNeedsAxe"), true);
        shiftClickChests = bool(p, key("shiftClickChests"), true);
        nctLeafDrops = bool(p, key("nctLeafDrops"), false);
        try { mobVolume = Math.max(0f, Math.min(1f, Float.parseFloat(p.getProperty("mobVolume", "1").trim()))); } catch (NumberFormatException e) { mobVolume = 1f; }
        if (server && Files.exists(f) && p.getProperty(key("timber")) == null) {
            try {
                Files.writeString(f, "\n# Timber (EE Balance): chop a tree's bottom log and the whole tree falls. timber-mode: the default for players\n"
                        + "# who haven't picked their own with /timber always or /timber sneak (the pack's Options button does it for them):\n"
                        + "# always, or sneaking. Vanilla and modded trees on their own; timber-needs-axe: only with an axe or chainsaw.\n"
                        + "timber=true\ntimber-mode=always\ntimber-vanilla-trees=true\ntimber-modded-trees=false\ntimber-needs-axe=true\n"
                        + "# with modded trees on, each kind on its own (true or false); Tropicraft palm trees also have their own default-on toggle\n"
                        + "timber-ic2-trees=true\ntimber-aether-trees=true\ntimber-twilight-trees=false\ntimber-tropicraft-trees=true\ntimber-other-trees=true\n"
                        + "# shift-click moves items between your inventory and modded chests and backpacks too (true or false)\n"
                        + "shift-click-chests=true\n"
                        + "# allow Copper Tools / modded leaves to drop leaf blocks without shears (false = shears only, like vanilla)\n"
                        + "nct-leaf-drops=false\n", java.nio.file.StandardOpenOption.APPEND);
            } catch (Exception ignored) {}
        }
        EEBalance.LOG.info("Timber: {} ({}, vanilla trees {}, modded trees {}, tropicraft palms {}, needs an axe {}); shift-click into modded chests {}; copper leaf drops {}",
                enabled ? "on" : "off", mode.name().toLowerCase(Locale.ROOT), vanilla, modded, Kind.TROPICRAFT.on, needsAxe, shiftClickChests, nctLeafDrops);
    }

    /** server.properties spells keys with dashes (timber-mode), eebalance.properties as written (timberMode). */
    private static String key(String k) { return server ? k.replaceAll("([A-Z])", "-$1").toLowerCase(Locale.ROOT) : k; }
    private static boolean bool(Properties p, String k, boolean def) { String v = p.getProperty(k); return v == null ? def : v.trim().equalsIgnoreCase("true"); }

    /** The lines for config/eebalance.properties (single player). */
    static String configLines() {
        return "# Timber: chop a tree's bottom log and the whole tree falls (true or false). timberMode: always, or sneaking (only\n"
                + "# while you sneak). Vanilla and modded trees can be switched on their own; timberNeedsAxe: only with an axe or chainsaw.\n"
                + "timber=" + enabled + "\ntimberMode=" + mode.name().toLowerCase(Locale.ROOT) + "\ntimberVanillaTrees=" + vanilla
                + "\ntimberModdedTrees=" + modded + "\ntimberNeedsAxe=" + needsAxe + "\n"
                + "# with modded trees on, each kind on its own: IndustrialCraft's rubber trees, the Aether's, the Twilight Forest's, Tropicraft's palm trees, other mods'\n"
                + "timberIc2Trees=" + Kind.IC2.on + "\ntimberAetherTrees=" + Kind.AETHER.on + "\ntimberTwilightTrees=" + Kind.TWILIGHT.on
                + "\ntimberTropicraftTrees=" + Kind.TROPICRAFT.on + "\ntimberOtherTrees=" + Kind.OTHER.on + "\n"
                + "# shift-click moves items between your inventory and modded chests and backpacks too (Beta does its own chest)\n"
                + "shiftClickChests=" + shiftClickChests + "\n"
                + "# allow Copper Tools / modded leaves to drop leaf blocks without shears (false = shears only, like vanilla)\n"
                + "nctLeafDrops=" + nctLeafDrops + "\n"
                + "# how loud mobs are, 0 (silent) to 1 (as loud as Beta makes them); also in Options > Pack Options\n"
                + "mobVolume=" + mobVolume + "\n";
    }

    /** Options screen: saves the file with the new values. */
    public static void changed() { EEBalance.saveSettings(); }

    // ------------------------------------------------------------------ which blocks are logs

    private static final String[] NOT_LOGS = {"plank", "stair", "slab", "step", "door", "fence", "sign", "chest", "table", "bench",
            "pipe", "crate", "box", "barrel", "frame", "ladder", "button", "plate", "lever", "torch", "bookshelf", "jukebox", "note",
            "planks", "board", "beam", "machine", "engine", "tank", "workbench", "furnace"};

    private static volatile Block[] cachedBlocks;
    private static volatile byte[] logCache;

    /** A tree's trunk: Beta's log, or a modded block of wood whose name says log or wood (IC2's rubber wood, the Twilight Forest's logs). */
    public static boolean isLog(int id) {
        if (id == Block.LOG.id) return true;
        if (id == Block.PLANKS.id || id <= 0 || id >= Block.BLOCKS.length) return false;
        Block b = Block.BLOCKS[id];
        if (b == null) return false;
        Block[] cb = cachedBlocks;
        byte[] lc = logCache;
        if (cb != null && lc != null && id < lc.length && cb[id] == b) {
            byte state = lc[id];
            if (state != 0) return state == 2;
        }
        boolean res = computeIsLog(b);
        cacheLogResult(id, b, res);
        return res;
    }

    private static boolean computeIsLog(Block b) {
        if (b.material != Material.WOOD) return false;
        String name = b.getTranslationKey();
        if (name == null) return false;
        name = name.toLowerCase(Locale.ROOT);
        String cls = b.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        if (!(name.contains("log") || name.contains("wood") || name.contains("trunk") || cls.contains("log"))) return false;
        for (String n : NOT_LOGS) if (name.contains(n)) return false;
        return true;
    }

    private static synchronized void cacheLogResult(int id, Block b, boolean res) {
        int len = Block.BLOCKS.length;
        if (logCache == null || logCache.length < len) {
            logCache = new byte[len];
            cachedBlocks = new Block[len];
        }
        cachedBlocks[id] = b;
        logCache[id] = (byte) (res ? 2 : 1);
    }

    private static boolean isLeaves(int id) {
        Block b = id > 0 && id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
        return b != null && b.material == Material.LEAVES;
    }

    private static boolean isCoconut(int id) {
        Block b = id > 0 && id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
        return b != null && "net.danygames2014.tropicraft.block.CoconutBlock".equals(b.getClass().getName());
    }

    /** An axe, or anything else that cuts wood faster than a hand (chainsaws, Dark Matter axes, the Twilight Forest's). */
    private static boolean axe(ItemStack hand) {
        if (hand == null || hand.getItem() == null) return false;
        try { return hand.getMiningSpeedMultiplier(Block.LOG) > 1.5f; } catch (Throwable t) { return false; }
    }

    // ------------------------------------------------------------------ felling

    /**
     * Called after a player broke a block (single player or the server; never a multiplayer client, whose world
     * isn't the real one). id, meta: what was there.
     */
    public static void afterBreak(World world, PlayerEntity player, int x, int y, int z, int id, int meta) {
        if (!enabled || world == null || player == null || world.isRemote) return;
        if (!isLog(id)) return;
        boolean isVanilla = overworldLog(id);
        Kind kind = kindOf(Block.BLOCKS[id]);
        // the Twilight Forest builds its trees from Beta's own logs: in its dimension its switch decides too.
        // Tropicraft palm trees have their own toggle (enabled by default) so they work even while general modded trees are off.
        boolean allowed = inTwilight(world) ? Kind.TWILIGHT.on && (isVanilla ? vanilla : modded)
                : isVanilla ? vanilla
                : kind == Kind.TROPICRAFT ? Kind.TROPICRAFT.on
                : modded && kind.on;
        if (!allowed) return;
        if (modeFor(player) == Mode.SNEAKING && !player.isSneaking()) return;
        if (needsAxe && !axe(player.getHand())) return;

        // the trunk: logs of the same kind touching the broken one (corners too: branches), never below it
        List<int[]> logs = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        todo.add(new int[]{x, y, z});
        seen.add(pack(x, y, z));
        int leaves = 0;
        while (!todo.isEmpty()) {
            int[] c = todo.poll();
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = 0; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        int nx = c[0] + dx, ny = c[1] + dy, nz = c[2] + dz;
                        if (ny < y || ny > 127 || !seen.add(pack(nx, ny, nz))) continue;
                        int n = world.getBlockId(nx, ny, nz);
                        if (n == id) {
                            if (logs.size() >= MAX_LOGS) return; // too big to be a tree
                            logs.add(new int[]{nx, ny, nz});
                            todo.add(new int[]{nx, ny, nz});
                        } else if (isLeaves(n)) leaves++;
                    }
        }
        // a tree has leaves on it; a log wall or a pile of logs doesn't
        if (logs.isEmpty() || leaves < 4) return;

        Block block = Block.BLOCKS[id];
        int done = 0;
        for (int[] l : logs) {
            ItemStack hand = player.getHand();
            if (needsAxe && !axe(hand)) break; // the axe broke on the way up
            int m = world.getBlockMeta(l[0], l[1], l[2]);
            if (world.getBlockId(l[0], l[1], l[2]) != id) continue;
            if (done < 12) world.worldEvent(2001, l[0], l[1], l[2], BreakEffect.data(id, m)); // breaking sound and bits, for the first few
            world.setBlock(l[0], l[1], l[2], 0);
            block.afterBreak(world, player, l[0], l[1], l[2], m); // its drops, as if broken by hand (rubber wood's resin too)
            if (hand != null && axe(hand)) {
                hand.damage(1, player);
                if (hand.count <= 0) player.clearStackInHand();
            }
            done++;
        }
        dropLeaves(world, logs, kind == Kind.TROPICRAFT);
    }

    /**
     * The leaves the tree leaves behind fall at once instead of decaying over the next minutes: every leaf block near
     * the felled logs with no log of any tree within radius blocks (4 for regular trees, 5 for wide Tropicraft palm
     * fronds) breaks with its normal drops: saplings, apples, a modded tree's own saplings, and hanging coconuts.
     */
    private static void dropLeaves(World world, List<int[]> logs, boolean palm) {
        if (logs.isEmpty()) return;
        int r = palm ? 5 : 4;
        // 1. Compute bounding box of felled trunk once.
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] l : logs) {
            if (l[0] < minX) minX = l[0];
            if (l[0] > maxX) maxX = l[0];
            if (l[1] < minY) minY = l[1];
            if (l[1] > maxY) maxY = l[1];
            if (l[2] < minZ) minZ = l[2];
            if (l[2] > maxZ) maxZ = l[2];
        }
        int cMinX = minX - r, cMaxX = maxX + r;
        int cMinY = Math.max(1, minY - 3), cMaxY = Math.min(127, maxY + 4);
        int cMinZ = minZ - r, cMaxZ = maxZ + r;

        int sMinX = minX - 2 * r, sMaxX = maxX + 2 * r;
        int sMinY = Math.max(1, minY - 7), sMaxY = Math.min(127, maxY + 8);
        int sMinZ = minZ - 2 * r, sMaxZ = maxZ + 2 * r;

        // 2. Single-pass scan with zero HashSet<Long> allocations: collect remaining logs & candidate leaves.
        List<int[]> nearLogs = new ArrayList<>();
        List<int[]> candidates = new ArrayList<>();
        for (int x = sMinX; x <= sMaxX; x++) {
            boolean inX = x >= cMinX && x <= cMaxX;
            for (int z = sMinZ; z <= sMaxZ; z++) {
                boolean inXZ = inX && z >= cMinZ && z <= cMaxZ;
                for (int y = sMinY; y <= sMaxY; y++) {
                    int id = world.getBlockId(x, y, z);
                    if (id == 0) continue;
                    if (id == Block.LOG.id || isLog(id)) {
                        nearLogs.add(new int[]{x, y, z});
                    } else if (inXZ && y >= cMinY && y <= cMaxY && (isLeaves(id) || (palm && isCoconut(id)))) {
                        candidates.add(new int[]{x, y, z, id});
                    }
                }
            }
        }

        // 3. Drop candidate leaves/coconuts within (r, [-3..4], r) of felled trunk and > (r, 4, r) from remaining logs.
        int logCount = nearLogs.size();
        int felledCount = logs.size();
        for (int i = 0; i < candidates.size(); i++) {
            int[] c = candidates.get(i);
            int x = c[0], y = c[1], z = c[2], id = c[3];
            if (!withinFelledTrunk(logs, felledCount, x, y, z, r)) continue;
            if (hasRemainingLogNear(nearLogs, logCount, x, y, z, r)) continue;
            int m = world.getBlockMeta(x, y, z);
            world.setBlock(x, y, z, 0);
            Block.BLOCKS[id].dropStacks(world, x, y, z, m);
        }
    }

    private static boolean withinFelledTrunk(List<int[]> logs, int count, int x, int y, int z, int r) {
        for (int i = 0; i < count; i++) {
            int[] l = logs.get(i);
            int dy = y - l[1];
            if (dy >= -3 && dy <= 4 && Math.abs(x - l[0]) <= r && Math.abs(z - l[2]) <= r) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRemainingLogNear(List<int[]> nearLogs, int count, int x, int y, int z, int r) {
        for (int i = 0; i < count; i++) {
            int[] nl = nearLogs.get(i);
            if (Math.abs(nl[0] - x) <= r && Math.abs(nl[1] - y) <= 4 && Math.abs(nl[2] - z) <= r) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ each player's own mode (servers)

    private static final Path PLAYERS = Path.of("timber-players.properties");
    private static Properties players;

    public static Mode modeFor(PlayerEntity player) {
        if (!server || player == null || player.name == null) return mode;
        String v = players().getProperty(player.name.toLowerCase(Locale.ROOT));
        return v == null ? mode : "sneaking".equals(v) ? Mode.SNEAKING : Mode.ALWAYS;
    }

    private static synchronized Properties players() {
        if (players == null) {
            players = new Properties();
            try { if (Files.exists(PLAYERS)) try (var r = Files.newBufferedReader(PLAYERS)) { players.load(r); } } catch (Exception ignored) {}
        }
        return players;
    }

    /** A player's own mode on this server (/timber always or /timber sneak, server/TimberCommand), saved. */
    public static void setPlayerMode(String name, Mode m) {
        synchronized (Timber.class) {
            players().setProperty(name.toLowerCase(Locale.ROOT), m == Mode.SNEAKING ? "sneaking" : "always");
            try (var w = Files.newBufferedWriter(PLAYERS)) { players.store(w, "Timber mode per player (EE Balance)"); } catch (Exception ignored) {}
        }
    }

    private static long pack(int x, int y, int z) { return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF); }
}
