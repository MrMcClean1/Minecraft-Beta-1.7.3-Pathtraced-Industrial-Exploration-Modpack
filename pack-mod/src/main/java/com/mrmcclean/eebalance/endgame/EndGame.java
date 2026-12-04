package com.mrmcclean.eebalance.endgame;

import com.mrmcclean.eebalance.EEBalance;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.function.BiConsumer;

/**
 * End game options (EE Balance), each on its own: boss trophies that late recipes need, goals with rewards (and on a
 * server, announcements and a leaderboard), better Twilight Forest treasure, and on a server faction wars. Single
 * player: config/eebalance.properties and Options > Pack Options > End game, changed while you play. A server:
 * server.properties, re-read with /endgame reload (ops).
 */
public final class EndGame {
    private EndGame() {}

    /** Bosses drop trophies; the end game machines and armour need one (used up) to craft. */
    public static boolean bossTrophies = false;
    /** Goals: reaching one gives its reward (and on a server, tells everyone). */
    public static boolean goals = true, goalsAnnounce = true;
    /** Pinned subtle 1-line "Next Goal" HUD tracker (toggleable in Options > Pack Options > End game). */
    public static boolean goalsHud = true;
    /** Top-center Boss Health Bar near Battle Tower / Aether / Twilight bosses (toggleable). */
    public static boolean bossBar = true;
    /** Goals give their reward items (off: goals are only a checklist). */
    public static boolean goalRewards = false;
    /** Goals list preset when config/eebalance-goals.json is absent: auto, default, adventure, hardcore. */
    public static String goalsPreset = "auto";
    /** The Twilight Forest's hollow hills hold more and better treasure, by size. */
    public static boolean twilightTreasure = true;
    /** Server: factions at war may build and break in each other's land (/f war, /f peace). */
    public static boolean factionWars = false;

    private static boolean server;

    /** How a message reaches a player (set by the client and by the server). */
    public static BiConsumer<PlayerEntity, String> tell = (p, m) -> {};
    /** A message to everyone (server); single player: to you. */
    public static java.util.function.Consumer<String> announce = m -> {};

    public static void load(boolean isServer) {
        server = isServer;
        Properties p = new Properties();
        Path f = server ? Path.of("server.properties") : FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        try { if (Files.exists(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); } } catch (Exception ignored) {}
        bossTrophies = bool(p, "bossTrophies", false);
        goals = bool(p, "goals", true);
        goalsAnnounce = bool(p, "goalsAnnounce", true);
        goalsHud = bool(p, "goalsHud", true);
        bossBar = bool(p, "bossBar", true);
        goalRewards = bool(p, "goalRewards", false);
        goalsPreset = p.getProperty(key("goalsPreset"), "auto").trim().toLowerCase(Locale.ROOT);
        twilightTreasure = bool(p, "twilightTreasure", true);
        factionWars = bool(p, "factionWars", false);
        Goals.load(FabricLoader.getInstance().getConfigDir(), goalsPreset);
        if (server && Files.exists(f) && p.getProperty(key("bossTrophies")) == null) {
            try {
                Files.writeString(f, "\n# End game (EE Balance): boss-trophies: the Aether's bosses drop trophies that the end game machines and armour need\n"
                        + "# (quarry, Dark Matter: bronze; nuclear reactor, mass fabricator: silver; quantum suit, Red Matter: gold).\n"
                        + "# goals: a checklist of big steps, told to everyone (goals-announce), with a few items each (goal-rewards), /goals and /goals top. twilight-treasure: better\n"
                        + "# loot in hollow hills. faction-wars: /f war lets factions build and break in each other's land. /endgame reload\n"
                        + "boss-trophies=false\ngoals=true\ngoals-announce=true\ngoal-rewards=false\ntwilight-treasure=true\nfaction-wars=false\n",
                        java.nio.file.StandardOpenOption.APPEND);
            } catch (Exception ignored) {}
        }
        EEBalance.LOG.info("End game: boss trophies {}, goals {}, Twilight treasure {}, faction wars {}", bossTrophies, goals, twilightTreasure, factionWars);
    }

