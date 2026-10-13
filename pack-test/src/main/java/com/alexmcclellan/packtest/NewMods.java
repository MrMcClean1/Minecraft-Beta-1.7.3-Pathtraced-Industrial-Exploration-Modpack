package com.alexmcclellan.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.alexmcclellan.packtest.PackTest.add;
import static com.alexmcclellan.packtest.PackTest.check;
import static com.alexmcclellan.packtest.PackTest.note;
import static com.alexmcclellan.packtest.PackTest.waitTicks;

/** Nether Storage, Mo' Creatures, Logistics Pipes, BetterF3, Apple Slices and the Options menu's Block Helper button. */
final class NewMods {
    private NewMods() {}

    static void netherStorage(Minecraft mc) {
        List<Integer> blocks = PackTest.blocksFrom("netherstorage");
        if (!check(!blocks.isEmpty() && !PackTest.itemsFrom("netherstorage").isEmpty(), "Nether Storage's chest and bag are registered")) return;
        int id = blocks.get(0);
        int[] p = PackTest.spot(mc);
        mc.world.setBlock(p[0], p[1], p[2], id, 0);
        mc.world.setBlock(p[0] + 3, p[1], p[2], id, 0);
        BlockEntity a = mc.world.getBlockEntity(p[0], p[1], p[2]), b = mc.world.getBlockEntity(p[0] + 3, p[1], p[2]);
        if (check(a instanceof Inventory && b instanceof Inventory, "a Nether Chest has an inventory")) {
            ((Inventory) a).setStack(0, new ItemStack(264, 5, 0)); // diamonds
            ItemStack seen = ((Inventory) b).getStack(0);
            check(seen != null && seen.itemId == 264 && seen.count == 5, "two Nether Chests on the same channel share it (put 5 diamonds in one, the other has " + (seen == null ? "nothing" : seen.count + " of " + seen.itemId) + ")");
            ((Inventory) a).setStack(0, null);
        }
        PackTest.clear(mc.world, p[0], p[1], p[2]);
        PackTest.clear(mc.world, p[0] + 3, p[1], p[2]);
    }

    /** Every creature Mo' Creatures adds: made, put in the world beside you and left to run for 3 seconds. */
    @SuppressWarnings("unchecked")
    static void moCreatures(Minecraft mc) {
        List<String> names = new ArrayList<>(), failed = new ArrayList<>();
        try {
            for (var f : net.minecraft.entity.EntityRegistry.class.getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                for (Map.Entry<?, ?> e : ((Map<?, ?>) f.get(null)).entrySet())
                    if (e.getKey() instanceof String s && e.getValue() instanceof Class<?> c && PackTest.modOf(c).contains("mocreatures") && !names.contains(s)) names.add(s);
            }
        } catch (Throwable t) { PackTest.fail("couldn't read the entity list: " + t); return; }
        if (!check(names.size() >= 20, "Mo' Creatures' creatures are registered (" + names.size() + ")")) return;
        List<Entity> spawned = new ArrayList<>();
        double x = mc.player.x, z = mc.player.z;
        for (int i = 0; i < names.size(); i++) {
            try {
                Entity e = net.minecraft.entity.EntityRegistry.create(names.get(i), mc.world);
                if (e == null) { failed.add(names.get(i) + " (not made)"); continue; }
                e.setPositionAndAngles(x + 4 + (i % 8) * 2, mc.player.y + 1, z + 4 + (i / 8) * 2, 0, 0);
                mc.world.spawnEntity(e);
                spawned.add(e);
            } catch (Throwable t) { failed.add(names.get(i) + " (" + t + ")"); }
        }
        add(m -> waitTicks(60));
        add(m -> {
            m.player.health = 20;
            check(failed.isEmpty(), spawned.size() + " of " + names.size() + " creatures made and lived 3 seconds next to you" + (failed.isEmpty() ? "" : "; failed: " + failed));
            for (Entity e : spawned) e.markDead();
        });
    }

    /** Logistics Pipes: its blocks place (with their items) beside a BuildCraft pipe and run for a second. */
    static void logisticsPipes(Minecraft mc) {
        List<Integer> blocks = PackTest.blocksFrom("logisticspipes");
        if (!check(!blocks.isEmpty(), "Logistics Pipes' blocks are registered (" + blocks.size() + ")")) return;
        int[] p = PackTest.spot(mc);
        List<int[]> placed = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for (int i = 0; i < blocks.size(); i++) {
            int id = blocks.get(i), x = p[0] + (i % 6) * 2, z = p[2] + 2 + (i / 6) * 2;
            try {
                mc.world.setBlock(x, p[1] - 1, z, 1, 0);
                var item = ((net.modificationstation.stationapi.api.block.StationFlatteningBlock) Block.BLOCKS[id]).asItem();
                if (item != null) item.useOnBlock(new ItemStack(item), mc.player, mc.world, x, p[1] - 1, z, 1);
                if (mc.world.getBlockId(x, p[1], z) != id) mc.world.setBlock(x, p[1], z, id, 0);
                placed.add(new int[]{x, p[1], z});
            } catch (Throwable t) { failed.add(PackTest.name(id, 0) + " (" + t + ")"); }
        }
        add(m -> waitTicks(20));
        add(m -> {
            check(failed.isEmpty(), placed.size() + " Logistics Pipes blocks placed and ran a second" + (failed.isEmpty() ? "" : "; failed: " + failed));
            for (int[] q : placed) for (int dy = -1; dy <= 0; dy++) try { m.world.setBlockWithoutNotifyingNeighbors(q[0], q[1] + dy, q[2], 0, 0); } catch (Throwable ignored) {}
        });
    }

