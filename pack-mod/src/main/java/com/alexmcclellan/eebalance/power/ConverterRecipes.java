package com.alexmcclellan.eebalance.power;

import com.alexmcclellan.eebalance.EEBalance;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ShapedRecipe;
import net.modificationstation.stationapi.api.registry.ItemRegistry;
import net.modificationstation.stationapi.api.util.Identifier;

import java.util.List;

/**
 * The converters' recipes: an IC2 machine casing and two circuits, iron, and a BuildCraft gear (iron for EU to MJ,
 * gold for MJ to EU). Added once everything is loaded, and only with IndustrialCraft 2 (single player: no IC2 on a
 * server, and nothing there to convert).
 *   I G I
 *   C M C
 *   I G I
 */
public final class ConverterRecipes {
    private ConverterRecipes() {}

    private static boolean added;

    @SuppressWarnings("unchecked")
    public static void add(List<?> recipes) {
        if (added || PowerListener.euToMj == null) return;
        added = true;
        try {
            Class<?> ic2 = Class.forName("net.minecraft.mod_IC2", true, ConverterRecipes.class.getClassLoader());
            Block machine = (Block) ic2.getField("blockMachine").get(null);
            Item circuit = (Item) ic2.getField("itemPartCircuit").get(null);
            Item iron = Item.IRON_INGOT;
            Item ironGear = ItemRegistry.INSTANCE.get(Identifier.of("buildcraft:iron_gear"));
            Item goldGear = ItemRegistry.INSTANCE.get(Identifier.of("buildcraft:golden_gear"));
            if (machine == null || circuit == null || ironGear == null || goldGear == null) return;
            ((List<Object>) recipes).add(recipe(PowerListener.euToMj, iron, ironGear, circuit, machine));
            ((List<Object>) recipes).add(recipe(PowerListener.mjToEu, iron, goldGear, circuit, machine));
            EEBalance.LOG.info("Power converters: recipes added (EU to MJ, MJ to EU)");
        } catch (ClassNotFoundException e) {
            EEBalance.LOG.info("Power converters: IndustrialCraft 2 isn't installed, no recipes");
        } catch (Throwable t) {
            EEBalance.LOG.warn("Power converters: couldn't add the recipes: {}", t.toString());
        }
    }

    private static ShapedRecipe recipe(Block out, Item iron, Item gear, Item circuit, Block machine) {
        ItemStack i = new ItemStack(iron), g = new ItemStack(gear), c = new ItemStack(circuit), m = new ItemStack(machine, 1, 0);
        return new ShapedRecipe(3, 3, new ItemStack[]{i, g, i, c, m, c, i, g, i}, new ItemStack(out));
    }
}