    private static String key(String k) { return server ? k.replaceAll("([A-Z])", "-$1").toLowerCase(Locale.ROOT) : k; }
    private static boolean bool(Properties p, String k, boolean def) { String v = p.getProperty(key(k)); return v == null ? def : v.trim().equalsIgnoreCase("true"); }

    public static String configLines() {
        return "# End game: bossTrophies (the Aether's bosses drop trophies the end game machines and armour need), goals (rewards\n"
                + "# for big steps), goalsHud (pinned next-goal line), bossBar (boss HP bar), goalsPreset (auto, default, adventure, hardcore; overridden by config/eebalance-goals.json), twilightTreasure (better hollow hill loot).\n"
                + "bossTrophies=" + bossTrophies + "\ngoals=" + goals + "\ngoalsHud=" + goalsHud + "\nbossBar=" + bossBar + "\ngoalRewards=" + goalRewards + "\ngoalsPreset=" + goalsPreset + "\ntwilightTreasure=" + twilightTreasure + "\n";
    }

    // ------------------------------------------------------------------ items by translation key (numbers differ between installs)

    private static final Map<String, int[]> BY_KEY = new HashMap<>();

    /**
     * An item by its translation key, as the game and the mods name it ("item.emerald" is Beta's diamond,
     * "blockMacerator" IC2's macerator, "tile.buildcraft.quarry"): {id, meta}, meta -1 when any; null if not there.
     * The same on a client and a server (no English names needed).
     */
    public static int[] find(String key) {
        synchronized (BY_KEY) {
            if (BY_KEY.isEmpty())
                for (int id = 1; id < Item.ITEMS.length; id++) {
                    Item it = Item.ITEMS[id];
                    if (it == null) continue;
                    boolean sub = it.hasSubtypes();
                    for (int meta = 0; meta < (sub ? 16 : 1); meta++) {
                        String k;
                        try { k = new ItemStack(id, 1, meta).getTranslationKey(); } catch (Throwable t) { continue; }
                        if (k == null || k.equals("null")) continue;
                        BY_KEY.putIfAbsent(k, new int[]{id, sub ? meta : -1});
                    }
                }
            int[] r = BY_KEY.get(key);
            if (r == null) r = BY_KEY.get("item." + key);
            if (r == null) r = BY_KEY.get("tile." + key);
            return r;
        }
    }

    public static boolean matches(ItemStack s, int[] item) { return s != null && item != null && s.itemId == item[0] && (item[1] < 0 || s.getDamage() == item[1]); }

    /** "key:count" or "key:lo-hi" (several, comma separated) as stacks; unknown keys are left out. */
    public static ItemStack stack(String key, int count) {
        int[] it = find(key);
        return it == null ? null : new ItemStack(it[0], count, Math.max(0, it[1]));
    }

    // ------------------------------------------------------------------ boss trophies

    public static final String[] TROPHY = {"Bronze Boss Trophy", "Silver Boss Trophy", "Gold Boss Trophy"};
    public static final String[] BOSS = {"the Slider", "the Valkyrie Queen", "the Sun Spirit"};
    /** What needs which trophy (0 bronze, 1 silver, 2 gold), by name. */
    private static final String[][] GATED = {
            {"tile.buildcraft.quarry", "item.darkMatter"},
            {"blockNuclearReactor", "tile.blockReactorChamber", "blockMatter"},
            {"item.itemArmorQuantumHelmet", "item.itemArmorQuantumChestplate", "item.itemArmorQuantumLegs", "item.itemArmorQuantumBoots",
                    "item.darkMatterHelmet", "item.darkMatterArmor", "item.darkMatterGreaves", "item.darkMatterBoots"}};
    private static List<int[]>[] gated;

    /** The trophy a stack needs to be crafted (0-2), or -1. */
    @SuppressWarnings("unchecked")
    public static int trophyFor(ItemStack s) {
        if (s == null) return -1;
        if (gated == null) {
            List<int[]>[] g = new List[3];
            for (int t = 0; t < 3; t++) { g[t] = new ArrayList<>(); for (String k : GATED[t]) { int[] it = find(k); if (it != null) g[t].add(it); } }
            gated = g;
        }
        for (int t = 0; t < 3; t++) for (int[] it : gated[t]) if (matches(s, it)) return t;
        return -1;
    }

