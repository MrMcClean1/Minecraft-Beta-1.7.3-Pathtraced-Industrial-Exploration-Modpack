package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.InventoryDragSplit;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.screen.slot.Slot;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Replaces InventoryTweaks 2.6.2's live-reclick left-drag with a zero-packet deferred drag.
 *
 * InventoryTweaks 2.6.2 undoes and re-clicks every hovered slot one item at a time on every newly entered slot
 * (up to ~550 ClickSlotC2SPacket bursts for dragging 64 items across 9 slots). Running at priority 900 (before
 * InventoryTweaks' default 1000), this mixin tracks hovered slots locally during a left-click drag, renders slot
 * highlights + preview split counts, and commits the final distribution once on mouse release using minimal vanilla
 * Beta 1.7.3 clicks. Single clicks, swaps, Shift-clicks, right-click drag, and double-click pickup pass through.
 */
@Mixin(value = HandledScreen.class, priority = 900)
public abstract class InventoryDragPerfMixin extends Screen {
    @Shadow public ScreenHandler handler;
    @Shadow protected abstract Slot getSlotAt(int x, int y);

    @Unique private static boolean eebalance$cfgChecked;
    @Unique private static boolean eebalance$invTweaksLoaded;
    @Unique private static Field eebalance$rootCfgField;
    @Unique private static Field eebalance$modernCfgField;
    @Unique private static Field eebalance$enableLeftDragField;
    @Unique private static Field eebalance$enableDragGraphicsField;

    @Unique private boolean eebalance$dragging;
    @Unique private final List<Slot> eebalance$dragSlots = new ArrayList<>();
    @Unique private ItemStack eebalance$dragStartStack;
    @Unique private int eebalance$dragSyncId;
    @Unique private long eebalance$lastPickupTick = Long.MIN_VALUE;

    @Unique
    private static void eebalance$initConfig() {
        if (eebalance$cfgChecked) return;
        eebalance$cfgChecked = true;
        eebalance$invTweaksLoaded = FabricLoader.getInstance().isModLoaded("inventorytweaks");
        if (!eebalance$invTweaksLoaded) return;
        try {
            Class<?> cfgClass = Class.forName("com.github.telvarost.inventorytweaks.Config");
            eebalance$rootCfgField = cfgClass.getField("INVENTORY_TWEAKS_CONFIG");
            Object cfg = eebalance$rootCfgField.get(null);
            if (cfg != null) {
                eebalance$modernCfgField = cfg.getClass().getField("MODERN_MINECRAFT_CONFIG");
                Object modern = eebalance$modernCfgField.get(cfg);
                if (modern != null) {
                    eebalance$enableLeftDragField = modern.getClass().getField("EnableLeftClickDrag");
                    eebalance$enableDragGraphicsField = modern.getClass().getField("EnableDragGraphics");
                }
            }
        } catch (Throwable ignored) {}
    }

    @Unique
    private static boolean eebalance$readModernFlag(Field flagField, boolean fallback) {
        eebalance$initConfig();
        if (!eebalance$invTweaksLoaded) return false;
        if (eebalance$rootCfgField != null && eebalance$modernCfgField != null && flagField != null) {
            try {
                Object cfg = eebalance$rootCfgField.get(null);
                Object modern = cfg != null ? eebalance$modernCfgField.get(cfg) : null;
                Object val = modern != null ? flagField.get(modern) : null;
                if (val instanceof Boolean b) return b;
            } catch (Throwable ignored) {}
        }
        return fallback;
    }

    @Unique
    private static boolean eebalance$isLeftDragEnabled() {
        eebalance$initConfig();
        return eebalance$readModernFlag(eebalance$enableLeftDragField, true);
    }

    @Unique
    private static boolean eebalance$isDragGraphicsEnabled() {
        eebalance$initConfig();
        return eebalance$readModernFlag(eebalance$enableDragGraphicsField, true);
    }

    @Unique
    private static boolean eebalance$canStack(ItemStack a, ItemStack b) {
        if (a == null || b == null) return false;
        if (a.itemId != b.itemId) return false;
        return !a.hasSubtypes() || a.getDamage() == b.getDamage();
    }

    @Unique
    private static int eebalance$slotRemainingCapacity(Slot slot, ItemStack cursor) {
        if (slot == null || cursor == null) return 0;
        if (slot instanceof CraftingResultSlot || !slot.canInsert(cursor)) return 0;
        int maxCount = Math.min(cursor.getMaxCount(), slot.getMaxItemCount());
        if (maxCount <= 0) return 0;
        ItemStack existing = slot.getStack();
        if (existing == null) return maxCount;
        if (!eebalance$canStack(cursor, existing)) return 0;
        return Math.max(0, maxCount - existing.count);
    }

    @Unique
    private void eebalance$resetDrag() {
        eebalance$dragging = false;
        eebalance$dragSlots.clear();
        eebalance$dragStartStack = null;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void eebalance$onMouseClicked(int mouseX, int mouseY, int button, CallbackInfo ci) {
        if (!eebalance$isLeftDragEnabled() || this.minecraft == null || this.minecraft.player == null) return;

        // Right-click while left-dragging cancels cleanly with 0 packets sent.
        if (eebalance$dragging && button == 1) {
            eebalance$resetDrag();
            super.mouseClicked(mouseX, mouseY, button);
            ci.cancel();
            return;
        }

        if (button != 0) return;

        Slot slot = this.getSlotAt(mouseX, mouseY);
        ItemStack cursor = this.minecraft.player.inventory.getCursorStack();

        // Track empty-cursor pickup time so InventoryTweaks' double-click pickup still works.
        if (cursor == null) {
            if (slot != null && slot.hasStack() && this.minecraft.world != null) {
                eebalance$lastPickupTick = this.minecraft.world.getTime();
            }
            return;
        }

        boolean shift = Keyboard.isKeyDown(42) || Keyboard.isKeyDown(54);
        if (shift || cursor.count <= 1 || slot == null) return;

        // Preserve InventoryTweaks' double-click gather on an empty slot within 5 ticks of pickup.
        if (!slot.hasStack() && this.minecraft.world != null
                && this.minecraft.world.getTime() - eebalance$lastPickupTick < 5L) {
            return;
        }

        if (eebalance$slotRemainingCapacity(slot, cursor) <= 0) return;

        eebalance$dragging = true;
        eebalance$dragSlots.clear();
        eebalance$dragSlots.add(slot);
        eebalance$dragStartStack = cursor.copy();
        eebalance$dragSyncId = this.handler.syncId;
        super.mouseClicked(mouseX, mouseY, button);
        ci.cancel();
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void eebalance$onMouseReleased(int mouseX, int mouseY, int button, CallbackInfo ci) {
        if (!eebalance$dragging) return;

        if (this.minecraft == null || this.minecraft.player == null || this.handler == null
                || this.handler.syncId != eebalance$dragSyncId) {
            eebalance$resetDrag();
            return;
        }

        ItemStack cursor = this.minecraft.player.inventory.getCursorStack();
        if (cursor == null || eebalance$dragStartStack == null || !eebalance$canStack(cursor, eebalance$dragStartStack)) {
            eebalance$resetDrag();
            return;
        }

        if (button == -1 && Mouse.isButtonDown(0)) {
            Slot hovered = this.getSlotAt(mouseX, mouseY);
            if (hovered != null
                    && !eebalance$dragSlots.contains(hovered)
                    && eebalance$dragSlots.size() < cursor.count
                    && eebalance$slotRemainingCapacity(hovered, cursor) > 0) {
                eebalance$dragSlots.add(hovered);
            }
            ci.cancel();
            return;
        }

        eebalance$commitDrag();
        eebalance$resetDrag();
        super.mouseReleased(mouseX, mouseY, button);
        ci.cancel();
    }

    @Unique
    private void eebalance$commitDrag() {
        if (eebalance$dragSlots.isEmpty()) return;
        ItemStack cursor = this.minecraft.player.inventory.getCursorStack();
        if (cursor == null || cursor.count <= 0) return;

        int syncId = this.handler.syncId;
        if (eebalance$dragSlots.size() == 1) {
            Slot s = eebalance$dragSlots.get(0);
            this.minecraft.interactionManager.clickSlot(syncId, s.id, 0, false, this.minecraft.player);
            return;
        }

        int n = eebalance$dragSlots.size();
        int[] caps = new int[n];
        for (int i = 0; i < n; i++) {
            caps[i] = eebalance$slotRemainingCapacity(eebalance$dragSlots.get(i), cursor);
        }
        int[] alloc = InventoryDragSplit.planEvenSplit(cursor.count, caps);

        for (int i = 0; i < n; i++) {
            int want = alloc[i];
            if (want <= 0) continue;
            ItemStack cur = this.minecraft.player.inventory.getCursorStack();
            if (cur == null || cur.count <= 0) break;
            Slot s = eebalance$dragSlots.get(i);
            int capNow = eebalance$slotRemainingCapacity(s, cur);
            want = Math.min(want, Math.min(capNow, cur.count));
            if (want <= 0) continue;

            boolean empty = !s.hasStack();
            boolean vanillaSlot = s.getClass() == Slot.class;
            int maxSlot = Math.min(cur.getMaxCount(), s.getMaxItemCount());
            int plan = InventoryDragSplit.planSlotClicks(cur.count, want, empty, vanillaSlot, maxSlot);
            int mode = InventoryDragSplit.modeOf(plan);
            int count = InventoryDragSplit.countOf(plan);

            if (mode == InventoryDragSplit.MODE_LEFT_ALL) {
                this.minecraft.interactionManager.clickSlot(syncId, s.id, 0, false, this.minecraft.player);
            } else if (mode == InventoryDragSplit.MODE_LEFT_HALF_PLUS_RIGHT) {
                this.minecraft.interactionManager.clickSlot(syncId, s.id, 0, false, this.minecraft.player);
                this.minecraft.interactionManager.clickSlot(syncId, s.id, 1, false, this.minecraft.player);
                for (int r = 0; r < count; r++) {
                    this.minecraft.interactionManager.clickSlot(syncId, s.id, 1, false, this.minecraft.player);
                }
            } else if (mode == InventoryDragSplit.MODE_RIGHT_ONLY) {
                for (int r = 0; r < count; r++) {
                    this.minecraft.interactionManager.clickSlot(syncId, s.id, 1, false, this.minecraft.player);
                }
            }
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawForeground()V"))
    private void eebalance$renderDragHighlights(int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!eebalance$dragging || eebalance$dragSlots.isEmpty() || !eebalance$isDragGraphicsEnabled()) return;
        for (int i = 0; i < eebalance$dragSlots.size(); i++) {
            Slot s = eebalance$dragSlots.get(i);
            this.fillGradient(s.x, s.y, s.x + 16, s.y + 16, 0x40FFFFFF, 0x40FFFFFF);
        }
        if (eebalance$dragSlots.size() > 1 && this.minecraft != null && this.minecraft.player != null) {
            ItemStack cursor = this.minecraft.player.inventory.getCursorStack();
            if (cursor != null && cursor.count > 0) {
                int n = eebalance$dragSlots.size();
                int[] caps = new int[n];
                for (int i = 0; i < n; i++) {
                    caps[i] = eebalance$slotRemainingCapacity(eebalance$dragSlots.get(i), cursor);
                }
                int[] alloc = InventoryDragSplit.planEvenSplit(cursor.count, caps);
                for (int i = 0; i < n; i++) {
                    if (alloc[i] <= 0) continue;
                    Slot s = eebalance$dragSlots.get(i);
                    String label = "+" + alloc[i];
                    int tx = s.x + 17 - this.textRenderer.getWidth(label);
                    int ty = s.y + 9;
                    this.textRenderer.drawWithShadow(label, tx, ty, 0xFFFF55);
                }
            }
        }
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void eebalance$onRemoved(CallbackInfo ci) {
        eebalance$resetDrag();
    }
}
