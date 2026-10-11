package com.alexmcclellan.eebalance.ami;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

/**
 * Ctrl-click on a crafting recipe's "+" button: once Always More Items has moved the ingredients onto the grid,
 * crafts them straight into your inventory (a shift-click on the result, which crafts as many as the grid holds).
 * With Shift too, that's every set you have materials for. On a server the ingredients arrive a moment later, so
 * this waits for the result to show (up to 2 seconds) before clicking.
 */
public final class AutoCraft {
    private AutoCraft() {}

    private static int ticksLeft;
    private static int syncId = -1;

    /** Called after a successful "+" on a crafting recipe. */
    public static void schedule(Minecraft mc) {
        if (!(mc.currentScreen instanceof HandledScreen hs)) return;
        ScreenHandler h = hs.handler;
        if (!(h instanceof PlayerScreenHandler) && !(h instanceof CraftingScreenHandler)) return;
        syncId = h.syncId;
        ticksLeft = 40;
    }

    /** Every client tick. */
    public static void tick(Minecraft mc) {
        if (ticksLeft <= 0) return;
        ticksLeft--;
        if (mc.player == null || !(mc.currentScreen instanceof HandledScreen hs)) { ticksLeft = 0; return; }
        ScreenHandler h = hs.handler;
        if (h == null || h.syncId != syncId) { ticksLeft = 0; return; }
        Slot result = h.getSlot(0);
        if (result == null || !result.hasStack()) return; // not arrived yet
        mc.interactionManager.clickSlot(h.syncId, 0, 0, true, mc.player);
        ticksLeft = 0;
    }
}