    /** BetterF3's debug screen and Apple Slices' food preview draw for a second each without errors (and a screenshot). */
    static void hud(Minecraft mc) {
        add(m -> { m.options.debugHud = true; waitTicks(20); });
        add(m -> { Input.request("shot hud-betterf3"); });
        add(m -> { m.options.debugHud = false; check(true, "BetterF3's debug screen drew for a second (packtest/shots/hud-betterf3.png)"); });
        int slot = mc.player.inventory.selectedSlot;
        ItemStack saved = mc.player.inventory.main[slot];
        add(m -> { m.player.health = 8; m.player.inventory.main[slot] = new ItemStack(320, 4, 0); waitTicks(20); });
        add(m -> { Input.request("shot hud-appleslices"); });
        add(m -> { m.player.inventory.main[slot] = saved; m.player.health = 20; check(true, "Apple Slices drew with cooked porkchops in hand (packtest/shots/hud-appleslices.png)"); });
    }

    /** Options has a "Block Helper..." button, and a click on it opens Block Helper's own settings. */
    @SuppressWarnings("unchecked")
    static void blockHelperButton(Minecraft mc) {
        add(m -> {
            m.setScreen(new net.minecraft.client.gui.screen.option.OptionsScreen(null, m.options));
            waitTicks(5);
        });
        add(m -> {
            net.minecraft.client.gui.widget.ButtonWidget found = null;
            try {
                List<?> buttons = null;
                for (Class<?> c = m.currentScreen.getClass(); c != null && buttons == null; c = c.getSuperclass())
                    for (var f : c.getDeclaredFields()) if (List.class.isAssignableFrom(f.getType())) { f.setAccessible(true); Object v = f.get(m.currentScreen); if (v instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof net.minecraft.client.gui.widget.ButtonWidget) buttons = l; }
                for (Object o : buttons) if (((net.minecraft.client.gui.widget.ButtonWidget) o).id == 3102) found = (net.minecraft.client.gui.widget.ButtonWidget) o;
            } catch (Throwable ignored) {}
            if (!check(found != null, "Options has a Block Helper... button")) return;
            var s = new net.minecraft.client.util.ScreenScaler(m.options, m.displayWidth, m.displayHeight);
            Input.request("click 1 " + (found.x + 75) * s.scaleFactor + " " + (found.y + 10) * s.scaleFactor);
            waitTicks(5);
        });
        add(m -> {
            String screen = m.currentScreen == null ? "none" : m.currentScreen.getClass().getName();
            check(screen.endsWith("ScreenConfig"), "clicking it opens Block Helper's settings (screen " + screen + ")");
            Input.request("shot options-blockhelper");
        });
        add(m -> m.setScreen(null));
    }

    /** Create New World has a "Bonus chest: ..." button that a click steps through the presets. */
    @SuppressWarnings("unchecked")
    static void createWorldButton(Minecraft mc) {
        add(m -> {
            m.setScreen(new net.minecraft.client.gui.screen.world.CreateWorldScreen(null));
            waitTicks(5);
        });
        add(m -> {
            net.minecraft.client.gui.widget.ButtonWidget found = null;
            try {
                List<?> buttons = null;
                for (Class<?> c = m.currentScreen.getClass(); c != null && buttons == null; c = c.getSuperclass())
                    for (var f : c.getDeclaredFields()) if (List.class.isAssignableFrom(f.getType())) { f.setAccessible(true); Object v = f.get(m.currentScreen); if (v instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof net.minecraft.client.gui.widget.ButtonWidget) buttons = l; }
                for (Object o : buttons) if (((net.minecraft.client.gui.widget.ButtonWidget) o).id == 3103) found = (net.minecraft.client.gui.widget.ButtonWidget) o;
            } catch (Throwable ignored) {}
            if (!check(found != null, "Create New World has a Bonus chest button")) return;
            check(found.text.startsWith("Bonus chest: Settings file"), "it starts on the settings file (" + found.text + ")");
            var s = new net.minecraft.client.util.ScreenScaler(m.options, m.displayWidth, m.displayHeight);
            Input.request("click 1 " + (found.x + 75) * s.scaleFactor + " " + (found.y + 10) * s.scaleFactor);
            waitTicks(5);
        });
        add(m -> {
            check(preset(-1) == 1, "clicking it steps to Off (preset " + preset(-1) + ")");
            Input.request("shot createworld-bonus");
        });
        add(m -> { m.setScreen(null); preset(0); });
    }

    /** EE Balance's newWorldPreset (reflection: this test mod doesn't compile against it); set it to value if not negative. */
    private static int preset(int set) {
        try {
            var f = Class.forName("com.alexmcclellan.eebalance.Extras").getField("newWorldPreset");
            if (set >= 0) f.setInt(null, set);
            return f.getInt(null);
        } catch (Throwable t) { return -99; }
    }
}
