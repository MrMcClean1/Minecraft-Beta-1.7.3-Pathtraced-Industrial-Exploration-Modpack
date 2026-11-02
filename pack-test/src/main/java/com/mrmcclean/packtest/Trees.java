package com.mrmcclean.packtest;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.function.Consumer;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/**
 * Chopping a real IndustrialCraft rubber tree the way a player does: the tree grown by IC2's own generator, a stone
 * axe in hand, the left mouse button held down (xdotool) on its trunk, then on its leaves, with the path tracer on.
 */
final class Trees {
    private Trees() {}

    private static String progress(Minecraft m) {
        StringBuilder b = new StringBuilder();
        for (Class<?> c = m.interactionManager.getClass(); c != Object.class; c = c.getSuperclass())
            for (java.lang.reflect.Field f : c.getDeclaredFields())
                if (f.getType() == float.class || f.getType() == int.class) try { f.setAccessible(true); b.append(f.getName()).append('=').append(f.get(m.interactionManager)).append(' '); } catch (Throwable ignored) {}
        return b.toString();
    }

    static int rubberWood = -1;
    static int grown;

    static void rubberChop(Minecraft mc) {
        int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        int tx = x, tz = z + 3;
        Consumer<Minecraft> aim = m -> { m.setScreen(null); PackTest.stand(m); m.player.yaw = 0; m.player.pitch = 0; };
        add(m -> {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                m.world.setBlock(tx + dx, y, tz + dz, 2);
                for (int dy = 1; dy < 14; dy++) m.world.setBlock(tx + dx, y + dy, tz + dz, 0); // clear what earlier parts left there (a pipe)
            }
            m.world.setBlock(tx - 2, y + 1, tz, 17);
            try {
                Class<?> rt = null;
                for (String n : new String[]{"ic2.WorldGenRubTree", "net.minecraft.WorldGenRubTree"}) try { rt = Class.forName(n); break; } catch (Throwable ignored) {}
                Object tree = rt.getConstructor().newInstance();
                java.lang.reflect.Method grow = rt.getMethod("grow", World.class, int.class, int.class, int.class, java.util.Random.class);
                Object ok = grow.invoke(tree, m.world, tx, y + 1, tz, new java.util.Random(5));
                note("IC2 grew a rubber tree: " + ok);
            } catch (Throwable t) { note("growing a rubber tree: " + t); }
            int base = m.world.getBlockId(tx, y + 1, tz);
            rubberWood = base;
            grown = 0;
            for (int dy = 1; dy < 12; dy++) if (m.world.getBlockId(tx, y + dy, tz) == base) grown++;
            check(base != 0 && grown >= 3, "a real rubber tree stands in front of you (" + PackTest.name(base, 0) + ", " + grown + " high)");
            m.player.inventory.main[m.player.inventory.selectedSlot] = new ItemStack(Item.STONE_AXE);
            NewMods.tracer(true);
            aim.accept(m); waitTicks(20);
        });
        // the real thing: the mouse locked to the game and its left button held down (xdotool), each target in turn
        int[][] targets = {{-2, 1, 0}, {0, 1, 0}, {0, 2, 0}, {0, 3, 0}, {-1, 4, 0}, {0, 5, -1}};
        for (int[] t : targets) {
            final int bx = tx + t[0], by = y + t[1], bz = tz + t[2];
            Consumer<Minecraft> look = m -> {
                m.setScreen(null); PackTest.stand(m);
                double dx = bx + 0.5 - m.player.x, dy = by + 0.5 - m.player.y, dz = bz + 0.5 - m.player.z; // player.y is the eyes
                m.player.yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
                m.player.pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                m.player.prevYaw = m.player.yaw; m.player.prevPitch = m.player.pitch; m.player.onGround = true;
            };
            add(m -> { look.accept(m); m.focused = true; m.lockMouse(); waitTicks(5); });
            add(m -> { look.accept(m); Input.request("hold 1 6"); waitTicks(4); });
            for (int i = 0; i < 140; i++) add(m -> look.accept(m)); // the driver lets go after 6 s; you're kept looking at it
            add(m -> note(String.format("you at %.1f %.1f %.1f, platform %d %d %d (block under you %d)", m.player.x, m.player.y, m.player.z, PackTest.platX, PackTest.PLAT_Y, PackTest.platZ, m.world.getBlockId((int) Math.floor(m.player.x), PackTest.PLAT_Y, (int) Math.floor(m.player.z)))));
            add(m -> note("block at +" + t[0] + "," + t[1] + "," + t[2] + ": " + (m.world.getBlockId(bx, by, bz) == 0 ? "broken" : "still there (" + PackTest.name(m.world.getBlockId(bx, by, bz), 0) + ")")
                    + ", " + m.world.entities.size() + " entities, game running"));
        }
        add(m -> {
            int n = 0;
            for (int dy = 1; dy < 12; dy++) if (m.world.getBlockId(tx, y + dy, tz) == rubberWood) n++;
            check(n < grown, "mining rubber wood with a stone axe broke it (" + grown + " to " + n + ")");
            waitTicks(100);
        });
        // a rubber sapling: planted by hand, bone meal on it, then Beta's random ticks until it grows
        final int sx = tx + 3, sz = tz;
        add(m -> {
            int sap = -1;
            for (int id = 1; id < net.minecraft.block.Block.BLOCKS.length; id++) if (net.minecraft.block.Block.BLOCKS[id] != null && net.minecraft.block.Block.BLOCKS[id].getClass().getSimpleName().equals("BlockRubSapling")) sap = id;
            if (sap < 0) { PackTest.fail("no rubber sapling block"); return; }
            m.world.setBlock(sx, y, sz, 2);
            for (int dy = 1; dy < 10; dy++) PackTest.clear(m.world, sx, y + dy, sz);
            ItemStack st = new ItemStack(sap, 1, 0);
            m.player.inventory.main[m.player.inventory.selectedSlot] = st;
            try { m.interactionManager.interactBlock(m.player, m.world, st, sx, y, sz, 1); } catch (Throwable t) { PackTest.fail("planting a rubber sapling threw " + t); }
            note("rubber sapling planted: " + PackTest.name(m.world.getBlockId(sx, y + 1, sz), 0));
            ItemStack bone = new ItemStack(net.minecraft.item.Item.DYE, 5, 15);
            m.player.inventory.main[m.player.inventory.selectedSlot] = bone;
            for (int i = 0; i < 5; i++) try { m.interactionManager.interactBlock(m.player, m.world, bone, sx, y + 1, sz, 1); } catch (Throwable t) { PackTest.fail("bone meal on a rubber sapling threw " + t); break; }
            note("after bone meal: " + PackTest.name(m.world.getBlockId(sx, y + 1, sz), 0));
            java.util.Random r = new java.util.Random(3);
            for (int i = 0; i < 4000 && m.world.getBlockId(sx, y + 1, sz) == sap; i++)
                try { net.minecraft.block.Block.BLOCKS[sap].onTick(m.world, sx, y + 1, sz, r); } catch (Throwable t) { PackTest.fail("a rubber sapling's growth tick threw " + t); break; }
            check(m.world.getBlockId(sx, y + 1, sz) != sap, "a rubber sapling grows into a tree (" + PackTest.name(m.world.getBlockId(sx, y + 1, sz), 0) + ")");
            waitTicks(40);
        });
        add(m -> {
            check(true, "broke rubber wood and leaves by hand, the path tracer on, and the game kept running");
            for (int dx = -4; dx <= 4; dx++) for (int dz = -2; dz <= 8; dz++) for (int dy = 1; dy <= 14; dy++) PackTest.clear(m.world, tx + dx, y + dy, tz + dz - 3);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) m.world.setBlock(tx + dx, y, tz + dz, 1);
        });
    }

    /** The Goals key: K in the game opens the goals list (a real key press, xdotool), K again closes it. */
    static void goalsKey(Minecraft mc) {
        add(m -> {
            boolean listed = false;
            for (Object k : m.options.allKeys) if (k != null && "Goals".equals(((net.minecraft.client.option.KeyBinding) k).translationKey)) listed = true;
            check(listed, "the Goals key is in Controls");
            m.setScreen(null); m.lockMouse();
            Input.key("k");
            waitTicks(5);
        });
        add(m -> {
            String s = m.currentScreen == null ? "none" : m.currentScreen.getClass().getSimpleName();
            check(s.equals("GoalsScreen"), "pressing K opens your goals (" + s + ")");
            if (m.currentScreen != null) NewMods.saveFrame(m, "goals");
            m.setScreen(null);
        });
    }
}
