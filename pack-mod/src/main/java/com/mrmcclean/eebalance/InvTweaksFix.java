package com.mrmcclean.eebalance;

import com.mrmcclean.eebalance.mixin.SlotAccessor;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pack fix for Inventory Tweaks 1.31 (the classic sorting mod). It takes the last 36 slots of a screen to be your
 * inventory and the ones before them to be the chest. In this pack the Accessory API (the Aether's accessories) and
 * Tam's Backpacks add their own slots after yours, so sorting moved the wrong slots and did nothing, and Iron Chest's
 * chests weren't recognised as chests at all. Here the sections are found by what each slot holds: your 36 slots
 * (hotbar and the three rows), and the slots of the screen's own storage. A modded container whose storage is whole
 * rows of 9 counts as a chest; machines (odd slot counts) are left alone.
 * The pack's copy of Inventory Tweaks calls in here (pack-mod/tools/PatchInvTweaks.java); the arguments are plain
 * Objects so the calls survive Apron renaming the old mod's classes.
 */
public final class InvTweaksFix {
    private InvTweaksFix() {}

    /** Inventory Tweaks' slot lookup: null for an index that isn't there (a shortcut that found no room asks for -1). */
    public static Object slotAt(List<?> slots, int index) {
        return slots != null && index >= 0 && index < slots.size() ? slots.get(index) : null;
    }

    private static Inventory inv(Slot s) { return ((SlotAccessor) s).eebalance$inventory(); }
    private static int index(Slot s) { return ((SlotAccessor) s).eebalance$index(); }

    @SuppressWarnings("unchecked")
    private static List<Slot> slots(ScreenHandler h) { return (List<Slot>) (List<?>) h.slots; }

    /** The slots of the screen's own storage (the first inventory in it that isn't yours), or empty. */
    private static List<Slot> storage(ScreenHandler h) {
        List<Slot> out = new ArrayList<>();
        Inventory store = null;
        for (Slot s : slots(h)) {
            Inventory i = inv(s);
            if (i == null || i instanceof PlayerInventory) continue;
            if (store == null) store = i;
            if (i == store) out.add(s);
        }
        return out;
    }

    /** Inventory Tweaks' "is this a chest or dispenser screen?", with modded chests too. */
    public static boolean chestOr(boolean itsAnswer, Object screen) {
        try { return itsAnswer || screen instanceof Screen s && chestLike(s); } catch (Throwable t) { return itsAnswer; }
    }

    /** A storage screen laid out like a chest: whole rows of 9 from one inventory, plus your inventory. */
    public static boolean chestLike(Screen screen) {
        if (!(screen instanceof HandledScreen hs) || hs.handler == null) return false;
        List<Slot> store = storage(hs.handler);
        return store.size() >= 9 && store.size() % 9 == 0 && store.size() == inv(store.get(0)).size() && player(hs.handler).size() == 36;
    }

    /** Your 36 slots in the screen's order (the three rows, then the hotbar, as Beta lays them out). */
    private static List<Slot> player(ScreenHandler h) {
        List<Slot> out = new ArrayList<>();
        for (Slot s : slots(h)) if (inv(s) instanceof PlayerInventory && index(s) < 36) out.add(s);
        return out;
    }

    /** Called when Inventory Tweaks has worked out a screen's sections: put right the ones it got wrong. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void fixSections(Object manager) {
        try {
            Field fc = manager.getClass().getDeclaredField("container"), fr = manager.getClass().getDeclaredField("slotRefs");
            fc.setAccessible(true);
            fr.setAccessible(true);
            ScreenHandler h = (ScreenHandler) fc.get(manager);
            Map<Object, List<Slot>> refs = (Map<Object, List<Slot>>) fr.get(manager);
            if (h == null || refs == null) return;
            Class<Enum> section = (Class<Enum>) Class.forName(manager.getClass().getName() + "$ContainerSection", false, manager.getClass().getClassLoader());
            List<Slot> mine = player(h);
            if (mine.size() == 36) {
                refs.put(Enum.valueOf(section, "INVENTORY"), mine);
                refs.put(Enum.valueOf(section, "INVENTORY_NOT_HOTBAR"), new ArrayList<>(mine.subList(0, 27)));
                refs.put(Enum.valueOf(section, "INVENTORY_HOTBAR"), new ArrayList<>(mine.subList(27, 36)));
            }
            Enum chest = Enum.valueOf(section, "CHEST"), unknown = Enum.valueOf(section, "UNKNOWN");
            if (refs.containsKey(chest) || refs.containsKey(unknown)) {
                List<Slot> store = storage(h);
                if (!store.isEmpty() && store.size() % 9 == 0 && store.size() == inv(store.get(0)).size()) {
                    refs.remove(unknown);
                    refs.put(chest, store);
                } else if (refs.containsKey(unknown) && !store.isEmpty()) {
                    refs.put(unknown, store);
                }
            }
        } catch (Throwable t) {
            EEBalance.LOG.debug("Inventory Tweaks fix skipped: {}", t.toString());
        }
    }
}
