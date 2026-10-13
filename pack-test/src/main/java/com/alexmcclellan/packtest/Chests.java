package com.alexmcclellan.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;

import java.util.List;

import static com.alexmcclellan.packtest.PackTest.check;
import static com.alexmcclellan.packtest.PackTest.name;
import static com.alexmcclellan.packtest.PackTest.note;

/** Iron Chest: each chest places, holds more than a wooden chest, opens its screen; the upgrade items exist. */
final class Chests {
    private Chests() {}

    static void ironChests(Minecraft mc) {
        List<Integer> blocks = PackTest.blocksFrom("iron-chest");
        List<Integer> items = PackTest.itemsFrom("iron-chest");
        check(!blocks.isEmpty(), "Iron Chest's blocks are registered (" + blocks.size() + " blocks, " + items.size() + " items)");
        for (int id : items) if (!(Item.ITEMS[id] instanceof net.minecraft.item.BlockItem)) note("item: " + name(id, 0));
        int[] p = PackTest.spot(mc);
        for (int id : blocks) {
            Block b = Block.BLOCKS[id];
            for (int meta = 0; meta < 16; meta++) {
                if (meta > 0 && !(Item.ITEMS[id] != null && Item.ITEMS[id].hasSubtypes())) break;
                mc.world.setBlockWithoutNotifyingNeighbors(p[0], p[1] - 1, p[2], 1, 0);
                mc.world.setBlock(p[0], p[1], p[2], id, meta);
                BlockEntity be = mc.world.getBlockEntity(p[0], p[1], p[2]);
                if (be == null && meta > 0) { PackTest.clear(mc.world, p[0], p[1], p[2]); break; } // no such kind
                int size = be instanceof Inventory inv ? inv.size() : -1;
                String what = name(id, meta);
                check(size > 27, what + " places with a bigger inventory than a wooden chest (" + size + " slots)");
                try {
                    b.onUse(mc.world, p[0], p[1], p[2], mc.player);
                    check(mc.currentScreen != null && mc.player.currentScreenHandler != mc.player.playerScreenHandler,
                            what + " opens its chest screen (" + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()) + ")");
                } finally {
                    mc.player.closeHandledScreen();
                    mc.setScreen(null);
                    PackTest.clear(mc.world, p[0], p[1], p[2]);
                    PackTest.clear(mc.world, p[0], p[1] - 1, p[2]);
                }
            }
        }
    }
}
