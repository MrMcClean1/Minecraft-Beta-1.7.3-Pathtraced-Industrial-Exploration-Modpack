package com.mrmcclean.eebalance;

/**
 * Pure planner for deferred left-click drag splitting and minimal vanilla-protocol click encoding.
 *
 * InventoryTweaks 2.6.2 sends up to O(N * 64) ClickSlotC2SPacket bursts while dragging a stack across N slots
 * (picking up every previous slot and re-clicking 1 item at a time on every newly hovered slot).
 * Deferring the commit until mouse release sends 0 packets during the drag and encodes each target slot with the
 * minimum number of vanilla Beta 1.7.3 clicks (left-click all, left+right half+remainder, or right-click 1).
 */
public final class InventoryDragSplit {
    private InventoryDragSplit() {}

    public static final int MODE_NONE = 0;
    public static final int MODE_LEFT_ALL = 1;
    public static final int MODE_LEFT_HALF_PLUS_RIGHT = 2;
    public static final int MODE_RIGHT_ONLY = 3;

    /**
     * Computes an even split of totalItems across slots with the given remaining capacities.
     * Capped slots fill to their capacity and leftover items are redistributed evenly across remaining slots.
     */
    public static int[] planEvenSplit(int totalItems, int[] capacities) {
        int n = capacities == null ? 0 : capacities.length;
        int[] alloc = new int[n];
        if (n == 0 || totalItems <= 0) return alloc;

        int[] remCap = new int[n];
        int active = 0;
        for (int i = 0; i < n; i++) {
            int c = Math.max(0, capacities[i]);
            remCap[i] = c;
            if (c > 0) active++;
        }

        int remaining = totalItems;
        while (remaining > 0 && active > 0) {
            int share = remaining / active;
            if (share <= 0) break;
            boolean cappedAny = false;
            for (int i = 0; i < n; i++) {
                if (remCap[i] > 0 && remCap[i] < share) {
                    int add = remCap[i];
                    alloc[i] += add;
                    remaining -= add;
                    remCap[i] = 0;
                    active--;
                    cappedAny = true;
                }
            }
            if (!cappedAny) {
                for (int i = 0; i < n; i++) {
                    if (remCap[i] > 0) {
                        alloc[i] += share;
                        remaining -= share;
                        remCap[i] -= share;
                        if (remCap[i] == 0) active--;
                    }
                }
                break;
            }
        }
        return alloc;
    }

    /**
     * Plans the minimal vanilla Beta 1.7.3 click sequence to deposit {@code want} items from a cursor stack of
     * {@code cursorCount} items into one slot.
     *
     * Returns {@code (mode << 16) | extraRightClicks}:
     * - MODE_NONE: 0 clicks
     * - MODE_LEFT_ALL: 1 left-click (places entire cursor stack)
     * - MODE_LEFT_HALF_PLUS_RIGHT: 1 left-click (places cursorCount), 1 right-click (picks up ceil(cursorCount/2),
     *   leaving floor(cursorCount/2)), then {@code extraRightClicks} right-clicks (total = 2 + extraRightClicks < want)
     * - MODE_RIGHT_ONLY: {@code extraRightClicks} (= want) right-clicks
     */
    public static int planSlotClicks(int cursorCount, int want, boolean slotEmpty, boolean vanillaSlot, int slotMaxCount) {
        int clampedWant = Math.min(want, cursorCount);
        if (clampedWant <= 0 || cursorCount <= 0) return MODE_NONE << 16;
        if (clampedWant == cursorCount && cursorCount <= slotMaxCount) {
            return MODE_LEFT_ALL << 16;
        }
        if (slotEmpty && vanillaSlot && cursorCount <= slotMaxCount && cursorCount >= 6) {
            int halfLeft = cursorCount / 2;
            if (clampedWant >= halfLeft) {
                int extra = clampedWant - halfLeft;
                if (2 + extra < clampedWant) {
                    return (MODE_LEFT_HALF_PLUS_RIGHT << 16) | (extra & 0xFFFF);
                }
            }
        }
        return (MODE_RIGHT_ONLY << 16) | (clampedWant & 0xFFFF);
    }

    public static int modeOf(int encoded) {
        return encoded >>> 16;
    }

    public static int countOf(int encoded) {
        return encoded & 0xFFFF;
    }
}
