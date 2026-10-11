package com.alexmcclellan.eebalance.ami;

import net.glasslauncher.mods.alwaysmoreitems.api.RecipeRegistry;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.RecipeCategory;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.RecipeHandler;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.wrapper.CraftingRecipeWrapper;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.wrapper.ShapedCraftingRecipeWrapper;
import net.glasslauncher.mods.alwaysmoreitems.util.AlwaysMoreItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Works out how to craft a recipe when some of its ingredients are missing but can themselves be crafted from what
 * you carry, as deep as needed (a BuildCraft Quarry: diamond, gold, iron and stone gears, each made from the one
 * before, down to sticks from planks from logs). It simulates your inventory and returns the crafts in order,
 * deepest first, or null when it can't be done with what you have. Only crafting recipes that fit the grid you
 * have open are used (2x2 in the inventory, 3x3 at a crafting table).
 *
 * Recipes that use a tool or Equivalent Exchange's items are never chosen for the missing parts: a tool stays in
 * the grid and the Philosopher's Stone would trade your materials away. Each item gets up to 8 recipes tried,
 * 7 levels deep, and the search stops after 4,000 tries.
 */
public final class CraftPlanner {
    private CraftPlanner() {}

    /** One craft: the recipe's ingredients per grid position (each a list of what's accepted), how many times. */
    public static final class Step {
        public final List<List<ItemStack>> inputs;
        public final int width, height; // shaped size, or 0 for shapeless
        public final ItemStack output;
        public final int times;
        Step(List<List<ItemStack>> inputs, int width, int height, ItemStack output, int times) {
            this.inputs = inputs; this.width = width; this.height = height; this.output = output; this.times = times;
        }
        /** The grid slot (0-based, row by row on a grid of this size) for input k. */
        public int gridIndex(int k, int grid) { return width > 0 ? k % width + k / width * grid : k; }
    }

    private static final int MAX_DEPTH = 7, MAX_RECIPES = 8, BUDGET = 4000;
    private static int tries;
    /** Why the last plan failed (for the test report): the item it couldn't get, how deep, how many tries. */
    public static String lastFailure = "";

    /** The crafts to make one set of this recipe (it last), or null. inventory: the 36 main slots. */
    public static List<Step> plan(Object wrapper, int grid, ItemStack[] inventory) {
        if (!(wrapper instanceof CraftingRecipeWrapper top)) return null;
        Map<Long, Integer> sim = new HashMap<>();
        for (ItemStack s : inventory) if (s != null && s.count > 0) sim.merge(key(s.itemId, s.getDamage()), s.count, Integer::sum);
        List<Step> steps = new ArrayList<>();
        tries = 0;
        Step last = step(top, 1, grid);
        if (last == null) return null;
        for (List<ItemStack> alts : last.inputs) {
            if (alts.isEmpty()) continue;
            if (!obtainAny(alts, 1, 0, new HashSet<>(), sim, steps, grid)) {
                lastFailure = "no way to get " + alts.get(0).itemId + ":" + alts.get(0).getDamage() + " (" + alts.size() + " kinds accepted) after " + tries + " tries; have " + sim;
                return null;
            }
        }
        steps.add(last);
        return steps;
    }

    private static boolean obtainAny(List<ItemStack> alts, int n, int depth, Set<Integer> path, Map<Long, Integer> sim, List<Step> steps, int grid) {
        for (ItemStack a : alts) if (count(sim, a) >= n) { take(sim, a, n); return true; }
        for (ItemStack a : alts) if (obtain(a, n, depth, path, sim, steps, grid)) return true;
        return false;
    }

    /** Takes n of this item from the simulated inventory, crafting what's missing first. */
    private static boolean obtain(ItemStack want, int n, int depth, Set<Integer> path, Map<Long, Integer> sim, List<Step> steps, int grid) {
        int have = count(sim, want);
        if (have >= n) { take(sim, want, n); return true; }
        if (depth >= MAX_DEPTH || path.contains(want.itemId) || ++tries > BUDGET) return false;
        path.add(want.itemId);
        try {
            int need = n - have;
            for (CraftingRecipeWrapper w : recipesFor(want)) {
                Step s = step(w, 1, grid);
                if (s == null || !usable(s)) continue;
                int times = (need + s.output.count - 1) / s.output.count;
                if (times > 64) continue;
                Map<Long, Integer> saved = new HashMap<>(sim);
                int stepsBefore = steps.size();
                boolean ok = true;
                for (List<ItemStack> alts : s.inputs) {
                    if (alts.isEmpty()) continue;
                    if (!obtainAny(alts, times, depth + 1, path, sim, steps, grid)) { ok = false; break; }
                }
                if (ok) {
                    steps.add(new Step(s.inputs, s.width, s.height, s.output, times));
                    sim.merge(key(s.output.itemId, s.output.getDamage()), times * s.output.count, Integer::sum);
                    take(sim, want, n);
                    return true;
                }
                sim.clear(); sim.putAll(saved);
                while (steps.size() > stepsBefore) steps.remove(steps.size() - 1);
            }
            return false;
        } finally {
            path.remove(want.itemId);
        }
    }