    public static int trophyItem(int tier) { return EndGameItems.trophy(tier); }

    public static boolean hasTrophy(PlayerEntity p, int tier) {
        int id = trophyItem(tier);
        if (id <= 0) return true; // no trophy item (a mod missing): nothing to need
        for (ItemStack s : p.inventory.main) if (s != null && s.itemId == id) return true;
        return false;
    }

    public static void useTrophy(PlayerEntity p, int tier) {
        int id = trophyItem(tier);
        if (id > 0) p.inventory.remove(id);
    }

    /** An Aether boss died: its trophy (when trophies or goals are on). */
    public static void bossDied(LivingEntity e) {
        if (e.world == null || e.world.isRemote || !(bossTrophies || goals)) return;
        int tier = bossTier(e);
        if (tier < 0) return;
        int id = trophyItem(tier);
        if (id > 0) e.dropItem(id, 1);
    }

    static int bossTier(Object e) {
        String n = e.getClass().getName();
        if (!n.startsWith("com.matthewperiut.aether.")) return -1;
        boolean boss;
        try { boss = (Boolean) e.getClass().getMethod("isBoss").invoke(e); } catch (Throwable t) { boss = !n.endsWith("EntityValkyrie"); }
        if (!boss) return -1;
        if (n.endsWith("EntitySlider")) return 0;
        if (n.endsWith("EntityValkyrie")) return 1;
        if (n.endsWith("EntityFireMonster")) return 2;
        return -1;
    }

    // ------------------------------------------------------------------ Twilight Forest treasure

    private static final String[][] TREASURE = {
            {"item.emerald:1-2", "item.ingotGold:3-6", "item.ingotIron:4-8", "item.itemIngotAdvIron:2-4", "item.itemRubber:4-8", "item.appleGold:0-1"},
            {"item.emerald:3-5", "item.ingotGold:6-10", "item.itemPartCircuitAdv:1-3", "item.covalenceDust:8-16", "item.aether.zanite:2-4", "item.appleGold:1"},
            {"item.emerald:6-10", "tile.blockDiamond:1", "item.itemPartCircuitAdv:3-5", "item.darkMatter:1-2", "tile.aether.enchanted_gravitite:2-4", "item.appleGold:1-2"}};

    /** After a hollow hill was made: its chests get treasure for its size (1 small, 2 medium, 3 large). */
    public static void hollowHill(World world, Object hill, int x, int y, int z) {
        if (!twilightTreasure || world == null || world.isRemote) return;
        int size = 1;
        for (var f : hill.getClass().getDeclaredFields())
            if (f.getType() == int.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                try { f.setAccessible(true); size = Math.max(1, Math.min(3, f.getInt(hill))); break; } catch (Throwable ignored) {}
            }
        int r = 8 + size * 8;
        Random rand = new Random(world.getSeed() ^ (x * 341873128712L + z * 132897987541L));
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (!world.isPosLoaded(x + dx, 64, z + dz)) continue;
            for (int dy = -12; dy <= 12; dy++)
                if (world.getBlockEntity(x + dx, y + dy, z + dz) instanceof ChestBlockEntity chest) fill(chest, TREASURE[size - 1], rand);
        }
    }

    static void fill(ChestBlockEntity chest, String[] loot, Random rand) {
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < chest.size(); i++) if (chest.getStack(i) == null) free.add(i);
        java.util.Collections.shuffle(free, rand);
        int k = 0;
        for (String l : loot) {
            int c = l.lastIndexOf(':');
            String[] range = l.substring(c + 1).split("-");
            int lo = Integer.parseInt(range[0]), hi = range.length > 1 ? Integer.parseInt(range[1]) : lo;
            int n = lo + (hi > lo ? rand.nextInt(hi - lo + 1) : 0);
            ItemStack st = n > 0 ? stack(l.substring(0, c), n) : null;
            if (st == null || k >= free.size()) continue;
            chest.setStack(free.get(k++), st);
        }
    }
}
