package com.alexmcclellan.eebalance.ami;

import net.glasslauncher.mods.alwaysmoreitems.api.gui.GuiItemStackGroup;
import net.glasslauncher.mods.alwaysmoreitems.api.gui.RecipeLayout;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.VanillaRecipeCategoryUid;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.transfer.RecipeTransferError;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.transfer.RecipeTransferHandler;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.transfer.RecipeTransferHandlerHelper;
import net.glasslauncher.mods.alwaysmoreitems.gui.widget.ingredients.IGuiIngredient;
import net.glasslauncher.mods.alwaysmoreitems.network.c2s.RecipeTransferPacket;
import net.glasslauncher.mods.alwaysmoreitems.util.AlwaysMoreItems;
import net.glasslauncher.mods.alwaysmoreitems.util.StackHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.modificationstation.stationapi.api.network.packet.PacketHelper;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * The "+" button for crafting recipes in your own inventory's 2x2 grid (Always More Items only does it for the
 * crafting table). The recipe page lays recipes out on a 3x3 grid; one that fits the top-left 2x2 corner, or a
 * shapeless one of up to four items, is moved onto the 2x2 grid. Anything bigger says it needs a crafting table.
 * The moving itself is Always More Items' own (the same packet, so it works on a server with it too).
 * Based on Always More Items' BasicRecipeTransferHandler (MIT).
 */
final class PlayerCraftingTransfer implements RecipeTransferHandler {
    private static final int RESULT = 0, GRID = 1, INV_FIRST = 9, INV_COUNT = 36;

    @Override public Class<? extends ScreenHandler> getContainerClass() { return PlayerScreenHandler.class; }
    @Override public String getRecipeCategoryUid() { return VanillaRecipeCategoryUid.CRAFTING; }

    @Override
    public RecipeTransferError transferRecipe(@Nonnull ScreenHandler container, @Nonnull RecipeLayout layout, @Nonnull PlayerEntity player, boolean maxTransfer, boolean doTransfer) {
        RecipeTransferHandlerHelper help = AlwaysMoreItems.getHelpers().recipeTransferHandlerHelper();
        StackHelper stacks = AlwaysMoreItems.getStackHelper();
        GuiItemStackGroup group = layout.getItemStacks();

        // where each input sits on the page's 3x3 grid (0..8), in the order Always More Items numbers them
        Map<Integer, ? extends IGuiIngredient<ItemStack>> ingredients = group.getGuiIngredients();
        SortedSet<Integer> keys = new TreeSet<>(ingredients.keySet());
        List<Integer> positions = new ArrayList<>();
        int ordinal = -1;
        for (Integer key : keys) {
            IGuiIngredient<ItemStack> ing = ingredients.get(key);
            if (!ing.isInput()) continue;
            ordinal++;
            if (ing.getAll().isEmpty()) continue;
            positions.add(ordinal);
        }
        if (positions.size() > 4) return help.createUserErrorWithTooltip("Needs a crafting table (3x3)");
        // a shaped recipe may sit anywhere on the page (a one-wide one is centred): if it's no bigger than 2x2,
        // move it to the top-left corner; a shapeless one of up to four items goes one after another
        int minX = 3, minY = 3, maxX = -1, maxY = -1;
        for (int p : positions) { minX = Math.min(minX, p % 3); maxX = Math.max(maxX, p % 3); minY = Math.min(minY, p / 3); maxY = Math.max(maxY, p / 3); }
        boolean fits = positions.isEmpty() || (maxX - minX <= 1 && maxY - minY <= 1);
        Object wrapper = layout instanceof net.glasslauncher.mods.alwaysmoreitems.gui.RecipeLayout l ? l.getRecipeWrapper() : null;
        boolean shapeless = wrapper != null && wrapper.getClass().getSimpleName().contains("Shapeless");
        if (!fits && !shapeless) return help.createUserErrorWithTooltip("Needs a crafting table (3x3)");
        Map<Integer, Integer> to2x2 = new HashMap<>();
        int next = 0;
        for (int p : positions) to2x2.put(p, fits ? (p % 3 - minX) + (p / 3 - minY) * 2 : next++);

        List<ItemStack> available = new ArrayList<>();
        int filledGrid = 0, emptyInv = 0;
        for (int i = 0; i < 4; i++) {
            Slot s = container.getSlot(GRID + i);
            if (s.hasStack()) { filledGrid++; available.add(s.getStack().copy()); }
        }
        for (int i = 0; i < INV_COUNT; i++) {
            Slot s = container.getSlot(INV_FIRST + i);
            if (s.hasStack()) available.add(s.getStack().copy());
            else emptyInv++;
        }
        if (filledGrid - positions.size() > emptyInv) return help.createUserErrorWithTooltip("Inventory is too full");

        StackHelper.MatchingItemsResult match = stacks.getMatchingItems(available, ingredients);
        if (!match.missingItems.isEmpty()) return help.createUserErrorForSlots("Missing Items", match.missingItems);

        if (doTransfer) {
            // Always More Items moves item k of the recipe into craftingSlots[k]: give it the four 2x2 slots, and
            // renumber the recipe's items by where they go on them
            Map<Integer, ItemStack> remapped = new HashMap<>();
            for (Map.Entry<Integer, ItemStack> e : match.matchingItems.entrySet()) remapped.put(to2x2.get(e.getKey()), e.getValue());
            List<Integer> craftSlots = List.of(GRID, GRID + 1, GRID + 2, GRID + 3);
            List<Integer> invSlots = new ArrayList<>();
            for (int i = 0; i < INV_COUNT; i++) invSlots.add(INV_FIRST + i);
            PacketHelper.send(new RecipeTransferPacket(remapped, craftSlots, invSlots, maxTransfer));
        }
        return null;
    }
}
