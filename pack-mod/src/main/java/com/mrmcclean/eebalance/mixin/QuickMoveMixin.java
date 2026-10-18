package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.ShiftClick;
import com.mrmcclean.eebalance.Timber;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Shift-click in every inventory screen (see ShiftClick). Beta's shift branch of onSlotClick calls quickMove and then
 * itself again while the stack is still there; a quickMove that answers without moving anything (some mods') sent that
 * round forever. Here: your stack goes into the block first; the block's stack goes through its own quickMove a bounded
 * number of times, then back into your inventory if that did nothing. ScreenHandler's own quickMove (screens that have
 * none: Iron Chests, dispensers, BuildCraft's) does the same.
 */
@Mixin(ScreenHandler.class)
public abstract class QuickMoveMixin {
    @Shadow public List slots;

    @Shadow public abstract ItemStack quickMove(int index);

    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void eebalance$shiftClick(int index, int button, boolean shift, PlayerEntity player, CallbackInfoReturnable<ItemStack> cir) {
        if (!shift || !Timber.shiftClickChests || (button != 0 && button != 1) || index < 0 || index >= slots.size()) return;
        ScreenHandler self = (ScreenHandler) (Object) this;
        if (ShiftClick.skip(self)) return;
        Slot slot = (Slot) slots.get(index);
        if (slot == null || !slot.hasStack()) return;
        ItemStack before = slot.getStack().copy();
        boolean moved;
        if (ShiftClick.mine(slot)) {
            moved = ShiftClick.intoBlock(self, index);
            if (!moved) moved = own(index, before); // nothing in the block takes it: the screen's own (between your rows)
        } else {
            moved = own(index, before);
            if (!moved) moved = ShiftClick.intoInventory(self, index);
        }
        cir.setReturnValue(moved ? before : null);
    }

    /**
     * The screen's own quickMove, repeated as Beta does while it keeps moving the stack (at most 64 times). If it
     * loses items (Equivalent Exchange's Alchemical Chest deletes the stack it moves out), everything is put back as
     * it was and false returned, so ours moves it instead.
     */
    private boolean own(int index, ItemStack before) {
        ItemStack[] snap = new ItemStack[slots.size()];
        for (int i = 0; i < snap.length; i++) { ItemStack s = ((Slot) slots.get(i)).getStack(); snap[i] = s == null ? null : s.copy(); }
        int had = total(before.itemId);
        boolean any = ownLoop(index, before);
        if (any && total(before.itemId) < had) {
            for (int i = 0; i < snap.length; i++) ((Slot) slots.get(i)).setStack(snap[i]);
            com.mrmcclean.eebalance.EEBalance.LOG.info("Shift-click: {} lost items moving them; moved by EE Balance instead", getClass().getSimpleName());
            return false;
        }
        return any;
    }

    private int total(int itemId) {
        int n = 0;
        for (Object o : slots) { ItemStack s = ((Slot) o).getStack(); if (s != null && s.itemId == itemId) n += s.count; }
        return n;
    }

    private boolean ownLoop(int index, ItemStack before) {
        boolean any = false;
        for (int i = 0; i < 64; i++) {
            Slot slot = (Slot) slots.get(index);
            ItemStack now = slot.getStack();
            if (now == null || now.itemId != before.itemId) return true;
            int count = now.count;
            ItemStack r;
            try { r = quickMove(index); } catch (Throwable t) { return any; }
            ItemStack after = ((Slot) slots.get(index)).getStack();
            boolean changed = after == null || after.itemId != before.itemId || after.count != count;
            if (!changed) return any;
            any = true;
            if (r == null) return true;
        }
        return any;
    }

    @Inject(method = "quickMove", at = @At("HEAD"), cancellable = true)
    private void eebalance$quickMove(int index, CallbackInfoReturnable<ItemStack> cir) {
        if (!Timber.shiftClickChests || index < 0 || index >= slots.size()) return;
        ScreenHandler self = (ScreenHandler) (Object) this;
        Slot slot = (Slot) slots.get(index);
        if (slot == null || !slot.hasStack() || ShiftClick.skip(self)) return;
        ItemStack before = slot.getStack().copy();
        boolean moved = ShiftClick.mine(slot) ? ShiftClick.intoBlock(self, index) : ShiftClick.intoInventory(self, index);
        cir.setReturnValue(moved ? before : null);
    }
}
