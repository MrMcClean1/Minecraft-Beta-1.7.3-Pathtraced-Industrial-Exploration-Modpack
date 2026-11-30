package com.mrmcclean.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.ScreenScaler;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

import java.nio.ByteBuffer;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/**
 * Modern inventory controls (InventoryTweaks StationAPI): shift-click a crafting result crafts all it can, ctrl-click
 * one stack; and the pack's own shift-click into a furnace and a chest still loses nothing beside it. Keys are held
 * the way LWJGL reads them and the click goes through the screen's own mouseClicked, as a player's does.
 */
final class Qol {
    private Qol() {}

    static final int SHIFT = 42, CTRL = 29, LOG = 17, PLANKS = 5;

    /** Holds (or lets go of) a key as LWJGL 2's Keyboard.isKeyDown sees it. */
    static void hold(int key, boolean down) {
        try {
            java.lang.reflect.Field f = org.lwjgl.input.Keyboard.class.getDeclaredField("keyDownBuffer");
            f.setAccessible(true);
            ((ByteBuffer) f.get(null)).put(key, (byte) (down ? 1 : 0));
        } catch (Throwable t) { PackTest.fail("couldn't hold key " + key + ": " + t); }
    }

    /** A left (0) or right (1) click on a slot of the open screen, with these keys held. */
    static void click(Minecraft m, Slot slot, int button, int... keys) {
        HandledScreen hs = (HandledScreen) m.currentScreen;
        ScreenScaler s = new ScreenScaler(m.options, m.displayWidth, m.displayHeight);
        int w = field(hs, "backgroundWidth", 176), h = field(hs, "backgroundHeight", 166);
        int left = (s.getScaledWidth() - w) / 2, top = (s.getScaledHeight() - h) / 2;
        for (int k : keys) hold(k, true);
        try { ((com.mrmcclean.packtest.mixin.ScreenClickInvoker) hs).packtest$mouseClicked(left + slot.x + 8, top + slot.y + 8, button); }
        finally { for (int k : keys) hold(k, false); }
    }

