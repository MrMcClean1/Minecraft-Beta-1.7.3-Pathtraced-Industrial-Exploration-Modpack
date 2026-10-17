package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Timber;
import net.minecraft.entity.player.PlayerInventory;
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
 * Shift-click into modded chests and backpacks. Beta's own chest moves a shift-clicked stack across (its screen
 * overrides quickMove); a modded chest that doesn't gets ScreenHandler's, which moves nothing. For those, when the
 * screen is chest-like (9 or more plain slots of its own, then your inventory's), the stack goes across the same way:
 * into the chest from the start, or back into your inventory from the hotbar end. Machines (fewer slots, or slots of
 * their own kinds, like a furnace's output) are left as they are. Runs on the server too, which decides in multiplayer.
 */
@Mixin(ScreenHandler.class)
public abstract class QuickMoveMixin {
    @Shadow public List slots;

    @Shadow protected abstract void insertItem(ItemStack stack, int startIndex, int endIndex, boolean fromLast);

    @Inject(method = "quickMove", at = @At("HEAD"), cancellable = true)
    private void eebalance$quickMove(int index, CallbackInfoReturnable<ItemStack> cir) {
        if (!Timber.shiftClickChests || index < 0 || index >= slots.size()) return;
        int size = slots.size(), firstPlayer = -1;
        for (int i = 0; i < size; i++) {
            Slot s = (Slot) slots.get(i);
            boolean mine = ((SlotAccessor) s).eebalance$inventory() instanceof PlayerInventory;
            if (mine && firstPlayer < 0) firstPlayer = i;
            if (!mine && firstPlayer >= 0) return;          // the chest's slots and yours aren't two plain runs
            if (!mine && s.getClass() != Slot.class) return; // slots of their own kind: a machine
        }
        if (firstPlayer < 9 || size - firstPlayer != 36) return; // (a screen with your armour slots too is left alone)
        Slot slot = (Slot) slots.get(index);
        if (slot == null || !slot.hasStack()) return;
        ItemStack stack = slot.getStack();
        ItemStack before = stack.copy();
        if (index < firstPlayer) insertItem(stack, firstPlayer, size, true);
        else insertItem(stack, 0, firstPlayer, false);
        if (stack.count == 0) slot.setStack(null);
        else slot.markDirty();
        cir.setReturnValue(before);
    }
}
