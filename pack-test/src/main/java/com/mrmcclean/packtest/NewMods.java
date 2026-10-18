package com.mrmcclean.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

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
            var f = Class.forName("com.mrmcclean.eebalance.Extras").getField("newWorldPreset");
            if (set >= 0) f.setInt(null, set);
            return f.getInt(null);
        } catch (Throwable t) { return -99; }
    }

    /** No two controls on one key (the game's own, the mods' through ModLoader, and Rei's Minimap's own key file). */
    static void sharedKeys(Minecraft mc) {
        Map<String, List<String>> byKey = new java.util.TreeMap<>();
        for (net.minecraft.client.option.KeyBinding k : mc.options.allKeys) {
            if ("Liquid Jump".equals(k.translationKey)) continue; // the Aether's jump in liquids: meant to be the jump key
            byKey.computeIfAbsent(org.lwjgl.input.Keyboard.getKeyName(k.code), x -> new ArrayList<>()).add(k.translationKey);
        }
        java.io.File rei = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("mods/rei_minimap/keyconfig.txt").toFile();
        if (rei.isFile()) try {
            for (String line : java.nio.file.Files.readAllLines(rei.toPath())) {
                int c = line.indexOf(": ");
                if (c < 0 || line.endsWith(": None")) continue;
                byKey.computeIfAbsent(line.substring(c + 2).trim(), x -> new ArrayList<>()).add("Rei's Minimap " + line.substring(0, c));
            }
        } catch (java.io.IOException e) { note("Rei's Minimap keys: " + e); }
        List<String> shared = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : byKey.entrySet()) if (e.getValue().size() > 1) shared.add(e.getKey() + " " + e.getValue());
        check(shared.isEmpty(), "no two controls share a key (" + byKey.size() + " keys in use" + (shared.isEmpty() ? "" : "; shared: " + shared) + ")");
    }

    /** Block Helper's FontFixer and "new version" chat lines are left out (EE Balance). */
    static void quietChat(Minecraft mc) {
        List<String> texts = new ArrayList<>();
        try {
            for (java.lang.reflect.Field f : mc.inGameHud.getClass().getDeclaredFields())
                if (List.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    for (Object l : (List<?>) f.get(mc.inGameHud)) texts.add(((net.minecraft.client.gui.hud.ChatHudLine) l).text);
                    break;
                }
        } catch (Throwable t) { note("chat: " + t); }
        List<String> nags = new ArrayList<>();
        for (String t : texts) if (t.contains("FontFixer") || t.contains("New version available")) nags.add(t);
        check(nags.isEmpty(), "no Block Helper FontFixer or new-version lines in chat (" + texts.size() + " chat lines" + (nags.isEmpty() ? "" : ": " + nags) + ")");
    }

    /**
     * MineFactory Reloaded's conveyor and harvester faces move (EE Balance adds their animations) and the grass block's
     * top is grass, not conveyor stripes (what the animations painted over before). Screenshots a second apart.
     */
    static void mineFactoryFaces(Minecraft mc) {
        List<Integer> blocks = PackTest.blocksFrom("minefactory");
        if (!check(!blocks.isEmpty(), "MineFactory Reloaded's blocks are registered (" + blocks + ")")) return;
        int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        for (int dx = -3; dx <= 3; dx++) for (int dz = 1; dz <= 4; dz++) mc.world.setBlock(x + dx, y, z + dz, 2, 0);
        mc.world.setBlock(x, y + 1, z + 2, blocks.get(0), 0); // the conveyor, right in front of you
        int dx = -3;
        for (int id : blocks.subList(1, blocks.size())) { mc.world.setBlock(x + dx, y, z + 4, id, 0); dx += 3; }
        add(m -> { m.player.yaw = 0; m.player.pitch = 35; waitTicks(40); });
        add(m -> { m.player.yaw = 0; m.player.pitch = 35; waitTicks(5); });
        add(m -> { saveFrame(m, "minefactory-1"); m.player.yaw = 0; m.player.pitch = 35; });
        add(m -> { m.player.yaw = 0; m.player.pitch = 35; waitTicks(15); });
        add(m -> { m.player.yaw = 0; m.player.pitch = 35; waitTicks(5); });
        add(m -> { saveFrame(m, "minefactory-2"); });
        add(m -> {
            int n = 0;
            try {
                for (Object a : (Iterable<?>) Class.forName("io.github.fabriccompatibilitylayers.modloader.stapi.client.ClientModLoaderEvents")
                        .getField("DYNAMIC_TEXTURES").get(null)) if (a.getClass().getSimpleName().equals("TextureFrameAnimFX")) n++;
            } catch (Throwable t) { note("animations: " + t); }
            check(n == 3, "MineFactory's 3 face animations are added (" + n + "); packtest/shots/minefactory-1.png and -2.png show the moving belt and grass tops");
            for (int ex = -3; ex <= 3; ex++) for (int ez = 1; ez <= 4; ez++) m.world.setBlock(x + ex, y, z + ez, 1, 0);
            PackTest.clear(m.world, x, y + 1, z + 2);
            m.player.pitch = 0;
        });
    }

    /** The last frame the game drew, to packtest/shots/<name>.png (read in the game itself, so it's the frame it drew). */
    static void saveFrame(Minecraft mc, String name) {
        try {
            int w = mc.displayWidth, h = mc.displayHeight;
            java.nio.ByteBuffer buf = org.lwjgl.BufferUtils.createByteBuffer(w * h * 4);
            org.lwjgl.opengl.GL11.glReadPixels(0, 0, w, h, 6408, 5121, buf);
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, 1);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int i = ((h - 1 - y) * w + x) * 4;
                img.setRGB(x, y, (buf.get(i) & 255) << 16 | (buf.get(i + 1) & 255) << 8 | (buf.get(i + 2) & 255));
            }
            java.io.File out = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("packtest/shots/" + name + ".png").toFile();
            out.getParentFile().mkdirs();
            javax.imageio.ImageIO.write(img, "png", out);
        } catch (Throwable t) { note("frame " + name + ": " + t); }
    }

    /** Turns the path tracer on or off (Beta PT's F6), when it's installed. */
    static void tracer(boolean on) {
        try {
            Object pt = Class.forName("com.mrmcclean.betapt.render.PathTracer").getField("INSTANCE").get(null);
            pt.getClass().getField("enabled").setBoolean(pt, on);
        } catch (Throwable t) { note("path tracer: " + t); }
    }

    private static Boolean hardwareRtWas;

    /** The path tracer's Vulkan (hardware ray tracing) or OpenGL tracer; null puts back the player's setting. */
    static void tracerView(Boolean vulkan) {
        try {
            Object pt = Class.forName("com.mrmcclean.betapt.render.PathTracer").getField("INSTANCE").get(null);
            java.lang.reflect.Field hw = pt.getClass().getField("hardwareRt"), view = pt.getClass().getField("view");
            if (hardwareRtWas == null) hardwareRtWas = hw.getBoolean(pt);
            hw.setBoolean(pt, vulkan == null ? hardwareRtWas : vulkan);
            Class<?> v = Class.forName("com.mrmcclean.betapt.render.PathTracer$View");
            view.set(pt, Enum.valueOf((Class) v, Boolean.TRUE.equals(vulkan) ? "VULKAN" : "PATH"));
            if (vulkan == null) hardwareRtWas = null;
        } catch (Throwable t) { note("path tracer view: " + t); }
    }

    /** Whether the frame just drawn came from the Vulkan tracer. */
    static boolean vulkanActive() {
        try {
            Object pt = Class.forName("com.mrmcclean.betapt.render.PathTracer").getField("INSTANCE").get(null);
            return pt.getClass().getField("vkActive").getBoolean(pt);
        } catch (Throwable t) { return false; }
    }

    /**
     * Traced shots of what's in front of you: Vulkan (when this PC has it) then OpenGL, each after steps x ticks to
     * settle, saved as packtest/shots/<name>-vulkan.png and <name>-opengl.png. hold runs before every step (keeps you
     * looking at the scene).
     */
    static void tracedShots(String name, int steps, Consumer<Minecraft> hold, Consumer<Minecraft> after) {
        for (int pass = 0; pass < 2; pass++) {
            boolean vk = pass == 0;
            add(m -> { tracerView(vk); tracer(true); hold.accept(m); waitTicks(4); });
            for (int i = 0; i < steps; i++) add(m -> { hold.accept(m); waitTicks(2); });
            add(m -> {
                boolean active = vulkanActive();
                if (vk && !active) { note(name + ": no Vulkan tracer on this PC (OpenGL shot only)"); return; }
                saveFrame(m, name + (active ? "-vulkan" : "-opengl"));
            });
        }
        add(m -> { tracer(false); tracerView(null); after.accept(m); });
    }

    /** Every BuildCraft pipe block in two rows, drawn by Beta and by the path tracer (packtest/shots/pipes-*.png). */
    /** A diamond pipe with dirt filtered to one side must send dirt only there, and other items to the unfiltered sides. */
    static void diamondRoute(Minecraft mc) {
        add(m -> {
            int found = -1;
            for (int id = 97; id < net.minecraft.block.Block.BLOCKS.length; id++) {
                net.minecraft.block.Block b = net.minecraft.block.Block.BLOCKS[id];
                if (b != null && b.getClass().getSimpleName().equals("DiamondPipeBlock")) { found = id; break; }
            }
            int x = PackTest.platX, y = PackTest.PLAT_Y + 1, z = PackTest.platZ + 3;
            if (found < 0) { check(false, "diamond pipe block exists"); return; }
            m.world.setBlockWithoutNotifyingNeighbors(x, y, z, found, 0);
            net.minecraft.block.entity.BlockEntity be = m.world.getBlockEntity(x, y, z);
            try {
                Class<?> c = be.getClass();
                net.minecraft.item.ItemStack[] f = (net.minecraft.item.ItemStack[]) c.getField("filterInventory").get(be);
                java.util.function.Function<net.minecraft.item.ItemStack, String> routes = st -> {
                    try { return String.valueOf(c.getMethod("getItemRoutes", net.minecraft.item.ItemStack.class).invoke(be, st)); }
                    catch (Exception e) { return "error " + e; }
                };
                String before = routes.apply(new net.minecraft.item.ItemStack(3, 1, 0));
                f[27] = new net.minecraft.item.ItemStack(3, 1, 0); // blue side
                c.getMethod("filterChanged").invoke(be);
                String dirt = routes.apply(new net.minecraft.item.ItemStack(3, 1, 0)), cobble = routes.apply(new net.minecraft.item.ItemStack(4, 1, 0));
                note("no filter: " + before + "  dirt filtered to blue: dirt -> " + dirt + ", cobble -> " + cobble);
                check(dirt.replace(" ", "").equals("[SOUTH]") || dirt.contains("south") && !dirt.contains(","), "dirt only goes to the side filtered for it (" + dirt + ")");
                check(!cobble.toLowerCase().contains("south") && cobble.contains(","), "other items go to the unfiltered sides (" + cobble + ")");
            } catch (Throwable t) { check(false, "diamond route test: " + t); }
        });
    }

    static void pipes(Minecraft mc) {
        add(m -> {
            java.util.List<Integer> ids = new java.util.ArrayList<>();
            for (int id = 97; id < net.minecraft.block.Block.BLOCKS.length; id++) {
                net.minecraft.block.Block b = net.minecraft.block.Block.BLOCKS[id];
                if (b != null && b.getClass().getName().contains("Pipe") && !b.getClass().getName().contains("Mining")) ids.add(id);
            }
            int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
            for (int dx = -12; dx <= 12; dx++) for (int dz = 0; dz <= 8; dz++) {
                m.world.setBlockWithoutNotifyingNeighbors(x + dx, y, z + dz, 1, 0);
                for (int dy = 1; dy <= 5; dy++) PackTest.clear(m.world, x + dx, y + dy, z + dz);
            }
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < ids.size(); k++) {
                int px = x - 12 + (k % 13) * 2, pz = z + 3 + (k / 13) * 2;
                m.world.setBlockWithoutNotifyingNeighbors(px, y + 1, pz, ids.get(k), 0);
                sb.append(' ').append(ids.get(k)).append('=').append(net.minecraft.block.Block.BLOCKS[ids.get(k)].getClass().getSimpleName());
            }
            note(ids.size() + " pipe blocks:" + sb);
            waitTicks(10);
        });
        java.util.function.Consumer<Minecraft> view = m -> { m.setScreen(null); m.player.setPositionAndAngles(PackTest.platX + 0.5, PackTest.PLAT_Y + 4.0, PackTest.platZ - 1.5, 0, 38); };
        for (int i = 0; i < 10; i++) add(m -> { view.accept(m); waitTicks(2); });
        add(m -> { view.accept(m); saveFrame(m, "pipes-beta"); });
        tracedShots("pipes", 25, view, m -> check(true, "pipe blocks drawn (packtest/shots/pipes-*.png)"));
    }

    /** Lava seen from the side: a still pool with flowing lava steps down from it, drawn from beside (packtest/shots/lavaside-*.png). */
    static void lavaSide(Minecraft mc) {
        int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        add(m -> {
            for (int dx = -4; dx <= 4; dx++) for (int dz = 0; dz <= 9; dz++) for (int dy = 1; dy <= 6; dy++) PackTest.clear(m.world, x + dx, y + dy, z + dz);
            for (int dx = -4; dx <= 4; dx++) for (int dz = 0; dz <= 9; dz++) m.world.setBlockWithoutNotifyingNeighbors(x + dx, y, z + dz, 1, 0);
            for (int dx = -1; dx <= 1; dx++) for (int dy = 1; dy <= 3; dy++) m.world.setBlockWithoutNotifyingNeighbors(x + dx, y + dy, z + 7, 1, 0); // back wall
            for (int dx = -4; dx <= -2; dx++) for (int dz = 1; dz <= 4; dz++) m.world.setBlockWithoutNotifyingNeighbors(x + dx, y, z + dz, 2, 0); // grass, leaves and a cobweb for texture packs
            for (int dy = 1; dy <= 2; dy++) { m.world.setBlockWithoutNotifyingNeighbors(x - 3, y + dy, z + 2, 18, 0); }
            m.world.setBlockWithoutNotifyingNeighbors(x - 2, y + 1, z + 4, 4, 0); m.world.setBlockWithoutNotifyingNeighbors(x - 4, y + 1, z + 4, 30, 0);
            m.world.setBlockWithoutNotifyingNeighbors(x, y + 3, z + 5, 11, 0);                     // a still source up high
            for (int s = 0; s < 3; s++) m.world.setBlockWithoutNotifyingNeighbors(x, y + 2 - s, z + 5 - 0, 10, 1 + s); // flowing lava stepping down its side
            m.world.setBlockWithoutNotifyingNeighbors(x + 1, y + 1, z + 4, 10, 2);
            m.world.setBlockWithoutNotifyingNeighbors(x - 1, y + 1, z + 4, 11, 0);
            for (int id : new int[]{8, 9, 10, 11}) { StringBuilder sb = new StringBuilder(); for (int f = 0; f < 6; f++) sb.append(net.minecraft.block.Block.BLOCKS[id].getTexture(f, 0)).append(' '); note("block " + id + " face textures (bottom top N S W E): " + sb); }
            note("lava ids placed: still 11 flowing 10 (" + PackTest.name(11, 0) + ", " + PackTest.name(10, 0) + ")");
        });
        java.util.function.Consumer<Minecraft> side = m -> { m.setScreen(null); m.player.setPositionAndAngles(x + 2.5, y + 2.4, z + 0.5, 20, 20); };
        for (int i = 0; i < 10; i++) add(m -> { side.accept(m); waitTicks(2); });
        add(m -> { side.accept(m); saveFrame(m, "lavaside-beta"); });
        tracedShots("lavaside", 25, side, m -> check(true, "lava drawn from the side (packtest/shots/lavaside-*.png)"));
    }

    /**
     * BuildCraft's oil as a column standing in water and as a pool, drawn by Beta and by the path tracer
     * (packtest/shots/oil-beta.png and oil-traced.png): issue #3, a black column with light lines in the traced view.
     */
    static void oil(Minecraft mc) {
        int still = -1;
        StringBuilder seen = new StringBuilder();
        for (int id = 1; id < net.minecraft.block.Block.BLOCKS.length; id++) {
            net.minecraft.block.Block b = net.minecraft.block.Block.BLOCKS[id];
            if (b == null) continue;
            String k = (b.getTranslationKey() + " " + b.getClass().getName() + " " + PackTest.name(id, 0)).toLowerCase(java.util.Locale.ROOT);
            if (!k.contains("oil") || k.contains("boil") || k.contains("coil") || k.contains("soil")) continue;
            seen.append(' ').append(id).append(' ').append(k);
            if (still < 0 || k.contains("still")) still = id;
        }
        if (!check(still > 0, "BuildCraft's oil block is registered (" + still + ";" + seen + ")")) return;
        int oil = still, x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        for (int dx = -3; dx <= 3; dx++) for (int dz = 2; dz <= 8; dz++) {
            for (int dy = -3; dy <= 0; dy++) mc.world.setBlockWithoutNotifyingNeighbors(x + dx, y + dy, z + dz, Math.abs(dx) == 3 || dz == 2 || dz == 8 || dy == -3 ? 1 : 9, 0);
        }
        for (int dy = -2; dy <= 3; dy++) mc.world.setBlockWithoutNotifyingNeighbors(x, y + dy, z + 5, oil, 0); // the column, out of the water
        for (int dx = -2; dx <= -1; dx++) for (int dz = 3; dz <= 4; dz++) mc.world.setBlockWithoutNotifyingNeighbors(x + dx, y, z + dz, oil, 0); // oil on the water
        Consumer<Minecraft> look = m -> { m.setScreen(null); m.player.yaw = 0; m.player.pitch = 10; };
        add(m -> { m.world.setTime(6000); look.accept(m); waitTicks(40); });
        add(m -> { look.accept(m); waitTicks(5); });
        add(m -> saveFrame(m, "oil-beta"));
        tracedShots("oil", 5 * Integer.getInteger("packtest.oilSteps", 12), look, m -> {
            check(true, "oil drawn by Beta and by the path tracer (packtest/shots/oil-beta.png, oil-vulkan.png, oil-opengl.png)");
            for (int dx = -3; dx <= 3; dx++) for (int dz = 2; dz <= 8; dz++) for (int dy = -3; dy <= 3; dy++)
                m.world.setBlockWithoutNotifyingNeighbors(x + dx, y + dy, z + dz, dy == 0 ? 1 : 0, 0);
            m.player.pitch = 0;
        });
    }

    /** The blocks of this update's fixes, found by name (numbers differ between installs). */
    static String defaultScene() {
        String[][] wants = {{"golden", "transport"}, {"diamond", "transport"}, {"chassis"}, {"redstone_engine"}, {"frame"}};
        List<String> out = new ArrayList<>();
        for (String[] w : wants)
            for (int id = 256; id < net.minecraft.block.Block.BLOCKS.length; id++) {
                net.minecraft.block.Block b = net.minecraft.block.Block.BLOCKS[id];
                if (b == null) continue;
                String k = (b.getTranslationKey() + " " + PackTest.name(id, 0)).toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
                boolean all = true;
                for (String t : w) all &= k.contains(t);
                if (all) { out.add(String.valueOf(id)); break; }
            }
        List<Integer> mf = PackTest.blocksFrom("minefactory");
        if (!mf.isEmpty()) out.add(String.valueOf(mf.get(0))); // the conveyor
        if (out.isEmpty()) out.add("1");
        return String.join(",", out);
    }

    /** -Dpacktest.scene=id,id,...: those blocks in a row, drawn by Beta and then traced (packtest/shots/scene-*.png). */
    static void scene(Minecraft mc) {
        String[] ids = System.getProperty("packtest.scene", defaultScene()).split(",");
        int x = PackTest.platX, y = PackTest.PLAT_Y, z = PackTest.platZ;
        Consumer<Minecraft> look = m -> { m.setScreen(null); m.player.yaw = 0; m.player.pitch = 30; };
        add(m -> { // placed now, not when this part was planned: the parts before it clean up their own space first
            for (int i = 0; i < ids.length; i++) m.world.setBlock(x - ids.length + 1 + 2 * i, y + 1, z + 4, Integer.parseInt(ids[i].trim()), 0);
            m.world.setTime(6000); look.accept(m); waitTicks(40);
        });
        add(m -> { look.accept(m); waitTicks(5); });
        add(m -> saveFrame(m, "scene-beta"));
        tracedShots("scene", 5 * Integer.getInteger("packtest.oilSteps", 12), look, m -> {
            check(true, "blocks " + String.join(",", ids) + " drawn by Beta and traced (packtest/shots/scene-beta.png, scene-vulkan.png, scene-opengl.png)");
            for (int i = 0; i < ids.length; i++) PackTest.clear(m.world, x - ids.length + 1 + 2 * i, y + 1, z + 4);
        });
    }
}
