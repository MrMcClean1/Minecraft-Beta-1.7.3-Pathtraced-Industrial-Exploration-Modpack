package com.alexmcclellan.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

import static com.alexmcclellan.packtest.PackTest.add;
import static com.alexmcclellan.packtest.PackTest.check;
import static com.alexmcclellan.packtest.PackTest.note;
import static com.alexmcclellan.packtest.PackTest.waitTicks;

/**
 * Inventory Tweaks 1.31 (classic, through Apron): its sort key has a key of its own, and sorting the inventory,
 * a wooden chest and each iron chest merges split stacks and puts like items together.
 */
final class Sorting {
    private Sorting() {}

    private static Object invTweaks() {
        for (String n : new String[]{"net.minecraft.InvTweaks", "InvTweaks"})
            try {
                Class<?> c = Class.forName(n, true, PackTest.class.getClassLoader());
                return c.getMethod("getInstance").invoke(null);
            } catch (Throwable ignored) {}
        return null;
    }

    private static Class<?> cls(String simple) throws ClassNotFoundException {
        for (String n : new String[]{simple, "net.minecraft." + simple})
            try { return Class.forName(n, true, PackTest.class.getClassLoader()); } catch (ClassNotFoundException ignored) {}
        throw new ClassNotFoundException(simple);
    }

    /** What sorting does: InvTweaks' SortingHandler on a section (INVENTORY: the sort key; CHEST: middle-click or its buttons). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String sort(String section) {
        try {
            Object it = invTweaks();
            java.lang.reflect.Field f = it.getClass().getDeclaredField("cfgManager");
            f.setAccessible(true);
            Object cfgManager = f.get(it);
            Object config = cfgManager.getClass().getMethod("getConfig").invoke(cfgManager);
            Class<?> sectionEnum = cls("net.invtweaks.library.ContainerManager$ContainerSection");
            Object sec = Enum.valueOf((Class) sectionEnum, section);
            Class<?> handler = cls("net.invtweaks.logic.SortingHandler");
            java.lang.reflect.Constructor<?> c = handler.getConstructors()[0];
            Object h = c.newInstance(m(), config, sec, section.equals("INVENTORY") ? 3 : 0);
            handler.getMethod("sort").invoke(h);
            return null;
        } catch (java.lang.reflect.InvocationTargetException e) {
            return "sorting threw " + e.getCause();
        } catch (Throwable t) {
            return "sorting threw " + t;
        }
    }

    /** Whether InvTweaks treats the open screen as a chest (sort buttons, middle-click sorts it). */
    private static boolean seenAsChest() {
        try {
            Object it = invTweaks();
            java.lang.reflect.Method m = null;
            for (Class<?> c = it.getClass(); c != null && m == null; c = c.getSuperclass())
                for (java.lang.reflect.Method x : c.getDeclaredMethods()) if (x.getName().equals("isChestOrDispenser")) m = x;
            m.setAccessible(true);
            return (Boolean) m.invoke(it, m().currentScreen);
        } catch (Throwable t) { return false; }
    }

    /** InvTweaks' own tick count (its ModLoader hooks call it every tick) and the chat lines it wrote. */
    static String state(Minecraft mc) {
        StringBuilder b = new StringBuilder();
        try {
            Object it = invTweaks();
            java.lang.reflect.Field f = it.getClass().getDeclaredField("tickNumber");
            f.setAccessible(true);
            b.append("InvTweaks ticks ").append(f.get(it));
        } catch (Throwable t) { b.append("tick count: ").append(t); }
        try {
            List<?> lines = null; // InGameHud's chat lines (found by type: the game runs with intermediary names)
            for (java.lang.reflect.Field f : mc.inGameHud.getClass().getDeclaredFields())
                if (List.class.isAssignableFrom(f.getType())) { f.setAccessible(true); lines = (List<?>) f.get(mc.inGameHud); break; }
            List<String> texts = new ArrayList<>();
            for (Object l : lines) texts.add(((net.minecraft.client.gui.hud.ChatHudLine) l).text);
            b.append("; chat ").append(texts);
        } catch (Throwable t) { b.append("; chat: ").append(t); }
        return b.toString();
    }

    static String slotInventory(net.minecraft.screen.slot.Slot sl) {
        for (java.lang.reflect.Field f : net.minecraft.screen.slot.Slot.class.getDeclaredFields())
            if (Inventory.class.isAssignableFrom(f.getType()))
                try { f.setAccessible(true); Object inv = f.get(sl); return inv == null ? "none" : inv.getClass().getSimpleName(); } catch (Throwable ignored) {}
        return "?";
    }

    /** A jumble: split stacks of dirt and cobblestone with other things between them. */
    private static void jumble(ItemStack[] slots, int from) {
        int[][] items = {{3, 5}, {4, 7}, {50, 9}, {3, 6}, {4, 20}, {280, 3}, {3, 1}};
        for (int i = 0; i < items.length; i++) slots[from + i * 2] = new ItemStack(items[i][0], items[i][1], 0);
    }

