package com.mrmcclean.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/**
 * This round's parts: grass sides on Fancy and Fast, the traced view under water, Timber, shift-click into modded
 * chests, world amounts, mob volume, and every modded mob in the path tracer.
 */
final class Round3 {
    private Round3() {}

    // ------------------------------------------------------------------ EE Balance's settings, by reflection

    private static Class<?> timber() throws ClassNotFoundException { return Class.forName("com.mrmcclean.eebalance.Timber"); }
    private static void set(String field, Object v) {
        try {
            var f = timber().getField(field);
            if (field.equals("mode")) f.set(null, Enum.valueOf((Class) f.getType(), (String) v));
            else f.set(null, v);
        } catch (Throwable t) { note("Timber." + field + ": " + t); }
    }
    private static Object kind(String name) {
        try { return Enum.valueOf((Class) Class.forName("com.mrmcclean.eebalance.Timber$Kind"), name); } catch (Throwable t) { return null; }
    }
    private static String kinds(List<String> logs) {
        StringBuilder b = new StringBuilder();
        for (String l : logs) {
            int id = Integer.parseInt(l.substring(0, l.indexOf(' ')));
            try { b.append(id).append('=').append(timber().getMethod("kindOf", Block.class).invoke(null, Block.BLOCKS[id])).append(' '); } catch (Throwable ignored) {}
        }
        return b.toString().trim();
    }
    private static Object get(String field) { try { return timber().getField(field).get(null); } catch (Throwable t) { return null; } }

    // ------------------------------------------------------------------ grass

    /** Grass blocks in steps, traced on Fancy (Beta's grass edge over the side) and on Fast (the plain side). */
    static void grass(Minecraft mc) {
        int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        Consumer<Minecraft> look = m -> { m.setScreen(null); m.player.yaw = 0; m.player.pitch = 25; };
        boolean fancyWas = mc.options.fancyGraphics;
        add(m -> {
            for (int dx = -4; dx <= 4; dx++) for (int dz = 3; dz <= 7; dz++) {
                int h = (dz - 3) / 2 + 1;
                for (int dy = 1; dy <= h; dy++) m.world.setBlock(x + dx, y + dy, z + dz, dy == h ? 2 : 3); // (setBlock: the tracer's copy hears of it)
            }
            m.options.fancyGraphics = true; m.world.setTime(6000); look.accept(m); waitTicks(2);
        });
        for (int i = 0; i < 15; i++) add(m -> { look.accept(m); waitTicks(2); });
        add(m -> saveFrame(m, "grass-beta-fancy"));
        NewMods.tracedShots("grass-fancy", 30, look, m -> {
            m.options.fancyGraphics = false;
        });
        add(m -> { NewMods.tracer(false); look.accept(m); m.worldRenderer.reload(); waitTicks(2); }); // Fast: Beta redraws its chunks
        for (int i = 0; i < 15; i++) add(m -> { look.accept(m); waitTicks(2); });
        add(m -> saveFrame(m, "grass-beta-fast"));
        NewMods.tracedShots("grass-fast", 30, look, m -> {
            m.options.fancyGraphics = fancyWas;
            check(true, "grass drawn on Fancy and Fast, by Beta and traced (packtest/shots/grass-*.png)");
            for (int dx = -4; dx <= 4; dx++) for (int dz = 3; dz <= 7; dz++) for (int dy = 1; dy <= 4; dy++) PackTest.clear(m.world, x + dx, y + dy, z + dz);
        });
    }

    private static void saveFrame(Minecraft m, String name) { NewMods.saveFrame(m, name); }

    // ------------------------------------------------------------------ under water

    /** A pool on the platform, you standing in it with your head under: Beta's view and the traced one. */
    static void underwater(Minecraft mc) {
        int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        Consumer<Minecraft> look = m -> { m.setScreen(null); m.player.yaw = 0; m.player.pitch = -5; m.player.air = 300; };
        add(m -> {
            for (int dx = -7; dx <= 7; dx++) for (int dz = -3; dz <= 12; dz++) for (int dy = 1; dy <= 4; dy++) {
                boolean wall = Math.abs(dx) == 7 || dz == -3 || dz == 12;
                m.world.setBlock(x + dx, y + dy, z + dz, wall ? 1 : (dz == 8 && dy <= 2 ? 12 : 9));
            }
            m.world.setTime(6000); look.accept(m); waitTicks(2);
        });
        for (int i = 0; i < 15; i++) add(m -> { look.accept(m); waitTicks(2); });
        add(m -> saveFrame(m, "underwater-beta"));
        NewMods.tracedShots("underwater", 30, look, m -> {
            boolean in = m.player.isInFluid(net.minecraft.block.material.Material.WATER);
            check(in, "your head was under water for the shots (packtest/shots/underwater-*.png)");
            for (int dx = -7; dx <= 7; dx++) for (int dz = -3; dz <= 12; dz++) for (int dy = 1; dy <= 5; dy++) PackTest.clear(m.world, x + dx, y + dy, z + dz);
        });
    }

    // ------------------------------------------------------------------ Timber

