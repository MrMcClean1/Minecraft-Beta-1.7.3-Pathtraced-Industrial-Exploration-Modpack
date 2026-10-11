package com.alexmcclellan.eebalance.ami;

import net.glasslauncher.mods.alwaysmoreitems.api.recipe.BlankRecipeWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.List;

/**
 * One input, one output, an optional line of text: a recipe for one of the pack's machines that the recipe viewer
 * can't read on its own (they keep their recipes in their own lists, not in the crafting or furnace ones).
 * Each machine has its own subclass, because the viewer picks a recipe's page by its class.
 */
public abstract class MachineRecipe extends BlankRecipeWrapper {
    final ItemStack input, output;
    final String note;
    /** What the machine burns (the Aether's), shown in its fuel slot; null for IndustrialCraft's (electric). */
    ItemStack fuel;

    MachineRecipe(ItemStack input, ItemStack output, String note) {
        this.input = input;
        this.output = output;
        this.note = note;
    }

    @Override public List<ItemStack> getInputs() { return Collections.singletonList(input); }
    @Override public List<ItemStack> getOutputs() { return Collections.singletonList(output); }

    @Override
    public void drawInfo(@Nonnull Minecraft minecraft, int recipeWidth, int recipeHeight, int mouseX, int mouseY) {
        if (note != null) minecraft.textRenderer.draw(note, 48, recipeHeight - 9, 0x404040); // under the output slot
    }

    public static final class Macerator extends MachineRecipe { Macerator(ItemStack i, ItemStack o) { super(i, o, null); } }
    public static final class Extractor extends MachineRecipe { Extractor(ItemStack i, ItemStack o) { super(i, o, null); } }
    public static final class Compressor extends MachineRecipe { Compressor(ItemStack i, ItemStack o) { super(i, o, null); } }
    public static final class Enchanter extends MachineRecipe { Enchanter(ItemStack i, ItemStack o, String n) { super(i, o, n); } }
    public static final class Freezer extends MachineRecipe { Freezer(ItemStack i, ItemStack o, String n) { super(i, o, n); } }
}
