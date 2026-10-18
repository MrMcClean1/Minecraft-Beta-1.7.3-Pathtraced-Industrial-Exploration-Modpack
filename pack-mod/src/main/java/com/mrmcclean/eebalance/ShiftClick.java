package com.mrmcclean.eebalance;

import com.mrmcclean.eebalance.mixin.FurnaceFuelInvoker;
import com.mrmcclean.eebalance.mixin.SlotAccessor;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.SmeltingRecipeManager;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

import java.util.ArrayList;
import java.util.List;

/**
 * Shift-click for every inventory screen in the pack (ShiftClickMixin, QuickMoveMixin). Beta only moves a stack across
 * in its own chest; its furnace and most modded machines just move it between your inventory's rows, and many modded
 * chests (Iron Chests) and machines move nothing. Here, from your inventory: into the block's own slots, the ones that
 * take it (a furnace's or machine's: something that smelts into the first, fuel into the second). From the block: its
 * own shift-click first (machines know their outputs), then back into your inventory if that did nothing.
 * Runs on the server too, which decides in multiplayer.
 */
public final class ShiftClick {
    private ShiftClick() {}

    private static FurnaceBlockEntity fuelTable;

    static boolean isFuel(ItemStack s) {
        try {
            if (fuelTable == null) fuelTable = new FurnaceBlockEntity();
            return ((FurnaceFuelInvoker) fuelTable).eebalance$fuelTime(s) > 0;
        } catch (Throwable t) { return false; }
    }

    static boolean smelts(ItemStack s) {
        try { return SmeltingRecipeManager.getInstance().craft(s.itemId) != null; } catch (Throwable t) { return false; }
    }

    public static boolean mine(Slot s) { return s != null && ((SlotAccessor) s).eebalance$inventory() instanceof PlayerInventory; }

    /** Screens left to Beta: your own inventory and the crafting table (a stack there goes between your rows). */
    public static boolean skip(ScreenHandler h) { return h instanceof PlayerScreenHandler || h instanceof CraftingScreenHandler; }

    /** Your stack in slot index into the block's slots. True if any of it moved. */
    public static boolean intoBlock(ScreenHandler h, int index) {
        List<?> slots = h.slots;
        Slot from = (Slot) slots.get(index);
        ItemStack stack = from.getStack();
        if (stack == null) return false;
        List<Slot> to = new ArrayList<>();
        for (Object o : slots) { Slot s = (Slot) o; if (!mine(s) && accepts(s, stack)) to.add(s); }
        if (to.isEmpty()) return false;
        int before = stack.count;
        // onto stacks of the same thing first
        if (stack.isStackable())
            for (Slot s : to) {
                ItemStack in = s.getStack();
                if (in == null || !in.isItemEqual(stack) || !ItemStack.areEqual(withCount(in, 1), withCount(stack, 1))) continue;
                int room = Math.min(in.getMaxCount(), s.getMaxItemCount()) - in.count;
                if (room <= 0) continue;
                int n = Math.min(room, stack.count);
                in.count += n; stack.count -= n; s.markDirty();
                if (stack.count == 0) break;
            }
        if (stack.count > 0) {
            List<Slot> empty = new ArrayList<>();
            for (Slot s : to) if (s.getStack() == null) empty.add(s);
            if (!empty.isEmpty()) {
                boolean chest = to.size() >= 9;
                if (chest) {
                    for (Slot s : empty) { if (stack.count == 0) break; put(s, stack); }
                } else {
                    // a machine: one slot. Fuel that doesn't smelt into the second (Beta's furnace, the Freezer, the
                    // Dark Matter furnace, IC2's generator); anything else into the first
                    Slot pick = empty.get(0);
                    if (to.size() >= 2 && isFuel(stack) && !smelts(stack) && to.get(1).getStack() == null) pick = to.get(1);
                    else if (to.get(0).getStack() != null) pick = null; // the first slot holds something else: leave it be
                    if (pick != null) put(pick, stack);
                }
            }
        }
        if (stack.count == before) return false;
        if (stack.count <= 0) from.setStack(null); else from.markDirty();
        return true;
    }

    /** The block's stack in slot index back into your inventory, hotbar first. True if any of it moved. */
    public static boolean intoInventory(ScreenHandler h, int index) {
        List<?> slots = h.slots;
        Slot from = (Slot) slots.get(index);
        ItemStack stack = from.getStack();
        if (stack == null) return false;
        boolean special = from.getClass() != Slot.class; // an output: take all of it or none (crafting results use up their inputs)
        List<Slot> mineSlots = new ArrayList<>();
        for (int i = slots.size() - 1; i >= 0; i--) { Slot s = (Slot) slots.get(i); if (mine(s)) mineSlots.add(s); }
        if (special) {
            int room = 0;
            for (Slot s : mineSlots) {
                ItemStack in = s.getStack();
                if (in == null) room += stack.getMaxCount();
                else if (stack.isStackable() && in.isItemEqual(stack) && ItemStack.areEqual(withCount(in, 1), withCount(stack, 1))) room += in.getMaxCount() - in.count;
            }
            if (room < stack.count) return false;
        }
        ItemStack taken = stack.copy();
        int before = stack.count;
        if (stack.isStackable())
            for (Slot s : mineSlots) {
                ItemStack in = s.getStack();
                if (in == null || !in.isItemEqual(stack) || !ItemStack.areEqual(withCount(in, 1), withCount(stack, 1))) continue;
                int n = Math.min(in.getMaxCount() - in.count, stack.count);
                if (n <= 0) continue;
                in.count += n; stack.count -= n; s.markDirty();
                if (stack.count == 0) break;
            }
        for (Slot s : mineSlots) { if (stack.count == 0) break; if (s.getStack() == null) put(s, stack); }
        if (stack.count == before) return false;
        if (stack.count <= 0) from.setStack(null); else from.markDirty();
        if (special) { taken.count = before - Math.max(0, stack.count); from.onTakeItem(taken); }
        return true;
    }

    private static boolean accepts(Slot s, ItemStack st) {
        try { return s.canInsert(st) && s.getMaxItemCount() > 0; } catch (Throwable t) { return false; }
    }

    private static void put(Slot s, ItemStack stack) {
        int n = Math.min(stack.count, Math.min(stack.getMaxCount(), s.getMaxItemCount()));
        if (n <= 0) return;
        ItemStack part = stack.copy();
        part.count = n;
        stack.count -= n;
        s.setStack(part);
    }

    private static ItemStack withCount(ItemStack s, int n) { ItemStack c = s.copy(); c.count = n; return c; }
}
