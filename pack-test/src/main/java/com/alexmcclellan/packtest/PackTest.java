package com.alexmcclellan.packtest;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SingleplayerInteractionManager;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The pack's functional tests. With this mod in .minecraft/mods the game opens a test world from the title screen,
 * runs every check below through the game's own code, writes .minecraft/packtest/report.txt and quits.
 * Each line of the report is PASS or FAIL and what was checked.
 */
public final class PackTest {
    public static final Logger LOG = LogManager.getLogger("Pack test");
    private static final String WORLD = "PackTest";

    private enum State { WAIT_TITLE, LOADING, RUNNING, DONE }
    private static State state = State.WAIT_TITLE;
    private static final Deque<Consumer<Minecraft>> steps = new ArrayDeque<>();
    private static int wait, inputWait;
    static final StringBuilder report = new StringBuilder();
    static int passed, failed;

    private PackTest() {}

    public static void onTick(Minecraft mc) {
        if (state == State.WAIT_TITLE && mc.world == null && mc.currentScreen instanceof TitleScreen) {
            LOG.info("Opening world {}", WORLD);
            state = State.LOADING;
            mc.setScreen(null);
            mc.interactionManager = new SingleplayerInteractionManager(mc);
            mc.startGame(WORLD, WORLD, 20261011L);
            mc.setScreen(null);
            return;
        }
        if (state == State.LOADING && mc.world != null && mc.player != null) {
            state = State.RUNNING;
            Input.clear();
            wait = 60; // let the spawn area load
            plan();
            return;
        }
        if (state != State.RUNNING) return;
        if (Input.pending()) { // waiting for the input driver to press a key or click
            if (++inputWait < 400) return;
            Input.clear();
            fail("nobody did the key press or click the test asked for (run pack-test/drive-input.sh next to the game)");
        }
        inputWait = 0;
        if (wait > 0) { wait--; return; }
        Consumer<Minecraft> s = steps.poll();
        if (s == null) { finish(mc); return; }
        try {
            s.accept(mc);
        } catch (Throwable t) {
            fail("step threw " + t);
            LOG.error("Step failed", t);
        }
    }

    public static boolean running() { return state == State.RUNNING; }

    /** Runs the next step after n ticks. */
    static void waitTicks(int n) { wait = n; }

    static void add(Consumer<Minecraft> step) { steps.add(step); }

    private static void plan() {
        report.append("Beta PT Modpack test, ").append(java.time.LocalDateTime.now().withNano(0)).append('\n');
        report.append("Mods: ").append(FabricLoader.getInstance().getAllMods().size()).append('\n');
        if (part("libraries")) {
            add(mc -> section("Libraries"));
            add(mc -> check(classExists("joptsimple.internal.Strings"), "jopt-simple is there for Terminal (Iron Chest's library)"));
        }
        if (part("stacks")) {
            add(mc -> section("Stack sizes"));
            add(Stacks::sizes);
            add(Stacks::stew);
        }
        if (part("particles")) {
            add(mc -> section("Breaking particles (StationAPI's choice of texture for each block's bits)"));
            add(Particles::run);
            add(Particles::visual);
        }
        if (part("chests")) {
            add(mc -> section("Iron chests"));
            add(Chests::ironChests);
        }
        if (part("backpacks")) {
            add(mc -> section("Backpacks"));
            add(Backpacks::run);
        }
        if (part("sorting")) {
            add(mc -> section("Sorting (Inventory Tweaks)"));
            add(Sorting::run);
        }
        for (Consumer<Minecraft> extra : Extra.STEPS) add(extra);
    }

    /** -Dpacktest.only=sorting,stacks runs just those parts (empty: everything). */
    static boolean part(String name) {
        String only = System.getProperty("packtest.only", "").trim();
        return only.isEmpty() || java.util.Arrays.asList(only.split("[,; ]+")).contains(name);
    }

    private static void finish(Minecraft mc) {
        state = State.DONE;
        report.append(String.format(Locale.ROOT, "%nPassed %d, failed %d%n", passed, failed));
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("packtest");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("report.txt"), report.toString());
            LOG.info("Report written: {} passed, {} failed", passed, failed);
        } catch (Exception e) {
            LOG.error("Couldn't write the report", e);
        }
        if (!"false".equals(System.getProperty("packtest.quit"))) mc.scheduleStop();
    }

    // ------------------------------------------------------------------ report helpers

    static void section(String name) { report.append('\n').append(name).append('\n'); }

    static boolean check(boolean ok, String what) {
        if (ok) { passed++; report.append("  PASS ").append(what).append('\n'); }
        else fail(what);
        return ok;
    }

    static void fail(String what) { failed++; report.append("  FAIL ").append(what).append('\n'); LOG.warn("FAIL {}", what); }

    static void note(String what) { report.append("       ").append(what).append('\n'); }

    // ------------------------------------------------------------------ game helpers

    static boolean classExists(String name) {
        try { Class.forName(name, false, PackTest.class.getClassLoader()); return true; } catch (Throwable t) { return false; }
    }

    /** Which mod's file a class came from ("Beta" for Minecraft's own). */
    static String modOf(Object o) {
        Class<?> c = o instanceof Class<?> k ? k : o.getClass();
        try {
            var cs = c.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                String p = cs.getLocation().getPath();
                p = p.substring(p.lastIndexOf('/') + 1);
                if (p.contains("intermediary") || p.contains("minecraft")) return "Beta";
                return p.replaceAll("(?i)\\.(zip|jar)$", "");
            }
        } catch (Throwable ignored) {}
        return c.getName().startsWith("net.minecraft.class_") ? "Beta" : c.getName();
    }

    static List<Integer> blocksFrom(String jarPart) {
        List<Integer> out = new ArrayList<>();
        for (int id = 1; id < Block.BLOCKS.length; id++)
            if (Block.BLOCKS[id] != null && modOf(Block.BLOCKS[id]).toLowerCase(Locale.ROOT).contains(jarPart)) out.add(id);
        return out;
    }

    static List<Integer> itemsFrom(String jarPart) {
        List<Integer> out = new ArrayList<>();
        for (int id = 256; id < Item.ITEMS.length; id++)
            if (Item.ITEMS[id] != null && modOf(Item.ITEMS[id]).toLowerCase(Locale.ROOT).contains(jarPart)) out.add(id);
        return out;
    }

    static String name(int id, int meta) {
        Block b = id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
        if (b != null) { // a block: its own name (item numbers 256 and up are other things than block numbers)
            String n = null;
            try { n = b.getTranslatedName(); } catch (Throwable ignored) {}
            String cls = b.getClass().getSimpleName();
            return (n != null && !n.isBlank() && !n.startsWith("tile.") ? n + " " : "") + "[" + cls + " " + modOf(b) + "] (" + id + ":" + meta + ")";
        }
        try {
            String n = new ItemStack(id, 1, meta).getItem().getTranslatedName();
            if (n != null && !n.isBlank()) return n + " (" + id + ":" + meta + ")";
        } catch (Throwable ignored) {}
        return "? (" + id + ":" + meta + ")";
    }

    /** A spot beside the player (within reach: chests close their screen beyond 8 blocks) where checks put their block. */
    static int[] spot(Minecraft mc) {
        int x = (int) Math.floor(mc.player.x) + 2, z = (int) Math.floor(mc.player.z) + 2;
        return new int[]{x, (int) Math.floor(mc.player.y) + 1, z};
    }

    static void clear(World w, int x, int y, int z) { w.setBlockWithoutNotifyingNeighbors(x, y, z, 0, 0); }
}