    private static int field(Object o, String name, int fallback) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.getInt(o); } catch (Throwable ignored) {}
        return fallback; // (intermediary names at run time: the defaults are Beta's sizes)
    }

    static int count(PlayerEntity p, int id) {
        int n = 0;
        for (ItemStack s : p.inventory.main) if (s != null && s.itemId == id) n += s.count;
        if (p.inventory.getCursorStack() != null && p.inventory.getCursorStack().itemId == id) n += p.inventory.getCursorStack().count;
        return n;
    }

    private static void floor(Minecraft m) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y, PackTest.platZ + dz, Block.STONE.id);
            for (int dy = 1; dy <= 3; dy++) m.world.setBlock(PackTest.platX + dx, PackTest.PLAT_Y + dy, PackTest.platZ + dz, 0);
        }
        PlayerEntity p = m.player;
        p.velocityX = p.velocityY = p.velocityZ = 0;
        p.setPositionAndAngles(PackTest.platX + 0.5, PackTest.PLAT_Y + 1 + 1.62, PackTest.platZ + 0.5, -90f, 30f);
        for (int i = 0; i < p.inventory.main.length; i++) p.inventory.main[i] = null;
        p.inventory.setCursorStack(null);
    }

    static void run(Minecraft mc) {
        boolean loaded = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("inventorytweaks");
        add(m -> check(loaded, "InventoryTweaks StationAPI is loaded"));
        craft("shift-click", 20, new int[]{SHIFT}, 80, 0);  // every log made into planks
        craft("ctrl-click", 20, new int[]{CTRL}, 64, 4);   // one stack of planks, the rest of the logs left
        into("furnace", Block.FURNACE.id);
        into("chest", Block.CHEST.id);
    }

    /** Logs in the crafting table's grid, the result clicked with keys held: planks made and logs left as expected. */
    private static void craft(String how, int logs, int[] keys, int planks, int left) {
        int[] at = new int[3];
        add(m -> {
            floor(m);
            at[0] = PackTest.platX + 2; at[1] = PackTest.PLAT_Y + 1; at[2] = PackTest.platZ;
            m.world.setBlock(at[0], at[1], at[2], Block.CRAFTING_TABLE.id);
            m.player.openCraftingScreen(at[0], at[1], at[2]);
            waitTicks(10);
        });
        add(m -> {
            if (!(m.currentScreen instanceof HandledScreen)) { PackTest.fail(how + " crafting: the crafting table's screen didn't open (" + m.currentScreen + ")"); return; }
            ScreenHandler h = m.player.currentScreenHandler;
            ((Slot) h.slots.get(1)).setStack(new ItemStack(LOG, logs, 0));
            waitTicks(4);
        });
        add(m -> {
            if (!(m.currentScreen instanceof HandledScreen)) return;
            ScreenHandler h = m.player.currentScreenHandler;
            Slot result = (Slot) h.slots.get(0);
            if (!result.hasStack()) { PackTest.fail(how + " crafting: no planks in the result slot for the logs"); return; }
            click(m, result, 0, keys);
            waitTicks(10);
        });
        add(m -> {
            ScreenHandler h = m.player.currentScreenHandler;
            ItemStack grid = h == null || h.slots.size() < 2 ? null : ((Slot) h.slots.get(1)).getStack();
            int got = count(m.player, PLANKS), rest = grid == null ? 0 : grid.count;
            check(got == planks && rest == left, how + " on the crafting result: " + got + " planks made (want " + planks + "), " + rest + " logs left in the grid (want " + left + ")");
            if (h != null && h.slots.size() > 1) ((Slot) h.slots.get(1)).setStack(null); // (left in the grid they'd drop and be picked up in the next check)
            m.player.closeHandledScreen();
            waitTicks(4);
        });
    }

    /** Shift-click 20 logs from the hotbar into a furnace or chest: all of them go in, none lost. */
    private static void into(String what, int block) {
        int[] at = new int[3];
        add(m -> {
            floor(m);
            at[0] = PackTest.platX + 2; at[1] = PackTest.PLAT_Y + 1; at[2] = PackTest.platZ;
            m.world.setBlock(at[0], at[1], at[2], block);
            m.player.inventory.main[4] = new ItemStack(LOG, 20, 0);
            if (block == Block.CHEST.id) m.player.openChestScreen((ChestBlockEntity) m.world.getBlockEntity(at[0], at[1], at[2]));
            else m.player.openFurnaceScreen((FurnaceBlockEntity) m.world.getBlockEntity(at[0], at[1], at[2]));
            waitTicks(10);
        });
        add(m -> {
            if (!(m.currentScreen instanceof HandledScreen)) { PackTest.fail("shift-click into a " + what + ": its screen didn't open"); return; }
            Slot hot = null;
            for (Object o : m.player.currentScreenHandler.slots) { Slot s = (Slot) o; if (s.getStack() != null && s.getStack() == m.player.inventory.main[4]) hot = s; }
            if (hot == null) { PackTest.fail("shift-click into a " + what + ": the logs' slot isn't on the screen"); return; }
            click(m, hot, 0, SHIFT);
            waitTicks(10);
        });
        add(m -> {
            int inBlock = 0;
            var be = m.world.getBlockEntity(at[0], at[1], at[2]);
            if (be instanceof net.minecraft.inventory.Inventory inv)
                for (int q = 0; q < inv.size(); q++) if (inv.getStack(q) != null && inv.getStack(q).itemId == LOG) inBlock += inv.getStack(q).count;
            int mine = count(m.player, LOG);
            note(what + ": " + inBlock + " logs in it, " + mine + " still with you");
            check(inBlock == 20 && mine == 0, "shift-click moves 20 logs into a " + what + " and loses none (" + inBlock + " in, " + mine + " left)");
            m.player.closeHandledScreen();
            waitTicks(4);
        });
    }
}
