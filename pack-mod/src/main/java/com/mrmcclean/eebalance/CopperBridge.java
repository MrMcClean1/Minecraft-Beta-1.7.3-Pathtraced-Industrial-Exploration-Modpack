package com.mrmcclean.eebalance;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ShapelessRecipe;

import java.util.ArrayList;
import java.util.List;

/**
 * One copper for the pack: IndustrialCraft 2's copper ingot and It's Not Copper Tools' are swapped one for one in the
 * crafting grid (either way), so copper from either ore makes IC2's cables and machines and It's Not Copper Tools'
 * doors, pipes, tiles and blocks. Only when both mods are on.
 */
public final class CopperBridge {
    private CopperBridge() {}

    private static boolean added;

    /** IC2's copper ingot, or null. */
    public static Item ic2() {
        try { return (Item) Class.forName("net.minecraft.mod_IC2", true, CopperBridge.class.getClassLoader()).getField("itemIngotCopper").get(null); }
        catch (Throwable t) { return null; }
    }

    /** It's Not Copper Tools' copper ingot, or null. */
    public static Item nct() {
        for (Item i : Item.ITEMS) {
            if (i == null) continue;
            String k;
            try { k = i.getTranslationKey(); } catch (Throwable t) { continue; }
            if (k != null && k.contains("notcoppertools") && k.endsWith("copper_ingot")) return i;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static void addRecipes(List<?> list) {
        if (added) return;
        Item a = ic2(), b = nct();
        if (a == null || b == null) return;
        added = true;
        List<Object> recipes = (List<Object>) list;
        recipes.add(new ShapelessRecipe(new ItemStack(b), new ArrayList<>(List.of(new ItemStack(a)))));
        recipes.add(new ShapelessRecipe(new ItemStack(a), new ArrayList<>(List.of(new ItemStack(b)))));
        EEBalance.LOG.info("Pack fix: IndustrialCraft 2's and It's Not Copper Tools' copper ingots swap one for one in the crafting grid");
    }
}