    /** The recipe as positions on the grid, or null when it doesn't fit (or isn't one we can read). */
    private static Step step(CraftingRecipeWrapper w, int times, int grid) {
        List<ItemStack> outs = w.getOutputs();
        if (outs == null || outs.isEmpty() || outs.get(0) == null) return null;
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (Object o : w.getInputs()) {
            List<ItemStack> alts = new ArrayList<>();
            if (o != null) for (ItemStack s : AlwaysMoreItems.getStackHelper().toItemStackList(o)) if (s != null && s.getItem() != null) alts.add(s);
            inputs.add(alts);
        }
        int width = 0, height = 0;
        if (w instanceof ShapedCraftingRecipeWrapper sh) {
            width = sh.getWidth(); height = sh.getHeight();
            if (width > grid || height > grid) return null;
        } else {
            int used = 0;
            for (List<ItemStack> a : inputs) if (!a.isEmpty()) used++;
            if (used > grid * grid) return null;
            List<List<ItemStack>> packed = new ArrayList<>(); // shapeless: one after another
            for (List<ItemStack> a : inputs) if (!a.isEmpty()) packed.add(a);
            inputs = packed;
        }
        return new Step(inputs, width, height, outs.get(0).copy(), times);
    }

    /** Not for a missing part: a recipe that uses a tool (it stays in the grid) or anything from Equivalent Exchange. */
    private static boolean usable(Step s) {
        if (fromEE(s.output.getItem())) return false;
        for (List<ItemStack> alts : s.inputs)
            for (ItemStack a : alts) {
                Item it = a.getItem();
                if (it == null || it.isDamageable() || fromEE(it)) return false;
            }
        return true;
    }

    private static final Map<Class<?>, Boolean> EE = new HashMap<>();
    private static boolean fromEE(Item it) {
        return it != null && EE.computeIfAbsent(it.getClass(), c -> {
            try {
                var src = c.getProtectionDomain().getCodeSource();
                return src != null && String.valueOf(src.getLocation()).contains("EquivalentExchange");
            } catch (Throwable t) { return false; }
        });
    }

    private static List<CraftingRecipeWrapper> recipesFor(ItemStack want) {
        List<CraftingRecipeWrapper> out = new ArrayList<>();
        try {
            RecipeRegistry reg = AlwaysMoreItems.getRecipeRegistry();
            List<RecipeCategory> cats = reg.getRecipeCategories(List.of("minecraft.crafting"));
            if (cats.isEmpty()) return out;
            ItemStack probe = new ItemStack(want.itemId, 1, Math.max(0, want.getDamage()));
            for (Object r : reg.getRecipesWithOutput(cats.get(0), probe)) {
                Object w = r;
                if (!(w instanceof CraftingRecipeWrapper)) {
                    @SuppressWarnings("unchecked") RecipeHandler<Object> h = (RecipeHandler<Object>) reg.getRecipeHandler(r.getClass());
                    w = h == null ? null : h.getRecipeWrapper(r);
                }
                if (w instanceof CraftingRecipeWrapper cw) out.add(cw);
                if (out.size() >= MAX_RECIPES) break;
            }
        } catch (Throwable ignored) {}
        return out;
    }

    // ---- the simulated inventory: (item id, damage) -> count

    private static long key(int id, int damage) { return (long) id << 32 | (damage & 0xFFFFFFFFL); }

    /** Matches a recipe's item: same id, and same damage unless the recipe takes any (-1). */
    static boolean matches(ItemStack want, int id, int damage) {
        return want.itemId == id && (want.getDamage() == -1 || want.getDamage() == damage);
    }

    private static int count(Map<Long, Integer> sim, ItemStack want) {
        int n = 0;
        for (Map.Entry<Long, Integer> e : sim.entrySet())
            if (matches(want, (int) (e.getKey() >> 32), (int) (long) e.getKey())) n += e.getValue();
        return n;
    }

    private static void take(Map<Long, Integer> sim, ItemStack want, int n) {
        for (Map.Entry<Long, Integer> e : new ArrayList<>(sim.entrySet())) {
            if (n <= 0) break;
            if (!matches(want, (int) (e.getKey() >> 32), (int) (long) e.getKey())) continue;
            int t = Math.min(n, e.getValue());
            n -= t;
            if (e.getValue() - t <= 0) sim.remove(e.getKey()); else sim.put(e.getKey(), e.getValue() - t);
        }
    }
}
