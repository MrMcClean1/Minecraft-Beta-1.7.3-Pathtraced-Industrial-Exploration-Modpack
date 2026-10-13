package com.alexmcclellan.packtest;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.CraftingRecipeManager;

import java.util.List;

import static com.alexmcclellan.packtest.PackTest.check;
import static com.alexmcclellan.packtest.PackTest.name;

/** Tam's Backpacks: the three backpacks exist, have names, don't stack, and can be crafted. */
final class Backpacks {
    private Backpacks() {}

    static void run(Minecraft mc) {
        List<Integer> items = PackTest.itemsFrom("tams-backpacks");
        PackTest.check(items.size() >= 3, "Tam's Backpacks' items are registered (" + items.size() + ")");
        for (int id : items) {
            Item it = Item.ITEMS[id];
            String n = name(id, 0);
            PackTest.check(it.getMaxCount() == 1, n + " doesn't stack (a backpack holds items)");
            boolean craftable = false;
            for (Object r : CraftingRecipeManager.getInstance().getRecipes()) {
                ItemStack out = ((CraftingRecipe) r).getOutput();
                if (out != null && out.itemId == id) { craftable = true; break; }
            }
            PackTest.check(craftable, n + " has a crafting recipe");
        }
    }
}