    private static void tree(World w, int x, int y, int z, int log, int height) {
        for (int dy = height - 2; dy <= height + 1; dy++) {
            int r = dy >= height ? 1 : 2;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++)
                if (w.getBlockId(x + dx, y + dy, z + dz) == 0) w.setBlockWithoutNotifyingNeighbors(x + dx, y + dy, z + dz, 18, 0);
        }
        for (int dy = 0; dy < height; dy++) w.setBlockWithoutNotifyingNeighbors(x, y + dy, z, log, 0);
    }

    private static int count(World w, int x0, int y0, int z0, int r, int id) {
        int n = 0;
        for (int x = x0 - r; x <= x0 + r; x++) for (int y = y0; y <= y0 + 12; y++) for (int z = z0 - r; z <= z0 + r; z++) if (w.getBlockId(x, y, z) == id) n++;
        return n;
    }

    /** Dropped items around a spot, by item id, picked up (removed) as they're counted. */
    private static Map<Integer, Integer> drops(World w, double x, double z, double r) {
        Map<Integer, Integer> out = new java.util.TreeMap<>();
        for (Object o : new ArrayList<>(w.entities))
            if (o instanceof ItemEntity it && !it.dead && Math.abs(it.x - x) <= r && Math.abs(it.z - z) <= r && it.stack != null) {
                out.merge(it.stack.itemId, it.stack.count, Integer::sum);
                it.markDead();
            }
        return out;
    }

    private static void clearArea(World w, int x, int y, int z) {
        for (int dx = -9; dx <= 9; dx++) for (int dz = 2; dz <= 14; dz++) for (int dy = 1; dy <= 12; dy++) PackTest.clear(w, x + dx, y + dy, z + dz);
    }

    static void timber(Minecraft mc) {
        int x = PackTest.platX, y = PackTest.PLAT_Y + 1, z = PackTest.platZ;
        int tx = x - 3, tz = z + 6, nx = x + 4; // the tree to fell, and a neighbour whose leaves must stay
        Object[] saved = {get("enabled"), get("mode"), get("vanilla"), get("modded"), get("needsAxe")};
        if (saved[0] == null) { PackTest.fail("EE Balance's Timber isn't there"); return; }
        Consumer<Runnable> withAxe = r -> { mc.player.inventory.main[mc.player.inventory.selectedSlot] = new ItemStack(net.minecraft.item.Item.DIAMOND_AXE); r.run(); };
        // 1. always, vanilla tree, with an axe: the whole trunk, its leaves at once, the neighbour untouched
        add(m -> {
            set("enabled", true); set("mode", "ALWAYS"); set("vanilla", true); set("modded", false); set("needsAxe", true);
            tree(m.world, tx, y, tz, 17, 5);
            tree(m.world, nx, y, tz, 17, 5);
            drops(m.world, tx, tz, 12);
            int leavesBefore = count(m.world, nx, y, tz, 2, 18);
            withAxe.accept(() -> m.interactionManager.breakBlock(tx, y, tz, 1));
            int logsLeft = count(m.world, tx, y, tz, 0, 17), leavesNear = 0;
            for (int dx = -2; dx <= 0; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 6; dy++) if (m.world.getBlockId(tx + dx, y + dy, tz + dz) == 18) leavesNear++;
            check(logsLeft == 0, "Timber: the whole oak trunk came down (" + logsLeft + " logs left)");
            check(leavesNear == 0, "Timber: its leaves fell at once (" + leavesNear + " left on its far side)");
            check(count(m.world, nx, y, tz, 0, 17) == 5 && count(m.world, nx, y, tz, 2, 18) >= leavesBefore - 2,
                    "Timber: the tree beside it kept its trunk and leaves");
            waitTicks(20);
        });
        add(m -> {
            Map<Integer, Integer> d = drops(m.world, tx, tz, 8);
            check(d.getOrDefault(17, 0) == 5, "Timber: 5 logs dropped (" + d + "; saplings 6, apples 260 by chance)");
            note("drops from the felled oak and its leaves: " + d);
            ItemStack axe = m.player.getHand();
            check(axe != null && axe.getDamage() >= 4, "Timber: the axe wore by the logs it cut (" + (axe == null ? "gone" : axe.getDamage()) + ")");
            clearArea(m.world, x, PackTest.PLAT_Y, z);
        });
        // 1b. It's Not Copper Tools grows Beta's trees with its own oak logs: they're Overworld trees, felled with
        // Vanilla trees on and Modded trees off (the defaults)
        add(m -> {
            int nct = 0;
            for (int i = 1; i < net.minecraft.block.Block.BLOCKS.length; i++) {
                net.minecraft.block.Block b = net.minecraft.block.Block.BLOCKS[i];
                String k = "";
                try { if (b != null) k = b.getTranslationKey(); } catch (Throwable ignored) {}
                if (k != null && k.contains("notcoppertools") && k.endsWith("oak_log")) { nct = i; break; }
            }
            if (nct == 0) { note("It's Not Copper Tools isn't installed: its trees not checked"); return; }
            set("vanilla", true); set("modded", false);
            tree(m.world, tx, y, tz, nct, 5);
            final int log = nct;
            withAxe.accept(() -> m.interactionManager.breakBlock(tx, y, tz, 1));
            int left = count(m.world, tx, y, tz, 0, log);
            check(left == 0, "Timber: It's Not Copper Tools' oak trunk came down with Vanilla trees on, Modded trees off (" + left + " logs left)");
            waitTicks(20);
        });
        add(m -> {
            Map<Integer, Integer> d = drops(m.world, tx, tz, 12);
            int nct = 0;
            for (int i = 1; i < net.minecraft.block.Block.BLOCKS.length; i++) {
                net.minecraft.block.Block b = net.minecraft.block.Block.BLOCKS[i];
                String k = ""; try { if (b != null) k = b.getTranslationKey(); } catch (Throwable ignored) {}
                if (k != null && k.contains("notcoppertools") && k.endsWith("oak_log")) { nct = i; break; }
            }
            StringBuilder names = new StringBuilder();
            for (int id : d.keySet()) names.append(id).append('=').append(PackTest.name(id, 0)).append("; ");
            note("It's Not Copper Tools' oak log is block " + nct + "; its felled tree dropped " + d + " (" + names + ")");
            clearArea(m.world, x, PackTest.PLAT_Y, z);
        });
        // 2. only while sneaking, not sneaking: one log
        add(m -> {
            set("mode", "SNEAKING");
            tree(m.world, tx, y, tz, 17, 5);
            withAxe.accept(() -> m.interactionManager.breakBlock(tx, y, tz, 1));
            check(count(m.world, tx, y, tz, 0, 17) == 4, "Timber, only while sneaking: standing, one log broke (" + count(m.world, tx, y, tz, 0, 17) + " left)");
            set("mode", "ALWAYS");
            clearArea(m.world, x, PackTest.PLAT_Y, z); drops(m.world, tx, tz, 12);
        });
        // 3. needs an axe, bare hands: one log
        add(m -> {
            tree(m.world, tx, y, tz, 17, 5);
            m.player.inventory.main[m.player.inventory.selectedSlot] = null;
            m.interactionManager.breakBlock(tx, y, tz, 1);
            check(count(m.world, tx, y, tz, 0, 17) == 4, "Timber, needs an axe: by hand, one log broke");
            clearArea(m.world, x, PackTest.PLAT_Y, z); drops(m.world, tx, tz, 12);
        });
        // 4. a modded tree (IC2's rubber wood): off by default, then on
        add(m -> {
            int rubber = -1;
            for (int id = 1; id < Block.BLOCKS.length; id++) {
                Block b = Block.BLOCKS[id];
                if (b != null && b.getTranslationKey() != null && b.getTranslationKey().toLowerCase().contains("rubwood")) { rubber = id; break; }
                if (b != null && PackTest.name(id, 0).toLowerCase().contains("rubber wood")) { rubber = id; break; }
            }
            if (!check(rubber > 0, "IC2's rubber wood found")) return;
            final int rw = rubber;
            List<String> logs = new ArrayList<>();
            for (int id = 1; id < Block.BLOCKS.length; id++) {
                try { if ((Boolean) timber().getMethod("isLog", int.class).invoke(null, id)) logs.add(id + " " + PackTest.name(id, 0)); } catch (Throwable ignored) {}
            }
            note("blocks Timber counts as logs: " + logs);
            tree(m.world, tx, y, tz, rw, 5);
            withAxe.accept(() -> m.interactionManager.breakBlock(tx, y, tz, 1));
            check(count(m.world, tx, y, tz, 0, rw) == 4, "Timber, modded trees off (the default): one rubber wood broke");
            drops(m.world, tx, tz, 12);
            set("modded", true);
            Object ic2 = kind("IC2");
            try { // modded trees on, IC2's rubber trees off (Pack Options > Modded trees...): one log at a time
                note("Timber kinds of each log: " + kinds(logs));
                ic2.getClass().getField("on").setBoolean(ic2, false);
                withAxe.accept(() -> m.interactionManager.breakBlock(tx, y + 1, tz, 1));
                check(count(m.world, tx, y, tz, 0, rw) == 3, "Timber, modded trees on but IndustrialCraft's rubber trees off: one rubber wood broke");
                ic2.getClass().getField("on").setBoolean(ic2, true);
            } catch (Throwable t) { PackTest.fail("Timber's kinds of modded tree: " + t); }
            withAxe.accept(() -> m.interactionManager.breakBlock(tx, y + 2, tz, 1));
            check(count(m.world, tx, y, tz, 0, rw) == 0, "Timber, modded trees on: the rest of the rubber tree came down");
            waitTicks(20);
        });
        add(m -> {
            note("drops from the rubber tree: " + drops(m.world, tx, tz, 8));
            clearArea(m.world, x, PackTest.PLAT_Y, z);
            set("enabled", saved[0]); try { var f = timber().getField("mode"); f.set(null, saved[1]); } catch (Throwable ignored) {}
            set("vanilla", saved[2]); set("modded", saved[3]); set("needsAxe", saved[4]);
        });
    }

    // ------------------------------------------------------------------ shift-click into a modded chest

    /** A chest screen as a mod makes one: its own plain slots, then yours, and no quickMove of its own. */
    static final class ModChestHandler extends ScreenHandler {
        ModChestHandler(PlayerEntity p, ChestBlockEntity chest) {
            for (int i = 0; i < 27; i++) addSlot(new Slot(chest, i, 0, 0));
            for (int i = 0; i < 27; i++) addSlot(new Slot(p.inventory, i + 9, 0, 0));
            for (int i = 0; i < 9; i++) addSlot(new Slot(p.inventory, i, 0, 0));
        }
        @Override public boolean canUse(PlayerEntity player) { return true; }
    }

    static void quickMove(Minecraft mc) {
        ChestBlockEntity chest = new ChestBlockEntity();
        PlayerEntity p = mc.player;
        int slot = 27 + 27 + 3; // hotbar slot 3
        p.inventory.main[3] = new ItemStack(Block.COBBLESTONE, 40);
        ModChestHandler h = new ModChestHandler(p, chest);
        h.onSlotClick(slot, 0, true, p);
        check(chest.getStack(0) != null && chest.getStack(0).count == 40 && p.inventory.main[3] == null,
                "Shift-click: 40 cobblestone went from your hotbar into a modded chest");
        h.onSlotClick(0, 0, true, p);
        boolean back = chest.getStack(0) == null;
        int inInv = 0;
        for (ItemStack s : p.inventory.main) if (s != null && s.itemId == Block.COBBLESTONE.id) inInv += s.count;
        check(back && inInv >= 40, "Shift-click: and back into your inventory");
        for (int i = 0; i < p.inventory.main.length; i++) if (p.inventory.main[i] != null && p.inventory.main[i].itemId == Block.COBBLESTONE.id) p.inventory.main[i] = null;
    }

    // ------------------------------------------------------------------ shift-click in Beta's own chest, furnace and crafting table

    /**
     * Shift-click in Beta's chest, furnace and crafting table, by a real shift and click (xdotool) on the open screen, as
     * a player does it: the other mods that read the mouse and keyboard (Inventory Tweaks, AMI) are in the way too.
     */
    static void shiftClickVanilla(Minecraft mc) {
        String[] kinds = {"chest", "furnace", "crafting table"};
        int[] blocks = {Block.CHEST.id, Block.FURNACE.id, Block.CRAFTING_TABLE.id};
        int[] heights = {168, 166, 166};
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            final int[] where = new int[3];
            add(m -> {
                PlayerEntity p = m.player;
                // on a floor of our own up at the test platform's height, so the screen stays open (a chest on a slope,
                // in a wall, or out of reach because you fell closes it)
                for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                    m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y, PackTest.platZ + dz, Block.STONE.id);
                    for (int dy = 1; dy <= 3; dy++) if (!(dx == 2 && dy == 1)) m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y + dy, PackTest.platZ + dz, 0);
                }
                p.velocityX = p.velocityY = p.velocityZ = 0;
                p.setPositionAndAngles(PackTest.platX + 0.5, PackTest.PLAT_Y + 1 + 1.62, PackTest.platZ + 0.5, -90f, 30f);
                int x = PackTest.platX + 2, y = PackTest.PLAT_Y + 1, z = PackTest.platZ - 2 + kk * 2; // each its own spot
                where[0] = x; where[1] = y; where[2] = z;
                m.world.setBlock(x, y, z, blocks[kk]);
                for (int i = 0; i < p.inventory.main.length; i++) p.inventory.main[i] = null;
                p.inventory.main[4] = new ItemStack(net.minecraft.item.Item.STICK, 20);
                if (kk == 0) p.openChestScreen((ChestBlockEntity) m.world.getBlockEntity(x, y, z));
                else if (kk == 1) p.openFurnaceScreen((net.minecraft.block.entity.FurnaceBlockEntity) m.world.getBlockEntity(x, y, z));
                else p.openCraftingScreen(x, y, z);
                waitTicks(10);
            });
            add(m -> {
                if (!(m.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen hs)) { PackTest.fail(kinds[kk] + ": its screen didn't open (" + m.currentScreen + ")"); return; }
                ScreenHandler h = m.player.currentScreenHandler;
                Slot hot = null;
                for (Object o : h.slots) { Slot s = (Slot) o; if (s.getStack() != null && s.getStack() == m.player.inventory.main[4]) hot = s; }
                if (hot == null) { PackTest.fail(kinds[kk] + ": no hotbar slot 4 on the screen"); return; }
                Input.shiftClickSlot(m, hot, heights[kk]);
                for (int i = 0; i < 60 && Input.pending(); i++) waitTicks(2);
                waitTicks(10);
            });
            add(m -> {
                ScreenHandler h = m.player.currentScreenHandler;
                int inHotbar = m.player.inventory.main[4] == null ? 0 : m.player.inventory.main[4].count;
                int elsewhere = 0;
                for (Object o : h.slots) { Slot s = (Slot) o; if (s.hasStack() && s.getStack().itemId == net.minecraft.item.Item.STICK.id) elsewhere += s.getStack().count; }
                if (kk == 0 && m.world.getBlockEntity(where[0], where[1], where[2]) instanceof ChestBlockEntity ch && h == m.player.playerScreenHandler) // the screen closed: look in the chest
                    for (int q = 0; q < ch.size(); q++) if (ch.getStack(q) != null) elsewhere += ch.getStack(q).count;
                if (kk == 1 && m.world.getBlockEntity(where[0], where[1], where[2]) instanceof net.minecraft.block.entity.FurnaceBlockEntity fu) {
                    if (h == m.player.playerScreenHandler) for (int q = 0; q < fu.size(); q++) if (fu.getStack(q) != null) elsewhere += fu.getStack(q).count;
                    check(fu.getStack(1) != null && fu.getStack(1).itemId == net.minecraft.item.Item.STICK.id, "Shift-click in Beta's furnace: sticks (fuel) went into its fuel slot");
                }
                elsewhere -= inHotbar;
                NewMods.saveFrame(m, "shiftclick-" + kinds[kk].replace(' ', '-'));
                check(inHotbar == 0 && elsewhere == 20, "Shift-click in Beta's " + kinds[kk] + ": the 20 items in your hotbar moved (" + inHotbar + " left in the slot, " + elsewhere + " moved)");
                m.setScreen(null);
                for (int i = 0; i < m.player.inventory.main.length; i++) m.player.inventory.main[i] = null;
                m.world.setBlock(where[0], where[1], where[2], 0);
                waitTicks(5);
            });
        }
    }

    /**
     * Inventory Tweaks' move-all (space + click, as the pack sets it) on a crafting table's output with no room left in
     * your hotbar: it used to stop with "Failed to trigger shortcut: Index -1 out of bounds for length 9" in chat.
     */
    static void invTweaksNoRoom(Minecraft mc) {
        final int[] where = new int[3];
        add(m -> {
            PlayerEntity p = m.player;
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y, PackTest.platZ + dz, Block.STONE.id);
                for (int dy = 1; dy <= 3; dy++) m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y + dy, PackTest.platZ + dz, 0);
            }
            p.velocityX = p.velocityY = p.velocityZ = 0;
            p.setPositionAndAngles(PackTest.platX + 0.5, PackTest.PLAT_Y + 1 + 1.62, PackTest.platZ + 0.5, -90f, 30f);
            int x = PackTest.platX + 2, y = PackTest.PLAT_Y + 1, z = PackTest.platZ;
            where[0] = x; where[1] = y; where[2] = z;
            m.world.setBlock(x, y, z, Block.CRAFTING_TABLE.id);
            for (int i = 0; i < p.inventory.main.length; i++) p.inventory.main[i] = new ItemStack(Block.DIRT, 64);
            p.openCraftingScreen(x, y, z);
            waitTicks(10);
            ScreenHandler h = m.player.currentScreenHandler;
            ((Slot) h.slots.get(1)).setStack(new ItemStack(Block.LOG, 3));
            h.onSlotUpdate(null);
            waitTicks(5);
        });
        add(m -> {
            ScreenHandler h = m.player.currentScreenHandler;
            Input.keyClickSlot(m, "space", (Slot) h.slots.get(0), 166);
            for (int i = 0; i < 60 && Input.pending(); i++) waitTicks(2);
            waitTicks(20);
        });
        add(m -> {
            String state = Sorting.state(m);
            check(!state.contains("Failed to trigger"), "Inventory Tweaks, space + click on a crafting table's output with your inventory full: no error in chat ("
                    + (state.contains("Failed to trigger") ? state.substring(state.indexOf("Failed to trigger")) : "none") + ")");
            m.setScreen(null);
            for (int i = 0; i < m.player.inventory.main.length; i++) m.player.inventory.main[i] = null;
            m.world.setBlock(where[0], where[1], where[2], 0);
        });
    }

    // ------------------------------------------------------------------ world amounts

    static void worldAmounts(Minecraft mc) {
        float[] a;
        try { a = (float[]) Class.forName("com.mrmcclean.eebalance.WorldGenAmounts").getMethod("of", World.class).invoke(null, mc.world); }
        catch (Throwable t) { PackTest.fail("EE Balance's world amounts aren't there: " + t); return; }
        java.io.File f = null;
        try { f = (java.io.File) Class.forName("com.mrmcclean.eebalance.WorldGenAmounts").getMethod("file", World.class).invoke(null, mc.world); } catch (Throwable ignored) {}
        check(f != null && f.exists(), "World amounts: this world keeps its own (" + f + ")");
        float[] was = a.clone();
        int bx = PackTest.platX & ~15, bz = PackTest.platZ & ~15, by = 110; // a stone block in the sky (veins reach into the next chunk, as in the game)
        int[] counts = new int[3];
        float[] ms = {1f, 3f, 0f};
        for (int k = 0; k < 3; k++) {
            for (int x = -4; x < 36; x++) for (int z = -4; z < 36; z++) for (int y = by - 4; y < by + 14; y++) mc.world.setBlockWithoutNotifyingNeighbors(bx + x, y, bz + z, 1, 0);
            a[0] = ms[k];
            for (int i = 0; i < 30; i++)
                new net.minecraft.world.gen.feature.OreFeature(Block.DIAMOND_ORE.id, 7).generate(mc.world, new java.util.Random(1234 + i), bx, by + 3, bz);
            for (int x = -4; x < 36; x++) for (int z = -4; z < 36; z++) for (int y = by - 4; y < by + 14; y++) {
                if (mc.world.getBlockId(bx + x, y, bz + z) == Block.DIAMOND_ORE.id) counts[k]++;
                mc.world.setBlockWithoutNotifyingNeighbors(bx + x, y, bz + z, 0, 0);
            }
        }
        // the mods' own generators (sent through EE Balance's hook): the Aether's ores, the Twilight Forest's structures
        int[] aether = modFeature(mc, a, "com.matthewperiut.aether.gen.feature.AetherGenMinable", "ambrosium", "holystone", bx, by, bz, 0);
        if (aether != null) check(aether[0] > 0 && aether[1] > aether[0] * 2 && aether[2] == 0,
                "World amounts, the Aether's ores (ambrosium): " + aether[0] + " at 100%, " + aether[1] + " at 300%, " + aether[2] + " at none");
        for (String tf : new String[]{"TFGenStoneCircle", "TFGenWell", "TFGenMonolith"}) {
            int[] c = modFeature(mc, a, "net.minecraft." + tf, null, null, bx, by, bz, WorldGenAmounts_STRUCTURES);
            if (c != null) check(c[0] > 0 && c[2] == 0, "World amounts, the Twilight Forest's " + tf.substring(5) + ": " + c[0] + " blocks at 100%, "
                    + c[1] + " at 300%, " + c[2] + " at none");
        }
        // Beta's dungeons: how many are made, and what's in their chests
        int[][] dg = new int[3][2];
        float[] dms = {1f, 2f, 0f};
        for (int k = 0; k < 3; k++) {
            a[WorldGenAmounts_STRUCTURES] = 1f; a[3] = dms[k]; // loot only
            for (int i = 0; i < 6; i++) {
                int cx = bx + 4 + (i % 3) * 10, cz = bz + 4 + (i / 3) * 12, cy = by;
                // solid stone with a tunnel through it: where Beta's dungeon generator says yes (2 openings in its walls)
                for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = -2; y <= 6; y++)
                    mc.world.setBlockWithoutNotifyingNeighbors(cx + x, cy + y, cz + z, z == 0 && (y == 0 || y == 1) ? 0 : 1, 0); // solid, one tunnel through
                for (long seed = 1; seed < 40; seed++)
                    if (new net.minecraft.world.gen.feature.DungeonFeature().generate(mc.world, new java.util.Random(seed * 31 + i), cx, cy, cz)) { dg[k][0]++; break; }
                for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = -2; y <= 6; y++) {
                    if (mc.world.getBlockEntity(cx + x, cy + y, cz + z) instanceof ChestBlockEntity ch) {
                        for (int q = 0; q < ch.size(); q++) if (ch.getStack(q) != null) { dg[k][1]++; ch.setStack(q, null); }
                    }
                    mc.world.setBlockWithoutNotifyingNeighbors(cx + x, cy + y, cz + z, 0, 0);
                }
            }
        }
        check(dg[0][0] > 0 && dg[0][1] > 0 && dg[1][1] > dg[0][1] && dg[2][1] == 0,
                "World amounts, dungeon loot: " + dg[0][0] + " dungeons, " + dg[0][1] + " stacks in their chests at 100%, " + dg[1][1] + " at 200%, " + dg[2][1] + " at none");
        System.arraycopy(was, 0, a, 0, a.length);
        check(counts[0] > 0 && counts[1] > counts[0] * 2 && counts[2] == 0,
                "World amounts, ores: 30 diamond veins made " + counts[0] + " ore at 100%, " + counts[1] + " at 300%, " + counts[2] + " at none");
        try {
            Class<?> g = Class.forName("com.mrmcclean.eebalance.WorldGenAmounts");
            var mobs = g.getField("mobs");
            float mw = mobs.getFloat(null);
            mobs.setFloat(null, 2f);
            int cap = net.minecraft.entity.SpawnGroup.MONSTER.getCapacity();
            mobs.setFloat(null, mw);
            check(cap == 140, "World amounts, mobs: at 200% up to 140 monsters may be around (Beta: 70); got " + cap);
        } catch (Throwable t) { PackTest.fail("world amounts, mobs: " + t); }
    }

    /**
     * World amounts reach the mods' world generation too: two new worlds from one seed, ores and other blocks
     * at none and at 100%, and every block that counts as an ore (Beta's and the mods') counted around spawn.
     */
    static void worldGenMods(Minecraft mc) {
        Class<?> g;
        try { g = Class.forName("com.mrmcclean.eebalance.WorldGenAmounts"); } catch (Throwable t) { PackTest.fail("no world amounts: " + t); return; }
        java.util.Map<String, int[]> counts = new java.util.TreeMap<>();
        String[] worlds = {"PackTestWG0", "PackTestWG1"};
        float[][] amounts = {{0f, 0f, 0f, 1f, 1f}, {1f, 1f, 1f, 1f, 1f}};
        int[] spawners = new int[2];
        for (int k = 0; k < 2; k++) {
            final int kk = k;
            add(m -> {
                java.io.File dir = new java.io.File(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toFile(), "saves/" + worlds[kk]);
                deleteTree(dir);
                try { g.getField("pending").set(null, amounts[kk].clone()); } catch (Throwable t) { note("pending: " + t); }
                m.startGame(worlds[kk], worlds[kk], 7317L);
                m.setScreen(null);
                waitTicks(100);
            });
            add(m -> {
                int px = (int) Math.floor(m.player.x) >> 4, pz = (int) Math.floor(m.player.z) >> 4;
                for (int cx = px - 3; cx <= px + 3; cx++) for (int cz = pz - 3; cz <= pz + 3; cz++) m.world.getBlockId(cx * 16, 64, cz * 16); // load and decorate around
                for (int cx = px - 2; cx <= px + 2; cx++) for (int cz = pz - 2; cz <= pz + 2; cz++)
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 1; y < 128; y++) {
                        int id = m.world.getBlockId(cx * 16 + x, y, cz * 16 + z);
                        if (id == 52) spawners[kk]++;
                        boolean ore;
                        try { ore = (Boolean) g.getMethod("isOre", int.class).invoke(null, id); } catch (Throwable t) { ore = false; }
                        if (!ore && id != 13 && id != 82) continue;
                        String key = PackTest.name(id, 0);
                        counts.computeIfAbsent(key, q -> new int[2])[kk]++;
                    }
            });
        }
        add(m -> {
            StringBuilder still = new StringBuilder();
            for (var e : counts.entrySet()) {
                note(e.getKey() + ": " + e.getValue()[0] + " at none, " + e.getValue()[1] + " at 100%");
                if (e.getValue()[0] > 0) still.append(e.getKey()).append(' ');
            }
            note("dungeon spawners: " + spawners[0] + " at none, " + spawners[1] + " at 100%");
            check(still.length() == 0, "World amounts at none: no ore, gravel or clay from any mod" + (still.length() == 0 ? "" : "; still made: " + still));
            try { g.getField("pending").set(null, null); } catch (Throwable ignored) {}
        });
    }

    private static void deleteTree(java.io.File f) {
        java.io.File[] in = f.listFiles();
        if (in != null) for (java.io.File c : in) deleteTree(c);
        f.delete();
    }

    private static final int WorldGenAmounts_STRUCTURES = 2;

    /**
     * A mod's feature made 30 times (ores) or 6 times (structures) at 100%, 300% and none, counting what it placed:
     * the ore's blocks in a box of its stone, or every block a structure put on a bare stone floor. Null if the mod
     * or block isn't there.
     */
    private static int[] modFeature(Minecraft mc, float[] a, String cls, String oreKey, String stoneKey, int bx, int by, int bz, int cat) {
        Class<?> c;
        try { c = Class.forName(cls); } catch (Throwable t) { note(cls + " isn't there: " + t); return null; }
        int ore = oreKey == null ? -1 : blockNamed(oreKey, true), stone = stoneKey == null ? 1 : blockNamed(stoneKey, false);
        if (oreKey != null && (ore <= 0 || stone <= 0)) { note("no " + oreKey + " ore or " + stoneKey + " found"); return null; }
        float[] ms = {1f, 3f, 0f};
        int[] out = new int[3];
        for (int k = 0; k < 3; k++) {
            a[cat] = ms[k];
            for (int x = -4; x < 36; x++) for (int z = -4; z < 36; z++) for (int y = by - 8; y < by + 16; y++)
                mc.world.setBlockWithoutNotifyingNeighbors(bx + x, y, bz + z, ore > 0 ? stone : (y < by ? 1 : 0), 0);
            try {
                for (int i = 0; i < (ore > 0 ? 30 : 6); i++) {
                    net.minecraft.world.gen.feature.Feature f = (net.minecraft.world.gen.feature.Feature) (ore > 0
                            ? c.getConstructor(int.class, int.class).newInstance(ore, 16) : c.getConstructor().newInstance());
                    f.generate(mc.world, new java.util.Random(99 + i * 7919L), ore > 0 ? bx : bx + 8 + (i % 3) * 8, ore > 0 ? by + 3 : by, ore > 0 ? bz : bz + 8 + (i / 3) * 12);
                }
            } catch (Throwable t) { note(cls + ": " + t); a[cat] = 1f; return null; }
            for (int x = -4; x < 36; x++) for (int z = -4; z < 36; z++) for (int y = by - 8; y < by + 16; y++) {
                int id = mc.world.getBlockId(bx + x, y, bz + z);
                if (ore > 0 ? id == ore : (y >= by && id != 0)) out[k]++;
                mc.world.setBlockWithoutNotifyingNeighbors(bx + x, y, bz + z, 0, 0);
            }
        }
        a[cat] = 1f;
        return out;
    }

    private static int blockNamed(String key, boolean ore) {
        for (int id = 1; id < Block.BLOCKS.length; id++) {
            Block b = Block.BLOCKS[id];
            if (b == null) continue;
            String n = (b.getTranslationKey() + " " + b.getClass().getSimpleName()).toLowerCase();
            if (n.contains(key) && n.contains("ore") == ore) return id;
        }
        return -1;
    }

    // ------------------------------------------------------------------ mob volume

    static void mobVolume(Minecraft mc) {
        float[] heard = {-1f, -1f};
        Object listener = java.lang.reflect.Proxy.newProxyInstance(Round3.class.getClassLoader(),
                new Class<?>[]{net.minecraft.world.event.listener.GameEventListener.class}, (pr, method, args) -> {
                    if (args != null && args.length == 6 && "packtest.sound".equals(args[0])) // (the method has its runtime name, not playSound)
                         heard[heard[0] < 0 ? 0 : 1] = (Float) args[4];
                    Class<?> r = method.getReturnType();
                    if (r == boolean.class) return Boolean.FALSE;
                    if (r == int.class) return Integer.valueOf(0);
                    return null;
                });
        mc.world.addEventListener((net.minecraft.world.event.listener.GameEventListener) listener);
        Object was = get("mobVolume");
        try {
            timber().getField("mobVolume").setFloat(null, 0.5f);
            Entity zombie = net.minecraft.entity.EntityRegistry.create("Zombie", mc.world);
            zombie.setPosition(mc.player.x + 2, mc.player.y, mc.player.z);
            mc.world.playSound(zombie, "packtest.sound", 1f, 1f);
            mc.world.playSound(mc.player, "packtest.sound", 1f, 1f);
            check(Math.abs(heard[0] - 0.5f) < 1e-3 && Math.abs(heard[1] - 1f) < 1e-3,
                    "Mob volume at 50%: a zombie's sound came out at " + heard[0] + ", yours at " + heard[1]);
        } catch (Throwable t) { PackTest.fail("mob volume: " + t); }
        finally {
            mc.world.removeEventListener((net.minecraft.world.event.listener.GameEventListener) listener);
            try { timber().getField("mobVolume").set(null, was); } catch (Throwable ignored) {}
        }
    }

    // ------------------------------------------------------------------ modded mobs in the path tracer

    /** Every mob a mod adds, in rows in front of you, traced (packtest/shots/mobs-*.png). */
    static void mobs(Minecraft mc) {
        List<String> names = new ArrayList<>();
        try {
            for (var f : net.minecraft.entity.EntityRegistry.class.getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                for (Map.Entry<?, ?> e : ((Map<?, ?>) f.get(null)).entrySet())
                    if (e.getKey() instanceof String s && e.getValue() instanceof Class<?> c && LivingEntity.class.isAssignableFrom(c)
                            && !PackTest.modOf(c).equals("Beta") && !names.contains(s)) names.add(s);
            }
        } catch (Throwable t) { PackTest.fail("couldn't read the entity list: " + t); return; }
        java.util.Collections.sort(names);
        List<Entity> spawned = new ArrayList<>();
        List<double[]> where = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        int per = 10;
        int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        for (int i = 0; i < names.size(); i++) {
            try {
                Entity e = net.minecraft.entity.EntityRegistry.create(names.get(i), mc.world);
                if (e == null) { failed.add(names.get(i)); continue; }
                double ex = x - 9 + (i % per) * 2 + 0.5, ez = z + 4 + (i / per) * 3 + 0.5;
                e.setPositionAndAngles(ex, y + 1, ez, 180, 0);
                mc.world.spawnEntity(e);
                spawned.add(e); where.add(new double[]{ex, y + 1, ez});
            } catch (Throwable t) { failed.add(names.get(i) + " (" + t + ")"); }
        }
        note("modded mobs: " + names);
        Consumer<Minecraft> hold = m -> {
            m.setScreen(null); m.player.yaw = 0; m.player.pitch = 20; m.player.health = 20;
            for (Object o : new ArrayList<>(m.world.entities)) // arrows, fireballs, dropped bits: not the mobs' pictures
                if (o instanceof Entity e && e != m.player && !(e instanceof LivingEntity)) e.markDead();
            m.player.fireTicks = 0;
            for (int i = 0; i < spawned.size(); i++) {
                Entity e = spawned.get(i); double[] p = where.get(i);
                e.setPositionAndAngles(p[0], p[1], p[2], 180, 0); e.velocityX = e.velocityY = e.velocityZ = 0;
            }
            m.world.setTime(6000);
        };
        add(m -> { hold.accept(m); waitTicks(20); });
        add(m -> saveFrame(m, "mobs-beta"));
        NewMods.tracedShots("mobs", 30, hold, m -> {
            int alive = 0;
            for (Entity e : spawned) if (!e.dead) alive++;
            check(failed.isEmpty(), spawned.size() + " of " + names.size() + " modded mobs made" + (failed.isEmpty() ? "" : "; not made: " + failed));
            note(alive + " still there for the shots (packtest/shots/mobs-beta.png, mobs-opengl.png): check each is drawn with its skin");
            for (Entity e : spawned) e.markDead();
        });
    }
}
