package com.alexmcclellan.eebalance.ami;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

import java.util.ArrayList;
import java.util.List;

/**
 * Ctrl-click on a crafting recipe's "+" button.
 *
 * With every ingredient at hand, Always More Items moves them onto the grid and this crafts them straight into your
 * inventory once they're there (a shift-click on the result, which crafts as many as the grid holds; with Shift too,
 * every set you have materials for). On a server the ingredients arrive a moment later, so it waits for the result
 * to show (up to 2 seconds).
 *
 * With some missing but craftable from what you carry (CraftPlanner), it makes the missing parts first, deepest
 * first, one craft a tick, then the recipe itself: each craft puts the ingredients on the grid with ordinary clicks
 * (pick up a stack, right-click one onto each grid slot, put the rest back) and shift-clicks the result, so it works
 * the same in single player and on any server.
 */
public final class AutoCraft {
    private AutoCraft() {}

    private static int ticksLeft;
    private static int syncId = -1;
    private static List<CraftPlanner.Step> plan;
    private static int planIndex;

    /** Called after a successful "+" on a crafting recipe. */
    public static void schedule(Minecraft mc) {
        ScreenHandler h = craftingHandler(mc);
        if (h == null) return;
        syncId = h.syncId;
        ticksLeft = 40;
    }

    /** Called for Ctrl + "+" when ingredients are missing: plans and starts it, or says why not in chat. */
    public static boolean craftWithParts(Minecraft mc, Object recipeWrapper) {
        ScreenHandler h = craftingHandler(mc);
        if (h == null) return false;
        List<CraftPlanner.Step> p = CraftPlanner.plan(recipeWrapper, gridSize(h), mc.player.inventory.main);
        if (p == null) { say(mc, "Can't make that from what you have."); return false; }
        plan = new ArrayList<>(p);
        planIndex = 0;
        syncId = h.syncId;
        return true;
    }

    /** How many crafts it would take (the recipe and its missing parts), or 0 when it can't be done. */
    public static int craftsNeeded(Minecraft mc, Object recipeWrapper) {
        ScreenHandler h = craftingHandler(mc);
        if (h == null || mc.player == null) return 0;
        List<CraftPlanner.Step> p = CraftPlanner.plan(recipeWrapper, gridSize(h), mc.player.inventory.main);
        return p == null ? 0 : p.size();
    }

    /** Every client tick. */
    public static void tick(Minecraft mc) {
        if (plan != null) { runPlanStep(mc); return; }
        if (ticksLeft <= 0) return;
        ticksLeft--;
        ScreenHandler h = craftingHandler(mc);
        if (mc.player == null || h == null || h.syncId != syncId) { ticksLeft = 0; return; }
        Slot result = h.getSlot(0);
        if (result == null || !result.hasStack()) return; // not arrived yet
        mc.interactionManager.clickSlot(h.syncId, 0, 0, true, mc.player);
        ticksLeft = 0;
    }

    private static void runPlanStep(Minecraft mc) {
        ScreenHandler h = craftingHandler(mc);
        if (mc.player == null || h == null || h.syncId != syncId) { plan = null; return; }
        CraftPlanner.Step s = plan.get(planIndex);
        String why = craft(mc, h, s);
        if (why != null) {
            clearGrid(mc, h);
            say(mc, "Stopped crafting " + name(s.output) + ": " + why);
            plan = null;
            return;
        }
        if (++planIndex >= plan.size()) {
            if (plan.size() > 1) say(mc, "Crafted " + name(s.output) + " (and " + (plan.size() - 1) + " part" + (plan.size() > 2 ? "s" : "") + " first)");
            plan = null;
        }
    }

    /** One craft, done with ordinary clicks. Returns null, or what went wrong. */
    private static String craft(Minecraft mc, ScreenHandler h, CraftPlanner.Step s) {
        int grid = gridSize(h), first = 1, invFirst = invFirst(h);
        clearGrid(mc, h);
        if (mc.player.inventory.getCursorStack() != null) return "something is held on the cursor";
        for (int k = 0; k < s.inputs.size(); k++) {
            List<ItemStack> alts = s.inputs.get(k);
            if (alts.isEmpty()) continue;
            int target = first + s.gridIndex(k, grid), remaining = s.times;
            while (remaining > 0) {
                int from = find(h, invFirst, alts);
                if (from < 0) return "ran out of " + name(alts.get(0));
                click(mc, h, from, 0);                             // pick up the stack
                ItemStack held = mc.player.inventory.getCursorStack();
                int put = held == null ? 0 : Math.min(held.count, remaining);
                for (int i = 0; i < put; i++) click(mc, h, target, 1); // one at a time onto the grid slot
                remaining -= put;
                if (mc.player.inventory.getCursorStack() != null) click(mc, h, from, 0); // the rest back
                if (put == 0) return "couldn't pick up " + name(alts.get(0));
            }
        }
        Slot result = h.getSlot(0);
        if (result == null || !result.hasStack()) return "the grid didn't make " + name(s.output);
        mc.interactionManager.clickSlot(h.syncId, 0, 0, true, mc.player); // shift-click: every set on the grid
        return null;
    }

    private static int find(ScreenHandler h, int invFirst, List<ItemStack> alts) {
        for (int i = invFirst; i < invFirst + 36; i++) {
            ItemStack st = h.getSlot(i).getStack();
            if (st == null) continue;
            for (ItemStack a : alts) if (CraftPlanner.matches(a, st.itemId, st.getDamage())) return i;
        }
        return -1;
    }

    private static void clearGrid(Minecraft mc, ScreenHandler h) {
        int n = gridSize(h) * gridSize(h);
        for (int i = 1; i <= n; i++) if (h.getSlot(i).hasStack()) mc.interactionManager.clickSlot(h.syncId, i, 0, true, mc.player);
    }

    private static void click(Minecraft mc, ScreenHandler h, int slot, int button) {
        mc.interactionManager.clickSlot(h.syncId, slot, button, false, mc.player);
    }

    private static ScreenHandler craftingHandler(Minecraft mc) {
        if (!(mc.currentScreen instanceof HandledScreen hs)) return null;
        ScreenHandler h = hs.handler;
        return h instanceof PlayerScreenHandler || h instanceof CraftingScreenHandler ? h : null;
    }

    private static int gridSize(ScreenHandler h) { return h instanceof CraftingScreenHandler ? 3 : 2; }
    private static int invFirst(ScreenHandler h) { return h instanceof CraftingScreenHandler ? 10 : 9; }

    private static String name(ItemStack s) {
        try {
            String n = net.minecraft.client.resource.language.TranslationStorage.getInstance().get(s.getItem().getTranslationKey(s) + ".name");
            if (n != null && !n.isEmpty() && !n.endsWith(".name")) return n;
        } catch (Throwable ignored) {}
        return "item " + s.itemId;
    }

    private static void say(Minecraft mc, String text) {
        if (mc.inGameHud != null) mc.inGameHud.addChatMessage(text);
    }
}