    /** Sorted: each kind in one place, in as few stacks as fit, and nothing lost. */
    private static String verdict(ItemStack[] slots, int from, int to) {
        java.util.Map<Integer, Integer> total = new java.util.TreeMap<>(), stacks = new java.util.TreeMap<>();
        List<Integer> order = new ArrayList<>();
        for (int i = from; i < to; i++) {
            ItemStack s = slots[i];
            if (s == null) continue;
            total.merge(s.itemId, s.count, Integer::sum);
            stacks.merge(s.itemId, 1, Integer::sum);
            if (order.isEmpty() || order.get(order.size() - 1) != s.itemId) order.add(s.itemId);
        }
        boolean merged = stacks.getOrDefault(3, 0) == 1 && stacks.getOrDefault(4, 0) == 1;
        boolean together = order.size() == total.size();
        boolean kept = total.getOrDefault(3, 0) == 12 && total.getOrDefault(4, 0) == 27 && total.getOrDefault(50, 0) == 9 && total.getOrDefault(280, 0) == 3;
        return merged && together && kept ? null : "stacks " + stacks + ", totals " + total + ", order " + order;
    }

    static void run(Minecraft mc) {
        Object it = invTweaks();
        if (!check(it != null, "Inventory Tweaks is loaded")) return;
        int sortKey = -1;
        List<String> sameKey = new ArrayList<>();
        for (KeyBinding k : mc.options.allKeys) if ("Sort inventory".equals(k.translationKey)) sortKey = k.code;
        for (KeyBinding k : mc.options.allKeys) if (k.code == sortKey && !"Sort inventory".equals(k.translationKey)) sameKey.add(k.translationKey);
        check(sortKey == 44 && sameKey.isEmpty(), "the sort key is Z and nothing else uses it (key " + sortKey + ", also on it: " + sameKey + ")");

        // where the player's own slots are in its container (mods add slots to it: Accessory API's accessories)
        {
            var slots = mc.player.playerScreenHandler.slots;
            StringBuilder b = new StringBuilder("player container: " + slots.size() + " slots;");
            String last = null; int from = 0;
            for (int i = 0; i <= slots.size(); i++) {
                String kind = null;
                if (i < slots.size()) {
                    var sl = (net.minecraft.screen.slot.Slot) slots.get(i);
                    kind = sl.getClass().getSimpleName() + "/" + slotInventory(sl);
                }
                if (last != null && !last.equals(kind)) { b.append(' ').append(from).append('-').append(i - 1).append(' ').append(last).append(';'); from = i; }
                if (last == null) from = i;
                last = kind;
            }
            note(b.toString());
        }

        // the inventory: the sort key with no screen open, then with the inventory screen open
        ItemStack[] inv = mc.player.inventory.main;
        ItemStack[] saved = inv.clone();
        for (boolean screen : new boolean[]{false, true}) {
            String where = screen ? "with the inventory screen open" : "with no screen open";
            add(m -> {
                java.util.Arrays.fill(inv, null);
                jumble(inv, 9);
                if (screen) m.setScreen(new net.minecraft.client.gui.screen.ingame.InventoryScreen(m.player));
                Input.key("z");
                waitTicks(10);
            });
            add(m -> {
                String v = verdict(inv, 9, 36);
                check(v == null, "pressing Z " + where + " sorts the inventory" + (v == null ? "" : ": " + v));
                note(state(m));
                m.setScreen(null);
                System.arraycopy(saved, 0, inv, 0, saved.length);
            });
        }

        // a wooden chest, then each iron chest: middle-click over the chest's slots
        List<Integer> chests = new ArrayList<>(List.of(54));
        chests.addAll(PackTest.blocksFrom("iron-chest"));
        for (int id : chests) {
            int[] p = PackTest.spot(m());
            add(m -> {
                m.world.setBlockWithoutNotifyingNeighbors(p[0], p[1] - 1, p[2], 1, 0);
                m.world.setBlock(p[0], p[1], p[2], id, 0);
                BlockEntity be = m.world.getBlockEntity(p[0], p[1], p[2]);
                if (!(be instanceof Inventory c)) { PackTest.fail(PackTest.name(id, 0) + " has no inventory to sort"); return; }
                ItemStack[] filled = new ItemStack[c.size()];
                jumble(filled, 0);
                for (int i = 0; i < filled.length; i++) c.setStack(i, filled[i]);
                Block.BLOCKS[id].onUse(m.world, p[0], p[1], p[2], m.player);
                check(seenAsChest(), "Inventory Tweaks sees " + PackTest.name(id, 0) + "'s screen as a chest (sort buttons, middle-click)");
                var handler = m.player.currentScreenHandler;
                Input.clickSlot(m, (net.minecraft.screen.slot.Slot) handler.slots.get(0), 2);
                waitTicks(10);
            });
            add(m -> {
                BlockEntity be = m.world.getBlockEntity(p[0], p[1], p[2]);
                String v;
                if (be instanceof Inventory c) {
                    ItemStack[] now = new ItemStack[c.size()];
                    for (int i = 0; i < now.length; i++) now[i] = c.getStack(i);
                    v = verdict(now, 0, now.length);
                } else v = "the chest is gone";
                check(v == null, "middle-clicking " + PackTest.name(id, 0) + "'s slots sorts it" + (v == null ? "" : ": " + v));
                note(state(m));
                m.player.closeHandledScreen();
                m.setScreen(null);
                if (be instanceof Inventory c) for (int i = 0; i < c.size(); i++) c.setStack(i, null);
                PackTest.clear(m.world, p[0], p[1], p[2]);
                PackTest.clear(m.world, p[0], p[1] - 1, p[2]);
            });
        }
        note("furnaces and machines: each slot holds one kind of thing (fuel, input, output), so there is nothing to sort in them");
    }

    private static Minecraft m() {
        return (Minecraft) net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
    }
}
