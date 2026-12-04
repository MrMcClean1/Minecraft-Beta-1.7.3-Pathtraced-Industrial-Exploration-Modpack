package com.mrmcclean.eebalance.endgame;

import com.google.gson.*;
import com.mrmcclean.eebalance.EEBalance;
import com.mrmcclean.eebalance.WorldGenAmounts;
import com.mrmcclean.eebalance.packmods.PackMods;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Data-driven Goals (End game): big steps across a modpack.
 * Loads from config/eebalance-goals.json when present, otherwise picks a bundled preset (default, adventure,
 * hardcore, or auto based on PackMods' preset).
 *
 * Supported goal kinds:
 *   - "item": player carries any target item key (default)
 *   - "kill": player kills N mobs/bosses matching any target class/name substring
 *   - "dimension": player enters a dimension matching any target id or name substring
 *   - "height": player reaches altitude matching <=Y or >=Y
 *   - "town": player's bots have at least N finished town/base buildings
 *
 * Kept per world in eebalance-goals.dat (and eebalance-kills.dat). Also writes a lightweight chapter summary
 * to ~/.minecraft-through-the-ages/chapters.properties for the Through the Ages cross-version progression.
 */
public final class Goals {
    private Goals() {}

    /** stage: "Early", "Mid" or "Late" (the list is in the order to do them: /goals and the K screen suggest the next). */
    public record Goal(String id, String title, String kind, String[] targets, int count, String reward, String stage) {
        public Goal(String id, String title, String[] items, String reward, String stage) {
            this(id, title, "item", items, 1, reward, stage);
        }
        /** Backwards-compatible alias for target keys. */
        public String[] items() { return targets; }
    }

    private static Goal early(String id, String title, String items, String reward) { return new Goal(id, title, "item", items.split(" "), 1, reward, "Early"); }
    private static Goal mid(String id, String title, String items, String reward) { return new Goal(id, title, "item", items.split(" "), 1, reward, "Mid"); }
    private static Goal late(String id, String title, String items, String reward) { return new Goal(id, title, "item", items.split(" "), 1, reward, "Late"); }

    public static final String[] STAGES = {"Early", "Mid", "Late"};

    /** Built-in default goal list for the Beta PT Modpack (All Mods / Science). */
    public static final List<Goal> DEFAULT_GOALS = List.of(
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

    /** Active goal list (replaced by config/eebalance-goals.json or a preset on load). */
    public static volatile List<Goal> ALL = DEFAULT_GOALS;
    public static volatile String activeSource = "default";

    /** Loads goals from config/eebalance-goals.json if present, else the chosen preset (or auto from PackMods). */
    public static void load(Path configDir, String preset) {
        if (configDir != null) {
            Path custom = configDir.resolve("eebalance-goals.json");
            if (Files.isRegularFile(custom)) {
                try {
                    List<Goal> parsed = parseJson(Files.readString(custom, StandardCharsets.UTF_8));
                    if (!parsed.isEmpty()) {
                        ALL = List.copyOf(parsed);
                        activeSource = custom.getFileName().toString();
                        EEBalance.LOG.info("Goals: loaded {} goals from {}", ALL.size(), custom);
                        return;
                    }
                } catch (Exception e) {
                    EEBalance.LOG.warn("Goals: couldn't parse {}: {}", custom, e.toString());
                }
            }
        }
        String p = preset == null ? "auto" : preset.trim().toLowerCase(Locale.ROOT);
        if (p.equals("auto") && configDir != null) {
            try {
                PackMods pm = PackMods.load(configDir.resolve("packmods.properties").toFile());
                if ("Adventure".equalsIgnoreCase(pm.preset)) p = "adventure";
            } catch (Throwable ignored) {}
        }
        if (p.equals("adventure") || p.equals("hardcore")) {
            try (InputStream in = Goals.class.getResourceAsStream("/goals/" + p + ".json")) {
                if (in != null) {
                    List<Goal> parsed = parseJson(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    if (!parsed.isEmpty()) {
                        ALL = List.copyOf(parsed);
                        activeSource = "preset:" + p;
                        EEBalance.LOG.info("Goals: loaded {} goals from preset {}", ALL.size(), p);
                        return;
                    }
                }
            } catch (Exception e) {
                EEBalance.LOG.warn("Goals: couldn't load preset {}: {}", p, e.toString());
            }
        }
        ALL = DEFAULT_GOALS;
        activeSource = "default";
    }

    /** Parses a JSON array of goals. Accepts both "targets" (array or space-separated string) and legacy "items". */
    public static List<Goal> parseJson(String json) {
        List<Goal> out = new ArrayList<>();
        JsonElement root = new JsonParser().parse(json);
        if (!root.isJsonArray()) return out;
        for (JsonElement el : root.getAsJsonArray()) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            String id = str(o, "id", "");
            String title = str(o, "title", id);
            if (id.isEmpty()) continue;
            String kind = str(o, "kind", "item").toLowerCase(Locale.ROOT);
            String reward = str(o, "reward", "");
            String stage = normalizeStage(str(o, "stage", "Early"));
            int count = 1;
            if (o.has("count") && o.get("count").isJsonPrimitive()) {
                try { count = Math.max(1, o.get("count").getAsInt()); } catch (NumberFormatException ignored) {}
            }
            String[] targets = parseTargets(o.has("targets") ? o.get("targets") : o.get("items"));
            out.add(new Goal(id, title, kind, targets, count, reward, stage));
        }
        return out;
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString().trim() : def;
    }

    private static String normalizeStage(String s) {
        if ("mid".equalsIgnoreCase(s)) return "Mid";
        if ("late".equalsIgnoreCase(s)) return "Late";
        return "Early";
    }

    private static String[] parseTargets(JsonElement el) {
        if (el == null || el.isJsonNull()) return new String[0];
        if (el.isJsonArray()) {
            List<String> l = new ArrayList<>();
            for (JsonElement x : el.getAsJsonArray()) if (x.isJsonPrimitive()) { String s = x.getAsString().trim(); if (!s.isEmpty()) l.add(s); }
            return l.toArray(new String[0]);
        }
        if (el.isJsonPrimitive()) {
            String s = el.getAsString().trim();
            return s.isEmpty() ? new String[0] : s.split("\\s+");
        }
        return new String[0];
    }

    /** Writes the currently active goals to a JSON file so pack makers or players can edit them. */
    public static void exportJson(Path dest) throws java.io.IOException {
        JsonArray arr = new JsonArray();
        for (Goal g : ALL) {
            JsonObject o = new JsonObject();
            o.addProperty("id", g.id());
            o.addProperty("title", g.title());
            o.addProperty("kind", g.kind());
            JsonArray t = new JsonArray();
            for (String s : g.targets()) t.add(s);
            o.add("targets", t);
            if (g.count() > 1) o.addProperty("count", g.count());
            o.addProperty("reward", g.reward());
            o.addProperty("stage", g.stage());
            arr.add(o);
        }
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        if (dest.getParent() != null) Files.createDirectories(dest.getParent());
        Files.writeString(dest, gson.toJson(arr) + "\n", StandardCharsets.UTF_8);
    }

    /** The first goals in the list a player hasn't reached yet (what to do next), up to n. */
    public static List<Goal> next(Map<String, Long> mine, int n) {
        List<Goal> out = new ArrayList<>();
        for (Goal g : ALL) { if (!mine.containsKey(g.id())) out.add(g); if (out.size() >= n) break; }
        return out;
    }

    private static final WeakHashMap<Object, Map<String, Map<String, Long>>> perWorld = new WeakHashMap<>();
    private static final WeakHashMap<Object, Map<String, Map<String, Integer>>> killsPerWorld = new WeakHashMap<>();
    private static int ticks;

    /** Each world tick (WorldExtrasMixin): every few seconds, each player's progress against the goals. */
    public static void tick(World world) {
        if (!EndGame.goals || world.isRemote || ++ticks % 40 != 0) return;
        for (Object o : world.players) if (o instanceof PlayerEntity p) check(world, p);
    }

    /** Hooked in BossTrophyMixin (LivingEntity.onKilledBy): records mob/boss kills for "kill" goals. */
    public static void onKill(Entity adversary, LivingEntity victim) {
        if (!EndGame.goals || victim == null || victim.world == null || victim.world.isRemote) return;
        PlayerEntity killer = null;
        if (adversary instanceof PlayerEntity pe) killer = pe;
        else if (adversary instanceof ArrowEntity arrow && arrow.owner instanceof PlayerEntity pe) killer = pe;
        if (killer == null || killer.name == null) return;
        String victimId = null;
        try { victimId = net.minecraft.entity.EntityRegistry.getId(victim); } catch (Throwable ignored) {}
        String victimName = victim.getClass().getSimpleName();
        String victimFull = victim.getClass().getName();
        String playerKey = killer.name.toLowerCase(Locale.ROOT);
        Map<String, Integer> myKills = kills(victim.world).computeIfAbsent(playerKey, k -> new LinkedHashMap<>());
        boolean matchedAny = false;
        for (Goal g : ALL) {
            if (!"kill".equals(g.kind())) continue;
            if (matchesKill(victimId, victimName, victimFull, g.targets())) {
                myKills.merge(g.id(), 1, Integer::sum);
                matchedAny = true;
            }
        }
        if (matchedAny) {
            saveKills(victim.world);
            check(victim.world, killer);
        }
    }

    static boolean matchesKill(String entityId, String simpleName, String fullName, String[] targets) {
        String idl = entityId == null ? "" : entityId.toLowerCase(Locale.ROOT);
        String sl = simpleName == null ? "" : simpleName.toLowerCase(Locale.ROOT);
        String fl = fullName == null ? "" : fullName.toLowerCase(Locale.ROOT);
        for (String t : targets) {
            if (t == null) continue;
            String tl = t.trim().toLowerCase(Locale.ROOT);
            if (tl.isEmpty()) continue;
            String core = tl;
            if (core.length() > 6 && core.endsWith("entity")) core = core.substring(0, core.length() - 6);
            else if (core.length() > 6 && core.startsWith("entity")) core = core.substring(6);
            if (!idl.isEmpty() && (idl.equals(tl) || idl.equals(core) || (tl.length() >= 4 && idl.contains(tl)) || (core.length() >= 4 && idl.contains(core)))) return true;
            if (sl.equals(tl) || (tl.length() >= 4 && sl.contains(tl)) || fl.endsWith("." + tl)) return true;
        }
        return false;
    }

    /** Earlier goals a later one means you did: a stone pickaxe means a crafting table, and so on. */
    private static final String[][] IMPLIES = {
            {"ironpick", "iron", "stonepick", "table"}, {"stonepick", "table"}, {"iron", "table"},
            {"bronzetools", "copper"}, {"elecfurnace", "circuit", "generator"}, {"macerator", "generator"}, {"batbox", "circuit"},
            {"mfe", "batbox", "circuit"}, {"drill", "circuit"}, {"pipes", "table"}, {"engine", "pipes"},
            {"quarry", "engine"}, {"reactor", "circuit"}, {"massfab", "circuit"}, {"uu", "massfab"},
            {"quantum", "circuit"}, {"darktools", "darkmatter"}, {"darkarmor", "darkmatter"}};

    private static final WeakHashMap<Object, Set<String>> caughtUp = new WeakHashMap<>();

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
        Set<String> validIds = new HashSet<>();
        for (Goal g : ALL) validIds.add(g.id());
        for (Goal g : ALL) {
            if (mine.containsKey(g.id()) || !"item".equals(g.kind())) continue;
            boolean ok = false;
            for (String k : g.targets()) {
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
                for (int i = 1; i < im.length; i++)
                    if (validIds.contains(im[i]) && !mine.containsKey(im[i])) { mine.put(im[i], world.getTime()); found++; more = true; }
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
        boolean changed = false;
        for (Goal g : ALL) {
            if (mine.containsKey(g.id()) || !satisfied(world, p, g)) continue;
            mine.put(g.id(), world.getTime());
            changed = true;
            save(world);
            String rewardText = EndGame.goalRewards && !g.reward().isEmpty() ? give(p, g.reward()) : "";
            EndGame.tell.accept(p, "§6Goal reached: §f" + g.title() + (rewardText.isEmpty() ? "" : "§6. Reward: §f" + rewardText));
            List<Goal> nx = next(mine, 1);
            if (!nx.isEmpty()) EndGame.tell.accept(p, "§7Next goal: " + nx.get(0).title() + " §8(K: all goals)");
            if (EndGame.goalsAnnounce) EndGame.announce.accept("§6" + p.name + " reached a goal: §f" + g.title() + " §7(" + mine.size() + " of " + ALL.size() + ")");
        }
        if (changed) recordChapterProgress(p.name, mine.size(), ALL.size());
    }

    static boolean satisfied(World world, PlayerEntity p, Goal g) {
        return switch (g.kind()) {
            case "item" -> has(p, g);
            case "kill" -> killCount(world, p.name, g.id()) >= g.count();
            case "dimension" -> inDimension(world, g.targets());
            case "height" -> matchesHeight(p, g.targets());
            case "town" -> com.mrmcclean.eebalance.bots.Town.buildingCount(world, p.name) >= g.count();
            default -> has(p, g);
        };
    }

    static boolean has(PlayerEntity p, Goal g) {
        for (String k : g.targets()) {
            int[] it = EndGame.find(k);
            if (it == null) continue;
            for (ItemStack s : p.inventory.main) if (EndGame.matches(s, it)) return true;
            for (ItemStack s : p.inventory.armor) if (EndGame.matches(s, it)) return true;
        }
        return false;
    }

    private static int killCount(World world, String player, String goalId) {
        Map<String, Integer> m = kills(world).get(player.toLowerCase(Locale.ROOT));
        return m == null ? 0 : m.getOrDefault(goalId, 0);
    }

    private static boolean inDimension(World world, String[] targets) {
        if (world == null || world.dimension == null) return false;
        String idStr = String.valueOf(world.dimension.id);
        String cls = world.dimension.getClass().getName().toLowerCase(Locale.ROOT);
        for (String t : targets) {
            String tl = t.toLowerCase(Locale.ROOT);
            if (idStr.equals(tl) || cls.contains(tl)) return true;
        }
        return false;
    }

    private static boolean matchesHeight(PlayerEntity p, String[] targets) {
        int y = (int) Math.floor(p.boundingBox.minY + 0.01);
        for (String t : targets) {
            try {
                if (t.startsWith("<=") && y <= Integer.parseInt(t.substring(2).trim())) return true;
                if (t.startsWith(">=") && y >= Integer.parseInt(t.substring(2).trim())) return true;
                if (t.startsWith("<") && y < Integer.parseInt(t.substring(1).trim())) return true;
                if (t.startsWith(">") && y > Integer.parseInt(t.substring(1).trim())) return true;
            } catch (NumberFormatException ignored) {}
        }
        return false;
    }

    static String give(PlayerEntity p, String reward) {
        int n = 0;
        for (String r : reward.split(",")) {
            int c = r.lastIndexOf(':');
            if (c <= 0) continue;
            ItemStack s = EndGame.stack(r.substring(0, c).trim(), Integer.parseInt(r.substring(c + 1).trim()));
            if (s == null) continue;
            n += s.count;
            if (!p.inventory.addStack(s) || s.count > 0) p.dropItem(s, 0f);
        }
        return n == 0 ? "" : n + " item" + (n == 1 ? "" : "s");
    }

    /** Readable names of a goal's reward, for a list (client: the game's own names). */
    public static String rewardText(Goal g) {
        if (g.reward() == null || g.reward().isEmpty()) return "";
        List<String> out = new ArrayList<>();
        for (String r : g.reward().split(",")) {
            int c = r.lastIndexOf(':');
            if (c <= 0) continue;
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
            File f = file(world, "eebalance-goals.dat");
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

    private static Map<String, Map<String, Integer>> kills(World world) {
        Object key = WorldGenAmounts.storageKey(world);
        synchronized (killsPerWorld) {
            Map<String, Map<String, Integer>> d = killsPerWorld.get(key);
            if (d != null) return d;
            d = new LinkedHashMap<>();
            File f = file(world, "eebalance-kills.dat");
            if (f != null && f.exists()) {
                try {
                    for (String line : Files.readAllLines(f.toPath())) {
                        String[] c = line.split("\t");
                        if (c.length >= 3) d.computeIfAbsent(c[0], k -> new LinkedHashMap<>()).put(c[1], Integer.parseInt(c[2]));
                    }
                } catch (Exception ignored) {}
            }
            killsPerWorld.put(key, d);
            return d;
        }
    }

    private static void save(World world) {
        File f = file(world, "eebalance-goals.dat");
        if (f == null) return;
        StringBuilder b = new StringBuilder();
        for (var p : done(world).entrySet()) for (var g : p.getValue().entrySet()) b.append(p.getKey()).append('\t').append(g.getKey()).append('\t').append(g.getValue()).append('\n');
        try { Files.writeString(f.toPath(), b); } catch (Exception ignored) {}
    }

    private static void saveKills(World world) {
        File f = file(world, "eebalance-kills.dat");
        if (f == null) return;
        StringBuilder b = new StringBuilder();
        for (var p : kills(world).entrySet()) for (var g : p.getValue().entrySet()) b.append(p.getKey()).append('\t').append(g.getKey()).append('\t').append(g.getValue()).append('\n');
        try { Files.writeString(f.toPath(), b); } catch (Exception ignored) {}
    }

    private static File file(World world, String name) {
        File w = WorldGenAmounts.file(world);
        return w == null ? null : new File(w.getParentFile(), name);
    }

    /** Records Beta Modpack chapter progress into the shared Through the Ages progress file. */
    private static void recordChapterProgress(String player, int completed, int total) {
        try {
            Path dir = Path.of(System.getProperty("user.home"), ".minecraft-through-the-ages");
            Files.createDirectories(dir);
            Path f = dir.resolve("chapters.properties");
            Properties p = new Properties();
            if (Files.isRegularFile(f)) try (var r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) { p.load(r); }
            String key = "beta_modpack." + activeSource.replaceAll("[^A-Za-z0-9_]", "_");
            int prev = Integer.parseInt(p.getProperty(key + ".done", "0"));
            if (completed >= prev) {
                p.setProperty(key + ".done", String.valueOf(completed));
                p.setProperty(key + ".total", String.valueOf(total));
                p.setProperty(key + ".player", player);
                if (total > 0 && completed >= total) p.setProperty(key + ".completed", "true");
                try (var w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                    p.store(w, "Through the Ages: cross-version chapter progression");
                }
            }
        } catch (Throwable ignored) {}
    }
}
