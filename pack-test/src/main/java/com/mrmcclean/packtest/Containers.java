package com.mrmcclean.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

import java.util.ArrayList;
import java.util.List;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/**
 * Every block with an inventory screen in the pack: placed, opened by a right click, and a stack shift-clicked in from
 * your hotbar and back out (shiftall). And which way each block that turns faces when you place it (facing).
 */
final class Containers {
    private Containers() {}

    static List<Integer> entityBlocks() {
        List<Integer> out = new ArrayList<>();
        for (int id = 1; id < Block.BLOCKS.length; id++) if (Block.BLOCKS[id] instanceof BlockWithEntity) out.add(id);
        return out;
    }

    private static int[] floorAndSpot(Minecraft m) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y, PackTest.platZ + dz, Block.STONE.id);
            for (int dy = 1; dy <= 3; dy++) PackTest.clear(m.world, PackTest.platX + dx, PackTest.PLAT_Y + dy, PackTest.platZ + dz);
        }
        return new int[]{PackTest.platX, PackTest.PLAT_Y + 1, PackTest.platZ + 2};
    }

    private static Object inv(Slot s) {
        for (Class<?> c = Slot.class; ; ) {
            for (var f : c.getDeclaredFields()) if (net.minecraft.inventory.Inventory.class.isAssignableFrom(f.getType())) try { f.setAccessible(true); return f.get(s); } catch (Throwable ignored) {}
            return null;
        }
    }

    private static String quickMoveOwner(ScreenHandler h) {
        for (Class<?> c = h.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (c == ScreenHandler.class) return "none (ScreenHandler's: EE Balance's shift-click)";
            for (var md : c.getDeclaredMethods())
                if (md.getParameterCount() == 1 && md.getParameterTypes()[0] == int.class && md.getReturnType() == ItemStack.class) return c.getSimpleName() + "'s own";
        }
        return "?";
    }

    static net.minecraft.item.Item itemOf(int id) {
        try { return ((net.modificationstation.stationapi.api.block.StationFlatteningBlock) Block.BLOCKS[id]).asItem(); } catch (Throwable t) { return null; }
    }

    static int ok, bad, opened;

    static void shiftAll(Minecraft mc) {
        ok = bad = opened = 0;
        List<Integer> ids = entityBlocks();
        note(ids.size() + " blocks with a block entity");
        for (int id : ids) {
            final int[] at = new int[3];
            add(m -> {
                int[] s = floorAndSpot(m);
                at[0] = s[0]; at[1] = s[1]; at[2] = s[2];
                PlayerEntity p = m.player;
                if (p.currentScreenHandler != p.playerScreenHandler) m.player.closeHandledScreen();
                m.setScreen(null);
                try {
                    m.world.setBlock(at[0], at[1], at[2], id);
                    for (int i = 0; i < p.inventory.main.length; i++) p.inventory.main[i] = null;
                    m.interactionManager.interactBlock(p, m.world, null, at[0], at[1], at[2], 2);
                } catch (Throwable t) { note(PackTest.name(id, 0) + ": right click threw " + t); }
                waitTicks(3);
            });
            add(m -> {
                PlayerEntity p = m.player;
                ScreenHandler h = p.currentScreenHandler;
                if (h == null || h == p.playerScreenHandler) { m.world.setBlock(at[0], at[1], at[2], 0); return; } // no inventory screen
                opened++;
                String what = PackTest.name(id, 0) + " (" + h.getClass().getSimpleName() + ", quickMove: " + quickMoveOwner(h) + ")";
                try {
                    int theirs = 0, firstMine = -1;
                    for (int i = 0; i < h.slots.size(); i++) { if (inv((Slot) h.slots.get(i)) instanceof PlayerInventory) { if (firstMine < 0) firstMine = i; } else theirs++; }
                    if (theirs == 0 || firstMine < 0) { note(what + ": no slots of its own"); m.player.closeHandledScreen(); return; }
                    // try a few kinds of thing: one of them should go in (a furnace's fuel, a machine's ore, a chest anything)
                    ItemStack[] tries = {new ItemStack(Block.IRON_ORE, 10), new ItemStack(Block.COBBLESTONE, 10), new ItemStack(net.minecraft.item.Item.COAL, 10), new ItemStack(net.minecraft.item.Item.REDSTONE, 10), new ItemStack(net.minecraft.item.Item.IRON_INGOT, 10)};
                    String result = null;
                    for (Object o : h.slots) { Slot s = (Slot) o; if (!(inv(s) instanceof PlayerInventory) && s.hasStack()) s.setStack(null); } // empty (a chute picks up items lying around)
                    for (ItemStack t : tries) {
                        for (int i = 0; i < p.inventory.main.length; i++) p.inventory.main[i] = null;
                        p.inventory.main[3] = t.copy();
                        int hot = -1;
                        for (int i = 0; i < h.slots.size(); i++) { Slot s = (Slot) h.slots.get(i); if (inv(s) instanceof PlayerInventory && s.getStack() == p.inventory.main[3]) hot = i; }
                        if (hot < 0) { result = "your hotbar isn't on its screen"; break; }
                        m.interactionManager.clickSlot(h.syncId, hot, 0, true, p);
                        int inIt = -1;
                        for (int i = 0; i < h.slots.size(); i++) { Slot s = (Slot) h.slots.get(i); if (!(inv(s) instanceof PlayerInventory) && s.getStack() != null && s.getStack().itemId == t.itemId) inIt = i; }
                        if (inIt < 0) continue;
                        m.interactionManager.clickSlot(h.syncId, inIt, 0, true, p);
                        Slot back = (Slot) h.slots.get(inIt);
                        int have = 0;
                        for (ItemStack s : p.inventory.main) if (s != null && s.itemId == t.itemId) have += s.count;
                        int left = 0;
                        for (Object o : h.slots) { Slot s = (Slot) o; if (!(inv(s) instanceof PlayerInventory) && s.getStack() != null && s.getStack().itemId == t.itemId) left += s.getStack().count; }
                        if (back.getStack() == null && have + left < t.count) { result = "in, then " + (t.count - have - left) + " of " + t.count + " LOST taking it back out"; break; }
                        result = (back.getStack() == null ? "in and back out" : "in, but not back out") + " (" + PackTest.name(t.itemId, 0).replaceAll(" \\[.*", "") + ", slot " + inIt + ", " + have + " back with you)";
                        if (back.getStack() != null) { back.setStack(null); }
                        break;
                    }
                    boolean takes = false;
                    for (ItemStack t : tries) for (Object o : h.slots) { Slot s = (Slot) o; if (!(inv(s) instanceof PlayerInventory)) try { if (s.canInsert(t)) takes = true; } catch (Throwable ignored) {} }
                    if (result == null && !takes) { note(what + ": its slots take only their own things (none of iron ore, cobblestone, coal, redstone, iron ingot)"); m.player.closeHandledScreen(); m.setScreen(null); m.world.setBlock(at[0], at[1], at[2], 0); return; }
                    if (result == null) result = "nothing went in (iron ore, cobblestone, coal, redstone, iron ingot)";
                    boolean good = result.startsWith("in and back");
                    if (good) ok++; else bad++;
                    report(good, what + ": " + result);
                } catch (Throwable t) { bad++; report(false, what + ": threw " + t); PackTest.LOG.error("shift-click " + what, t); }
                for (int i = 0; i < p.inventory.main.length; i++) p.inventory.main[i] = null;
                m.player.closeHandledScreen();
                m.setScreen(null);
                m.world.setBlock(at[0], at[1], at[2], 0);
            });
        }
        add(m -> check(bad == 0, "shift-click worked in " + ok + " of " + opened + " inventory screens"));
    }

    private static void report(boolean good, String line) {
        if (good) note(line); else PackTest.report.append("  PROBLEM ").append(line).append('\n');
    }

    // ------------------------------------------------------------------ facing

    /** Beta's furnace rule: the front faces you. Player looking +z (yaw 0) -> front on the -z side (2), and so on. */
    private static final int[] YAWS = {0, 90, 180, 270};
    private static final int[] FRONT = {2, 5, 3, 4};

    static void facing(Minecraft mc) {
        List<Integer> ids = new ArrayList<>();
        for (int id : entityBlocks()) if (itemOf(id) != null) ids.add(id);
        ids.add(0, Block.FURNACE.id);
        for (int id : ids) {
            final String[] got = new String[4];
            for (int k = 0; k < 4; k++) {
                final int kk = k;
                add(m -> {
                    int[] s = floorAndSpot(m);
                    PlayerEntity p = m.player;
                    m.setScreen(null);
                    p.yaw = YAWS[kk]; p.prevYaw = p.yaw; p.pitch = 30;
                    // the spot in front of you: yaw 0 looks +z
                    int[][] d = {{0, 2}, {-2, 0}, {0, -2}, {2, 0}};
                    int x = PackTest.platX + d[kk][0], y = PackTest.PLAT_Y + 1, z = PackTest.platZ + d[kk][1];
                    for (int i = 0; i < p.inventory.main.length; i++) p.inventory.main[i] = null;
                    ItemStack st = new ItemStack(itemOf(id), 1, 0);
                    p.inventory.main[p.inventory.selectedSlot] = st;
                    try {
                        m.interactionManager.interactBlock(p, m.world, st, x, y - 1, z, 1);
                        if (m.world.getBlockId(x, y, z) != id) { got[kk] = "not placed"; return; }
                        got[kk] = facingOf(m, x, y, z);
                    } catch (Throwable t) { got[kk] = "threw " + t; }
                    if (p.currentScreenHandler != p.playerScreenHandler) m.player.closeHandledScreen();
                    if (kk == 0 && (id == Block.FURNACE.id || PackTest.name(id, 0).toLowerCase().contains("chest"))) { waitTicks(10); }
                });
                if (kk == 0) add(m -> { if (got[0] != null && !got[0].equals("not placed")) { m.player.yaw = 0; m.player.pitch = 30; NewMods.saveFrame(m, "facing-" + id); } });
                add(m -> {
                    int[][] d = {{0, 2}, {-2, 0}, {0, -2}, {2, 0}};
                    PackTest.clear(m.world, PackTest.platX + d[kk][0], PackTest.PLAT_Y + 1, PackTest.platZ + d[kk][1]);
                });
            }
            add(m -> {
                boolean any = false; StringBuilder b = new StringBuilder();
                for (int k = 0; k < 4; k++) { b.append(k == 0 ? "" : ", ").append("facing ").append(new String[]{"S", "W", "N", "E"}[k]).append(": ").append(got[k]); if (got[k] != null && !got[k].equals("not placed")) any = true; }
                if (!any) return;
                // the rule: the value found for each yaw should be Beta's front side for it (2,5,3,4), or the same throughout (doesn't turn)
                String verdict = verdict(got);
                String line = PackTest.name(id, 0) + ": " + b + " -> " + verdict;
                if (verdict.startsWith("faces away") || verdict.startsWith("turned")) PackTest.report.append("  PROBLEM ").append(line).append('\n');
                else note(line);
            });
        }
    }

    private static String verdict(String[] got) {
        // each got[k] is "name=value; name=value"; find a field whose values follow the front rule or its opposite
        String[] first = got[0] == null ? new String[0] : got[0].split("; ");
        for (String f : first) {
            int eq = f.indexOf('='); if (eq < 0) continue;
            String name = f.substring(0, eq);
            int[] v = new int[4]; boolean all = true;
            for (int k = 0; k < 4; k++) {
                Integer val = null;
                if (got[k] != null) for (String g : got[k].split("; ")) if (g.startsWith(name + "=")) try { val = Integer.parseInt(g.substring(eq + 1)); } catch (Exception ignored) {}
                if (val == null) { all = false; break; }
                v[k] = val;
            }
            if (!all) continue;
            if (v[0] == v[1] && v[1] == v[2] && v[2] == v[3]) continue;
            boolean front = true, away = true, side = true;
            int[] opp = {3, 4, 2, 5};
            for (int k = 0; k < 4; k++) { front &= v[k] == FRONT[k]; away &= v[k] == opp[k]; }
            if (front) return "faces you (" + name + ")";
            if (away) return "faces away from you (" + name + ")";
            return "turned, but not Beta's way (" + name + " " + java.util.Arrays.toString(v) + "): check its picture";
        }
        return "doesn't turn (or keeps it somewhere else): check its picture";
    }

    /** The block's metadata and any number field of its block entity whose name says which way it faces. */
    private static String facingOf(Minecraft m, int x, int y, int z) {
        StringBuilder b = new StringBuilder("meta=" + m.world.getBlockMeta(x, y, z));
        BlockEntity be = m.world.getBlockEntity(x, y, z);
        if (be != null)
            for (Class<?> c = be.getClass(); c != null && c != BlockEntity.class && c != Object.class; c = c.getSuperclass())
                for (var f : c.getDeclaredFields()) {
                    String n = f.getName().toLowerCase();
                    if (!(n.contains("facing") || n.contains("direction") || n.contains("rotation") || n.contains("front") || n.contains("orient"))) continue;
                    if (!(f.getType() == int.class || f.getType() == short.class || f.getType() == byte.class)) continue;
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    try { f.setAccessible(true); b.append("; ").append(f.getName()).append('=').append(((Number) f.get(be)).intValue()); } catch (Throwable ignored) {}
                }
        return b.toString();
    }

    /**
     * Iron, gold and diamond chests and an IC2 machine placed while you look south, west, north and east (a row, fronts
     * should face where you stood: north, east, south, west), seen from the north and from the south, by Beta and
     * traced: packtest/shots/rowfacing-*.png.
     */
    static void rowFacing(Minecraft mc) {
        int[] ids = new int[0];
        List<Integer> l = new ArrayList<>();
        for (int id : entityBlocks()) { String n = PackTest.name(id, 0); if (n.contains("IronChestBlock") || n.contains("BlockMachine IndustrialCraft") || n.startsWith("Furnace")) l.add(id); }
        final List<Integer> blocks = l;
        add(m -> {
            for (int dx = -9; dx <= 9; dx++) for (int dz = -3; dz <= 12; dz++) {
                m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y, PackTest.platZ + dz, Block.STONE.id);
                for (int dy = 1; dy <= 4; dy++) PackTest.clear(m.world, PackTest.platX + dx, PackTest.PLAT_Y + dy, PackTest.platZ + dz);
            }
            PlayerEntity p = m.player;
            int[] yaws = {0, 90, 180, 270};
            for (int b = 0; b < blocks.size(); b++) for (int k = 0; k < 4; k++) {
                int x = PackTest.platX - 8 + k * 2 + (b % 2) * 9, z = PackTest.platZ + 3 + (b / 2) * 3;
                p.yaw = yaws[k]; p.prevYaw = p.yaw;
                ItemStack st = new ItemStack(itemOf(blocks.get(b)), 1, PackTest.name(blocks.get(b), 0).contains("BlockMachine ") ? 1 : 0); // IC2: an iron furnace
                p.inventory.main[p.inventory.selectedSlot] = st;
                try { m.interactionManager.interactBlock(p, m.world, st, x, PackTest.PLAT_Y, z, 1); } catch (Throwable t) { note("placing " + PackTest.name(blocks.get(b), 0) + ": " + t); }
                if (m.world.getBlockId(x, PackTest.PLAT_Y + 1, z) != blocks.get(b)) note("not placed: " + PackTest.name(blocks.get(b), 0));
            }
            p.inventory.main[p.inventory.selectedSlot] = null;
            for (int b = 0; b < blocks.size(); b++) note("row " + (b / 2 + 1) + (b % 2 == 0 ? " left" : " right") + ": " + PackTest.name(blocks.get(b), 0) + " (placed looking S, W, N, E: fronts should face N, E, S, W)");
            waitTicks(10);
        });
        java.util.function.Consumer<Minecraft> fromNorth = m -> { m.setScreen(null); m.player.setPositionAndAngles(PackTest.platX + 0.5, PackTest.PLAT_Y + 4.5, PackTest.platZ - 2.5, 0, 35); };
        java.util.function.Consumer<Minecraft> fromSouth = m -> { m.setScreen(null); m.player.setPositionAndAngles(PackTest.platX + 0.5, PackTest.PLAT_Y + 4.5, PackTest.platZ + 14.5, 180, 35); };
        for (int i = 0; i < 10; i++) add(m -> { fromNorth.accept(m); waitTicks(2); });
        add(m -> { fromNorth.accept(m); NewMods.saveFrame(m, "rowfacing-north-beta"); });
        NewMods.tracedShots("rowfacing-north", 25, fromNorth, m -> {});
        add(m -> { NewMods.tracer(false); fromSouth.accept(m); waitTicks(2); });
        for (int i = 0; i < 10; i++) add(m -> { fromSouth.accept(m); waitTicks(2); });
        add(m -> { fromSouth.accept(m); NewMods.saveFrame(m, "rowfacing-south-beta"); });
        NewMods.tracedShots("rowfacing-south", 25, fromSouth, m -> { NewMods.tracer(false); check(true, "rows of placed blocks drawn from the north and the south (packtest/shots/rowfacing-*.png)"); });
    }
}
