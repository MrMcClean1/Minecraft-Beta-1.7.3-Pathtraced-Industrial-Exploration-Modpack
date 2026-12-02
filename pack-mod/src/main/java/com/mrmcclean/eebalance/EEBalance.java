package com.mrmcclean.eebalance;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.CraftingRecipeManager;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.recipe.ShapelessRecipe;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Difficulty for Equivalent Exchange's Philosopher's Stone exchanges, set in config/eebalance.properties
 * (difficulty=off|easy|normal|hard, default normal) and, in single player, in Options.
 *
 * <ul>
 *   <li>Off: nothing from EE can be crafted (EE blocks already in a world stay).</li>
 *   <li>Easy: EE as it ships.</li>
 *   <li>Normal: every exchange costs twice as much: half the output, or twice the inputs when only one comes out
 *       (if that would clash with another recipe's ingredients, or not fit the grid, that exchange is dropped).</li>
 *   <li>Hard: as Normal, and exchanges only go down in value or sideways: no iron to gold to diamond, no cheap ore
 *       into better ore, and no Gem of Eternal Density (it upgrades items by itself).</li>
 * </ul>
 * EE's own items (tools, rings, Dark Matter) are crafted as usual on every level but Off.
 */
public final class EEBalance implements ModInitializer {
    public static final Logger LOG = LogManager.getLogger("EE Balance");

    public enum Level { OFF, EASY, NORMAL, HARD }

    private static Level level = Level.NORMAL;
    private static boolean applied;
    private static List<Object> eeRecipes;          // EE's recipes as EE made them (null until first seen)
    private static final List<Object> added = new ArrayList<>();

    @Override
    public void onInitialize() {
        load();
        StackSizes.apply();
        boolean server = FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER;
        HeldLight.load(server, FabricLoader.getInstance().getGameDir());
        Extras.load(server, FabricLoader.getInstance().getGameDir());
        Timber.load(server);
        LargeCaverns.load(server);
        if (!server) HudText.load();
        WorldGenAmounts.load(server);
        com.mrmcclean.eebalance.endgame.EndGame.load(server);
        com.mrmcclean.eebalance.bots.Bots.setup(com.mrmcclean.eebalance.bots.PackBotEntity.class, com.mrmcclean.eebalance.bots.PackBotEntity::new);
        if (!server) save(); // the file gets the extras' lines too
        if (!server) invTweaksShift();
    }

    /**
     * Inventory Tweaks 1.31 takes shift-click for itself ("move all items of this kind"), and at a high frame rate it
     * acts before Beta sees the click and throws the click away: shift-click then never moved anything into a chest,
     * furnace or crafting table (Inventory Tweaks sends hotbar items to your other rows, never into the chest). So the
     * pack gives its move-all to the space bar (space + click) and leaves shift-click to Beta, as without the mod.
     * A key someone picked themselves (not shift) is kept.
     */
    private static void invTweaksShift() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve("InvTweaks.cfg");
        try {
            java.util.List<String> lines = Files.exists(f) ? new java.util.ArrayList<>(Files.readAllLines(f)) : new java.util.ArrayList<>();
            boolean found = false, changed = false;
            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i);
                if (!l.trim().startsWith("shortcutKeyAllItems")) continue;
                found = true;
                if (l.toUpperCase(java.util.Locale.ROOT).contains("SHIFT")) { lines.set(i, "shortcutKeyAllItems=SPACE"); changed = true; }
            }
            if (!found) { lines.add("shortcutKeyAllItems=SPACE"); changed = true; }
            if (changed) {
                Files.createDirectories(f.getParent());
                Files.write(f, lines);
                LOG.info("Inventory Tweaks: move-all is space + click, shift-click is Beta's again ({})", f);
            }
        } catch (Exception e) {
            LOG.warn("Inventory Tweaks settings: {}", e.toString());
        }
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties"); }

    private static void load() {
        Properties p = new Properties();
        try {
            if (Files.exists(file())) try (var in = Files.newInputStream(file())) { p.load(in); }
            level = Level.valueOf(p.getProperty("difficulty", "normal").trim().toUpperCase(java.util.Locale.ROOT));
        } catch (Exception e) {
            level = Level.NORMAL;
        }
        // (saved once everything has read the file: saving here wrote the other settings' defaults over yours)
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), "# Equivalent Exchange difficulty: off, easy, normal or hard (EE Balance, Beta PT Modpack)\n"
                    + "# off: nothing from EE can be crafted. easy: EE as it ships. normal: exchanges cost twice as much.\n"
                    + "# hard: as normal, and exchanges only go down in value (no Gem of Eternal Density).\n"
                    + "difficulty=" + level.name().toLowerCase(java.util.Locale.ROOT) + "\n"
                    + "# held torches light the area around you for mob spawning, melting and growth (true or false)\n"
                    + "heldLight=" + HeldLight.enabled + "\n"
                    + Extras.configLines()
                    + Timber.configLines()
                    + LargeCaverns.configLines()
                    + HudText.configLines()
                    + WorldGenAmounts.configLines()
                    + com.mrmcclean.eebalance.endgame.EndGame.configLines());
        } catch (Exception e) {
            LOG.warn("Couldn't save {}: {}", file(), e.toString());
        }
    }

    public static Level level() { return level; }

    /** Saves config/eebalance.properties with the current settings (the Options screen's toggles). */
    public static void saveSettings() { save(); }

    public static String buttonText() {
        String n = level.name();
        return "Equivalent Exchange: " + n.charAt(0) + n.substring(1).toLowerCase(java.util.Locale.ROOT);
    }

    /** Options button: Off, Easy, Normal, Hard, Off... saved and applied at once. */
    public static void cycle() {
        level = Level.values()[(level.ordinal() + 1) % Level.values().length];
        save();
        apply();
    }

    /** Client: English names for the pack's few unnamed blocks and items (see Names). */
    public static void nameUnnamed() { Names.fill(); }

    public static void applyOnce() {
        if (!applied) apply();
    }

    // ---------------------------------------------------------------- what is EE's

    private static String jarOf(Object o) {
        try {
            var cs = (o instanceof Class<?> c ? c : o.getClass()).getProtectionDomain().getCodeSource();
            return cs == null || cs.getLocation() == null ? "" : cs.getLocation().getPath();
        } catch (Throwable t) { return ""; }
    }

    private static final Map<Class<?>, Boolean> eeClass = new HashMap<>();

    private static boolean isEE(Item item) {
        return item != null && eeClass.computeIfAbsent(item.getClass(), c -> jarOf(c).toLowerCase(java.util.Locale.ROOT).contains("equivalentexchange")
                || c.getSimpleName().equals("ItemPhilosopherStone"));
    }

    private static Item item(ItemStack s) {
        return s == null || s.itemId < 0 || s.itemId >= Item.ITEMS.length ? null : Item.ITEMS[s.itemId];
    }

    private static boolean isStone(ItemStack s) {
        Item i = item(s);
        return i != null && i.getClass().getSimpleName().equals("ItemPhilosopherStone");
    }

    public static boolean eeInstalled() {
        for (Item i : Item.ITEMS) if (i != null && i.getClass().getSimpleName().equals("ItemPhilosopherStone")) return true;
        return false;
    }

    // ---------------------------------------------------------------- recipe fields (found by type: the game runs with intermediary names)

    private static ItemStack output(Object r) { return ((CraftingRecipe) r).getOutput(); }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> inputs(Object r) {
        List<ItemStack> out = new ArrayList<>();
        for (Class<?> c = r.getClass(); c != null && c != Object.class; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    if (f.getType() == ItemStack[].class) { for (ItemStack s : (ItemStack[]) f.get(r)) out.add(s); return out; }
                    if (List.class.isAssignableFrom(f.getType())) { for (Object o : (List<Object>) f.get(r)) if (o instanceof ItemStack s) out.add(s); return out; }
                } catch (Throwable ignored) {}
            }
        return out;
    }

    private static int[] size(Object r) {
        List<Integer> ints = new ArrayList<>();
        for (Field f : r.getClass().getDeclaredFields())
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType() == int.class)
                try { f.setAccessible(true); ints.add(f.getInt(r)); } catch (Throwable ignored) {}
        return ints.size() >= 2 ? new int[]{ints.get(0), ints.get(1)} : null;
    }

    // ---------------------------------------------------------------- applying a level

    @SuppressWarnings("unchecked")
    public static synchronized void apply() {
        applied = true;
        List<Object> list = (List<Object>) CraftingRecipeManager.getInstance().getRecipes();
        // pack fix first: IndustrialCraft 2 recipes made before its block items existed name the block's number,
        // not the item's, and could never be made (see ItemIds)
        int fixedIds = 0;
        for (Object r : list) {
            ItemStack o = output(r);
            if (o != null) { int f = ItemIds.fix(o.itemId); if (f != o.itemId) { o.itemId = f; fixedIds++; } }
            for (ItemStack s : inputs(r)) if (s != null) { int f = ItemIds.fix(s.itemId); if (f != s.itemId) { s.itemId = f; fixedIds++; } }
        }
        if (fixedIds > 0) LOG.info("Pack fix: {} recipe items pointed at a block number instead of its item; fixed", fixedIds);
        int charged = dropChargedDuplicates(list);
        if (charged > 0) LOG.info("Pack fix: {} IndustrialCraft 2 recipe(s) made a fully charged item from uncharged parts; removed", charged);
        ClassicIdFix.apply(); // classic mods using their old block numbers (Wireless Redstone)
        com.mrmcclean.eebalance.power.ConverterRecipes.add(list); // the pack's EU/MJ converters, now that IC2 and BuildCraft are loaded
        com.mrmcclean.eebalance.blocks.PackBlocks.addRecipes(list); // chunk loader and solar panels
        CopperBridge.addRecipes(list); // IC2 and It's Not Copper Tools: one copper
        if (eeRecipes == null) {
            eeRecipes = new ArrayList<>();
            for (Object r : list) {
                boolean ee = isEE(item(output(r)));
                for (ItemStack s : inputs(r)) if (isEE(item(s))) ee = true;
                if (ee) eeRecipes.add(r);
            }
            if (eeRecipes.isEmpty()) { LOG.info("Equivalent Exchange isn't installed: nothing to balance"); return; }
        }
        list.removeAll(eeRecipes);
        list.removeAll(added);
        added.clear();
        int exchanges = 0, dearer = 0, dropped = 0;
        // Shapeless recipes are matched by what's in the grid, in any order: two with the same ingredients clash and
        // only the first can be made. Doubling a recipe's inputs must not land on another recipe's ingredients.
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (Object r : list) if (r instanceof ShapelessRecipe) taken.add(key(inputs(r)));
        List<Object[]> toDouble = new ArrayList<>(); // {recipe, output, inputs}
        for (Object r : eeRecipes) {
            if (level == Level.OFF) { dropped++; continue; }
            ItemStack out = output(r);
            List<ItemStack> in = inputs(r);
            boolean exchange = in.stream().anyMatch(EEBalance::isStone) && !isEE(item(out));
            boolean density = item(out) != null && item(out).getClass().getSimpleName().equals("ItemEternalDensity");
            if (level == Level.HARD && density) { dropped++; continue; }
            if (exchange) exchanges++;
            if (!exchange || level == Level.EASY) { list.add(r); if (r instanceof ShapelessRecipe) taken.add(key(in)); continue; }
            if (level == Level.HARD && upward(out, in)) { dropped++; continue; }
            Object half = halved(r, out, in);
            if (half != null) { list.add(half); added.add(half); dearer++; if (half instanceof ShapelessRecipe) taken.add(key(in)); }
            else toDouble.add(new Object[]{r, out, in});
        }
        for (Object[] d : toDouble) { // one item out: twice the materials in, where they fit and don't clash
            @SuppressWarnings("unchecked") List<ItemStack> in = (List<ItemStack>) d[2];
            Object twice = doubled(d[0], (ItemStack) d[1], in);
            String k = twice == null ? null : key(inputs(twice));
            if (twice == null || taken.contains(k)) { dropped++; continue; }
            taken.add(k);
            list.add(twice); added.add(twice); dearer++;
        }
        LOG.info("Equivalent Exchange at {}: {} recipes, {} Philosopher's Stone exchanges ({} made dearer), {} removed",
                level, eeRecipes.size(), exchanges, dearer, dropped);
    }

    /**
     * IndustrialCraft 2 makes its electric items by two recipes: from empty batteries (an empty item) and from full
     * ones (a full item). The Electric Jetpack's battery is a BatBox, which holds no charge as an item, so its two
     * recipes are the same pattern and the first, a full jetpack, always won: 30,000 EU for nothing. Where two of
     * IndustrialCraft's shaped recipes share a pattern and make the same item, only the emptier one (higher damage)
     * is kept. Returns how many were removed.
     */
    private static int dropChargedDuplicates(List<Object> list) {
        Map<String, Object> kept = new HashMap<>();
        List<Object> drop = new ArrayList<>();
        for (Object r : list) {
            if (!(r instanceof ShapedRecipe)) continue;
            ItemStack out = output(r);
            Item it = item(out);
            if (it == null || !jarOf(it.getClass()).toLowerCase(java.util.Locale.ROOT).contains("industrialcraft")) continue;
            int[] wh = size(r);
            StringBuilder k = new StringBuilder().append(out.itemId).append('|').append(wh == null ? "?" : wh[0] + "x" + wh[1]).append(':');
            for (ItemStack s : inputs(r)) k.append(s == null ? "_" : s.itemId + "/" + s.getDamage()).append(',');
            Object prev = kept.get(k.toString());
            if (prev == null) { kept.put(k.toString(), r); continue; }
            if (output(prev).getDamage() == out.getDamage()) continue; // the same recipe twice: harmless
            if (out.getDamage() > output(prev).getDamage()) { drop.add(prev); kept.put(k.toString(), r); }
            else drop.add(r);
        }
        list.removeAll(drop);
        return drop.size();
    }

    /** What's in a shapeless recipe's grid, in a fixed order. */
    private static String key(List<ItemStack> in) {
        List<String> k = new ArrayList<>();
        for (ItemStack s : in) if (s != null) k.add(s.itemId + ":" + s.getDamage());
        java.util.Collections.sort(k);
        return String.join(",", k);
    }

    /** The same exchange with half the output (two or more come out); null otherwise. */
    private static Object halved(Object r, ItemStack out, List<ItemStack> in) {
        if (out.count < 2) return null;
        ItemStack half = out.copy();
        half.count = out.count / 2;
        if (r instanceof ShapelessRecipe) return new ShapelessRecipe(half, new ArrayList<>(in));
        int[] wh = size(r);
        if (r instanceof ShapedRecipe && wh != null) return new ShapedRecipe(wh[0], wh[1], in.toArray(new ItemStack[0]), half);
        return null;
    }

    /** The same exchange with twice the materials (shapeless, if they still fit the grid); null otherwise. */
    private static Object doubled(Object r, ItemStack out, List<ItemStack> in) {
        if (!(r instanceof ShapelessRecipe)) return null;
        List<ItemStack> materials = new ArrayList<>();
        for (ItemStack s : in) if (s != null && !isStone(s)) materials.add(s);
        if (1 + 2 * materials.size() > 9) return null;
        List<ItemStack> twice = new ArrayList<>();
        for (ItemStack s : in) if (s != null && isStone(s)) twice.add(s.copy());
        for (int k = 0; k < 2; k++) for (ItemStack s : materials) twice.add(s.copy());
        return new ShapelessRecipe(out.copy(), twice);
    }

    /** True if the exchange makes something worth more than any one of its materials (Hard forbids those). */
    private static boolean upward(ItemStack out, List<ItemStack> in) {
        double vo = Values.of(out);
        if (vo <= 0) return false; // unknown: let it be
        double most = 0;
        for (ItemStack s : in) {
            if (s == null || isStone(s)) continue;
            double v = Values.of(s);
            if (v <= 0) return false;
            most = Math.max(most, v);
        }
        return vo > most;
    }
}
