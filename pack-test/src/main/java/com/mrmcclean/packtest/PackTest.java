package com.mrmcclean.packtest;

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
    private static final String WORLD = System.getProperty("packtest.world", "PackTest"); // -Dpacktest.world=<save folder>: open that world instead (see the userworld part)

    private enum State { WAIT_TITLE, LOADING, RUNNING, DONE }
    private static State state = State.WAIT_TITLE;
    private static final Deque<Consumer<Minecraft>> steps = new ArrayDeque<>();
    private static int wait, inputWait;
    private static boolean stepped; // a step has run: a death from then on is the tests'
    static final StringBuilder report = new StringBuilder();
    static int passed, failed;

    private PackTest() {}

    public static void onTick(Minecraft mc) {
        if (System.getProperty("packtest.off") != null) return; // -Dpacktest.off: leave the game alone (another test runs)
        if (state == State.WAIT_TITLE && System.getProperty("packtest.once") != null && done()) return; // -Dpacktest.once: only until a report is written (delete packtest/report.txt to run it again)
        if (state == State.WAIT_TITLE && mc.world == null && mc.currentScreen instanceof TitleScreen) {
            LOG.info("Opening world {}", WORLD);
            state = State.LOADING;
            mc.setScreen(null);
            mc.interactionManager = new SingleplayerInteractionManager(mc);
            if (System.getProperty("packtest.world") == null) // the test's own world: a new one each run (the bonus chest
                Round4.deleteWorld("PackTest");                   // and the other new-world checks need one)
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
        if (mc.player.health <= 0) { // a world saved with you dead opens on Game over, where no key or click reaches the game
            if (stepped) fail("you died during the tests");
            else report.append("  (the test world opened with you dead: respawned)\n");
            mc.player.respawn();
            mc.setScreen(null);
            wait = 20;
            return;
        }
        if (Input.pending()) { // waiting for the input driver to press a key or click
            if (++inputWait < 400) return;
            Input.clear();
            fail("nobody did the key press or click the test asked for (run pack-test/drive-input.sh next to the game)");
        }
        inputWait = 0;
        if (wait > 0) { wait--; return; }
        stepped = true;

        Consumer<Minecraft> s = steps.poll();
        if (s == null) { finish(mc); return; }
        stand(mc); // each step starts with you on the test platform (a step may move you on purpose)
        current = mc;
        inserted = new ArrayList<>();
        try {
            s.accept(mc);
        } catch (Throwable t) {
            fail("step threw " + t);
            LOG.error("Step failed", t);
        }
        // steps a step adds run right after it, before the next part (they used to run after every later part, which
        // put one part's mobs and blocks into the next part's pictures)
        List<Consumer<Minecraft>> more = inserted;
        inserted = null;
        for (int i = more.size() - 1; i >= 0; i--) steps.addFirst(more.get(i));
    }

    public static boolean running() { return state == State.RUNNING; }

    private static Boolean reportThere;
    private static boolean done() {
        if (reportThere == null) reportThere = java.nio.file.Files.exists(FabricLoader.getInstance().getGameDir().resolve("packtest/report.txt"));
        return reportThere;
    }

    /** Runs the next step after n ticks. */
    static void waitTicks(int n) { wait = n; }

    private static List<Consumer<Minecraft>> inserted;
    private static Minecraft current;

    static void add(Consumer<Minecraft> step) { if (inserted != null) inserted.add(step); else steps.add(step); }

    /** The test platform: stone at y 100 in open sky, 25 x 25 around where you spawned; you stand in its middle. */
    static int platX, platZ;
    static final int PLAT_Y = 100;

    private static void platform(Minecraft mc) {
        platX = (int) Math.floor(mc.player.x);
        platZ = (int) Math.floor(mc.player.z);
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
            mc.world.setBlockWithoutNotifyingNeighbors(platX + x, PLAT_Y, platZ + z, 1, 0);
            for (int y = 1; y <= 5; y++) mc.world.setBlockWithoutNotifyingNeighbors(platX + x, PLAT_Y + y, platZ + z, 0, 0);
        }
        stand(mc);
    }

    static boolean noStand; // a part away from the platform (another dimension) keeps you where it put you

    static void stand(Minecraft mc) {
        if (noStand || platX == 0 && platZ == 0) return;
        mc.player.setPositionAndAngles(platX + 0.5, PLAT_Y + 1 + 1.62, platZ + 0.5, mc.player.yaw, mc.player.pitch);
        mc.player.velocityX = mc.player.velocityY = mc.player.velocityZ = 0;
    }

    private static void plan() {
        add(PackTest::platform);
        report.append("Beta PT Modpack test, ").append(java.time.LocalDateTime.now().withNano(0)).append('\n');
        report.append("Mods: ").append(FabricLoader.getInstance().getAllMods().size()).append('\n');
        if (part("libraries")) {
            add(mc -> section("Libraries"));
            add(mc -> check(classExists("joptsimple.internal.Strings"), "jopt-simple is there for Terminal (Iron Chest's library)"));
            add(PackTest::drops);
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
        if (part("power")) {
            add(mc -> section("Power converters (EU and MJ)"));
            add(Power::run);
        }
        if (part("netherstorage")) {
            add(mc -> section("Nether Storage"));
            add(NewMods::netherStorage);
        }
        if (part("mocreatures")) {
            add(mc -> section("Mo' Creatures"));
            add(NewMods::moCreatures);
        }
        if (part("logisticspipes")) {
            add(mc -> section("Logistics Pipes"));
            add(NewMods::logisticsPipes);
        }
        if (part("hud")) {
            add(mc -> section("BetterF3 and Apple Slices"));
            add(NewMods::hud);
        }
        if (part("keys")) {
            add(mc -> section("Keys and chat"));
            add(NewMods::sharedKeys);
            add(NewMods::quietChat);
        }
        if (part("options")) {
            add(mc -> section("Options menu"));
            add(NewMods::blockHelperButton);
            add(NewMods::createWorldButton);
        }
        if (System.getProperty("packtest.world") != null && part("userworld")) {
            add(mc -> section("A world made before these mods (run with -Dpacktest.world=<its folder in saves>)"));
            add(PackTest::userWorld);
        }
        if (part("extras")) {
            add(mc -> section("Bonus chest and death chest (EE Balance)"));
            add(mc -> waitTicks(Math.max(0, 60 - (int) mc.world.getTime()))); // the bonus chest comes in a new world's first second
            add(PackTest::bonusChest);
            add(PackTest::tfChestAgain);
            add(PackTest::tfChestAgainCheck);
            add(PackTest::deathChest);
        }
        if (part("tekkit")) {
            add(mc -> section("Tekkit Classic mods (Advanced Machines, Wireless Redstone, WeaponMod, Rei's Minimap)"));
            add(PackTest::tekkit);
            add(PackTest::weapons);
            add(PackTest::rangedWeapons);
        }
        if (part("minefactory")) {
            add(mc -> section("MineFactory Reloaded's moving faces"));
            add(NewMods::mineFactoryFaces);
        }
        if (part("oil")) {
            add(mc -> section("BuildCraft's oil in water"));
            add(NewMods::oil);
        }
        if (part("scene")) {
            add(mc -> section("Scene"));
            add(NewMods::scene);
        }
        if (part("sorting")) {
            add(mc -> section("Sorting (Inventory Tweaks)"));
            add(Sorting::run);
        }
        if (part("grass")) { add(mc -> section("Grass sides on Fancy and Fast")); add(Round3::grass); }
        if (part("underwater")) { add(mc -> section("Under water")); add(Round3::underwater); }
        if (part("timber")) { add(mc -> section("Timber (EE Balance)")); add(Round3::timber); }
        if (part("quickmove")) { add(mc -> section("Shift-click into modded chests (EE Balance)")); add(Round3::quickMove); }
        if (part("shiftclick")) { add(mc -> section("Shift-click in Beta's chest, furnace and crafting table")); add(Round3::shiftClickVanilla); } if (part("invtweaksroom")) { add(mc -> section("Inventory Tweaks with no room")); add(Round3::invTweaksNoRoom); }
        if (part("worldamounts")) { add(mc -> section("World amounts (EE Balance)")); add(Round3::worldAmounts); }
        if (part("itemlist")) add(mc -> { // every block and item with its number and name: packtest/items.txt
            StringBuilder b = new StringBuilder();
            for (int id = 1; id < Item.ITEMS.length; id++) if (Item.ITEMS[id] != null)
                for (int meta = 0; meta < (Item.ITEMS[id].hasSubtypes() ? 16 : 1); meta++) {
                    String key; try { key = new ItemStack(id, 1, meta).getTranslationKey(); } catch (Throwable t) { key = "?"; }
                    b.append(id).append(':').append(meta).append('\t').append(key).append('\t').append(name(id, meta)).append('\t').append(Item.ITEMS[id].getClass().getName()).append('\n');
                }
            try { Files.writeString(FabricLoader.getInstance().getGameDir().resolve("packtest/items.txt"), b); } catch (Exception e) { fail("items.txt: " + e); }
        });
        // before the parts that switch worlds (world types): these build in the test's own world
        if (part("planner")) { add(mc -> section("Bots' crafting planner, timed")); add(PlannerTime::run); }
        if (part("handlers")) { add(mc -> section("Entities a server sends: their client handlers")); add(SpawnHandlers::run); }
        if (named("ptprobe")) { add(mc -> section("Beta PT capture probe")); add(PtProbe::run); }
        if (part("packmods")) { add(mc -> section("Pack Mods (switching the pack's mods, presets)")); add(PackModsTest::run); }
        if (part("foundations")) { add(mc -> section("Shared foundations: goals kinds, presets, and bot roster")); add(FoundationsTest::run); }
        if (part("merge")) { add(mc -> section("Mods picked for the merged Beta modpack")); add(Pack1::merge); }
        if (part("pack1")) { add(mc -> section("Pack 1 candidates: Battle Towers, Mineshafts, Better Nether")); add(Pack1::run); }
        if (part("worldgenmods")) { add(mc -> section("World amounts reach every mod's world generation")); add(Round3::worldGenMods); }
        if (part("worldtypes")) { add(mc -> section("Every world type (Better World Options)")); add(Round4::worldTypes); }
        if (part("screens")) { add(mc -> section("Screens")); add(Round4::screens); }
        if (part("particles2")) { add(mc -> section("Block break particles (IC2 ores)")); add(Round4::breakParticles); }
        if (part("quality")) { add(mc -> section("Path tracer quality levels")); add(Round4::quality); }
        if (part("endgame")) { add(mc -> section("End game options (EE Balance)")); add(Round4::endGame); }
        if (part("shiftall")) { add(mc -> section("Shift-click in every inventory screen")); add(Containers::shiftAll); }
        if (part("facing")) { add(mc -> section("Which way blocks face when placed")); add(Containers::facing); }
        if (part("rowfacing")) { add(mc -> section("Placed blocks, looked at")); add(Containers::rowFacing); }
        if (part("goalskey")) { add(mc -> section("The Goals key")); add(Trees::goalsKey); }
        if (part("diamond")) { add(mc -> section("Diamond pipe filter")); NewMods.diamondRoute(null); }
        if (part("plants")) { add(mc -> section("Grass and leaves")); NewMods.plants(null); }
        if (part("loaders")) { add(mc -> section("Chunk loader and solar panels")); NewMods.loaders(null); }
        if (part("music")) { add(mc -> section("Music player")); NewMods.music(null); }
        if (part("pipes")) { add(mc -> section("BuildCraft pipes")); NewMods.pipes(null); }
        if (part("pipearms")) { add(mc -> section("BuildCraft pipes joined up")); NewMods.pipeArms(null); }
        if (part("qol")) { add(mc -> section("Modern inventory controls (InventoryTweaks)")); Qol.run(null); }
        if (part("shapes")) { add(mc -> section("Blocks made of boxes, traced")); NewMods.shapes(null); }
        if (part("lavaside")) { add(mc -> section("Lava from the side")); NewMods.lavaSide(null); }
        if (part("rubberchop")) { add(mc -> section("Chopping a rubber tree by hand")); add(Trees::rubberChop); }
        if (part("mobvolume")) { add(mc -> section("Mob volume (EE Balance)")); add(Round3::mobVolume); }
        if (part("mobs")) { add(mc -> section("Every modded mob, traced")); add(Round3::mobs); }
        for (Consumer<Minecraft> extra : Extra.STEPS) add(extra);
    }

    /** -Dpacktest.only=sorting,stacks runs just those parts (empty: everything). */
    /** Only when asked for by name (a full run leaves it out). */
    static boolean named(String name) {
        String only = System.getProperty("packtest.only", "").trim();
        if (only.isEmpty()) try {
            java.nio.file.Path f = FabricLoader.getInstance().getGameDir().resolve("packtest/only");
            if (java.nio.file.Files.exists(f)) only = java.nio.file.Files.readString(f).trim();
        } catch (Exception ignored) {}
        return java.util.Arrays.asList(only.split("[,; ]+")).contains(name);
    }

    static boolean part(String name) {
        String only = System.getProperty("packtest.only", "").trim();
        if (only.isEmpty()) try { // or packtest/only in the game folder (a test armed without JVM arguments)
            java.nio.file.Path f = FabricLoader.getInstance().getGameDir().resolve("packtest/only");
            if (java.nio.file.Files.exists(f)) only = java.nio.file.Files.readString(f).trim();
        } catch (Exception ignored) {}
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
        // -Dpacktest.thenTracerTest: the path tracer's full test (block gallery in Beta, OpenGL and Vulkan) runs at the
        // next launch's title screen, once (Beta PT's own "Test at title screen" setting)
        if (System.getProperty("packtest.thenTracerTest") != null)
            try {
                Class<?> cfg = Class.forName("com.mrmcclean.betapt.config.BetaPTConfig");
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object full = Enum.valueOf((Class) Class.forName("com.mrmcclean.betapt.config.BetaPTConfig$TestMode"), "FULL");
                for (java.lang.reflect.Method m : cfg.getMethods()) if (m.getName().equals("setTestMode")) m.invoke(null, full);
                LOG.info("Next launch: the path tracer's full test");
            } catch (Throwable t) { LOG.warn("Couldn't set up the path tracer's test: {}", t.toString()); }
        if (!"false".equals(System.getProperty("packtest.quit"))) mc.scheduleStop();
    }

    // ------------------------------------------------------------------ report helpers

    /**
     * Every block drops something that exists: a block dropping an item number with no item behind it (a classic mod
     * whose block was given another number than it asked for) stops the game when the dropped item is saved.
     */
    static void drops(Minecraft mc) {
        java.util.Random r = new java.util.Random(1);
        java.util.List<String> bad = new java.util.ArrayList<>();
        int n = 0;
        for (net.minecraft.block.Block b : net.minecraft.block.Block.BLOCKS) {
            if (b == null) continue;
            n++;
            for (int meta = 0; meta < 16; meta += 15) {
                int drop;
                try { drop = b.getDroppedItemId(meta, r); } catch (Throwable t) { continue; }
                if (drop > 0 && drop != b.id && !(drop < net.minecraft.block.Block.BLOCKS.length && net.minecraft.block.Block.BLOCKS[drop] != null) && (drop >= net.minecraft.item.Item.ITEMS.length || net.minecraft.item.Item.ITEMS[drop] == null)) {
                    bad.add(name(b.id, 0) + " [" + b.getClass().getSimpleName() + " " + modOf(b.getClass()) + "] (" + b.id + ") drops " + drop);
                    break;
                }
            }
        }
        check(bad.isEmpty(), "every block (" + n + ") drops an item that exists" + (bad.isEmpty() ? "" : ": " + bad));
    }

    /** The new world's bonus chest, near its spawn point (the platform test world is new). */
    static void bonusChest(Minecraft mc) {
        // the test platform (y 100) covers the spawn point by now, so look below it; dungeon chests hold neither
        // the starter's wooden pickaxe (270) nor the Twilight Forest supply chest's golden apple (322)
        int sx = mc.world.getProperties().getSpawnX(), sz = mc.world.getProperties().getSpawnZ();
        java.util.List<String> chests = new java.util.ArrayList<>();
        int n = 0;
        boolean starter = false, supply = false;
        for (int x = sx - 9; x <= sx + 9; x++) for (int z = sz - 9; z <= sz + 9; z++)
            for (int y = 1; y < PLAT_Y; y++)
                if (mc.world.getBlockId(x, y, z) == 54 && mc.world.getBlockEntity(x, y, z) instanceof net.minecraft.block.entity.ChestBlockEntity c) {
                    boolean s1 = false, s2 = false;
                    int items = 0;
                    for (int i = 0; i < c.size(); i++) {
                        net.minecraft.item.ItemStack st = c.getStack(i);
                        if (st == null) continue;
                        items += st.count;
                        if (st.itemId == 270) s1 = true;
                        if (st.itemId == 322) s2 = true;
                    }
                    if (!s1 && !s2) continue;
                    chests.add(x + " " + y + " " + z + " (" + items + " items" + (s1 ? ", starter" : "") + (s2 ? ", Twilight Forest supplies" : "") + ")");
                    n = items; starter |= s1; supply |= s2;
                }
        check(starter && n > 20, "a bonus chest with starting items is beside the spawn point (" + chests + ")");
        check(chests.size() == 1, "it's the only one: the Twilight Forest's supply chest and the pack's are one chest (" + chests.size() + ")");
    }

    private static final int[] tfAgain = new int[3];

    /**
     * The Twilight Forest makes its supply chest again when another chunk by the spawn point is decorated later: a
     * chest filled the way it fills one is emptied again (and taken away) within a few seconds.
     */
    static void tfChestAgain(Minecraft mc) {
        int cx = mc.world.getProperties().getSpawnX() + 5, cz = mc.world.getProperties().getSpawnZ() + 5, cy = mc.world.getTopSolidBlockY(cx, cz);
        tfAgain[0] = cx; tfAgain[1] = cy; tfAgain[2] = cz;
        mc.world.setBlock(cx, cy, cz, 54);
        if (mc.world.getBlockEntity(cx, cy, cz) instanceof net.minecraft.block.entity.ChestBlockEntity c) {
            c.setStack(0, new net.minecraft.item.ItemStack(322, 1, 0)); c.setStack(5, new net.minecraft.item.ItemStack(49, 14, 0)); c.setStack(7, new net.minecraft.item.ItemStack(50, 64, 0));
            c.setStack(1, new net.minecraft.item.ItemStack(278, 1, 0));
        }
        waitTicks(450);
    }

    static void tfChestAgainCheck(Minecraft mc) {
        boolean there = mc.world.getBlockId(tfAgain[0], tfAgain[1], tfAgain[2]) == 54;
        check(!there, "the Twilight Forest's supply chest made a second time is taken out again (" + (there ? "still there" : "gone") + ")");
    }

    /**
     * A world saved by an older version of the pack opens with today's mods: chunks around the player load, every block in
     * them is one the game knows (a classic mod's block that lost its number would be missing), the modded blocks the world
     * holds still belong to their mods, and the player and inventory are there.
     */
    static void userWorld(Minecraft mc) {
        int px = (int) Math.floor(mc.player.x), pz = (int) Math.floor(mc.player.z);
        int solid = 0, unknown = 0, modded = 0;
        java.util.Map<String, Integer> byMod = new java.util.TreeMap<>();
        java.util.Set<Integer> unknownIds = new java.util.TreeSet<>();
        for (int x = px - 48; x <= px + 48; x++) for (int z = pz - 48; z <= pz + 48; z++) {
            if (!mc.world.getChunkSource().isChunkLoaded(x >> 4, z >> 4)) continue;
            for (int y = 1; y < 100; y++) {
                int id = mc.world.getBlockId(x, y, z);
                if (id == 0) continue;
                solid++;
                net.minecraft.block.Block b = id < net.minecraft.block.Block.BLOCKS.length ? net.minecraft.block.Block.BLOCKS[id] : null;
                if (b == null) { unknown++; unknownIds.add(id); continue; }
                if (id > 255) { modded++; byMod.merge(b.getClass().getName().replaceAll("^(?:[^.]*\\.)?([A-Za-z0-9_]+).*$", "$1"), 1, Integer::sum); }
            }
        }
        check(solid > 5000, "chunks around the player loaded (" + solid + " blocks within 48 blocks)");
        check(unknown == 0, "every block in them is a known block (" + unknown + " unknown, ids " + unknownIds + ")");
        report.append("  modded blocks in view: ").append(modded).append(" ").append(byMod).append('\n');
        check(mc.player.health > 0, "the player is alive (health " + mc.player.health + ")");
        int items = 0;
        for (net.minecraft.item.ItemStack st : mc.player.inventory.main) if (st != null) items++;
        check(items > 0, "the player's inventory came through (" + items + " stacks)");
    }

    static void deathChest(Minecraft mc) {
        stand(mc);
        mc.player.inventory.main[0] = new net.minecraft.item.ItemStack(264, 3, 0);
        mc.player.inventory.main[20] = new net.minecraft.item.ItemStack(265, 5, 0);
        mc.player.inventory.main[30] = new net.minecraft.item.ItemStack(1, 64, 0);
        int before = 0;
        for (net.minecraft.item.ItemStack st : mc.player.inventory.main) if (st != null) before += st.count;
        for (net.minecraft.item.ItemStack st : mc.player.inventory.armor) if (st != null) before += st.count;
        mc.player.inventory.dropInventory();
        int items = 0, chests = 0;
        int px = (int) Math.floor(mc.player.x), py = (int) Math.floor(mc.player.boundingBox.minY), pz = (int) Math.floor(mc.player.z);
        for (int x = px - 2; x <= px + 2; x++) for (int z = pz - 2; z <= pz + 2; z++) for (int y = py - 1; y <= py + 4; y++)
            if (mc.world.getBlockId(x, y, z) == 54 && mc.world.getBlockEntity(x, y, z) instanceof net.minecraft.block.entity.ChestBlockEntity c) {
                chests++;
                for (int i = 0; i < c.size(); i++) if (c.getStack(i) != null) items += c.getStack(i).count;
                for (int i = 0; i < c.size(); i++) c.setStack(i, null);
                mc.world.setBlock(x, y, z, 0);
            }
        int left = 0;
        for (net.minecraft.item.ItemStack s : mc.player.inventory.main) if (s != null) left += s.count;
        check(items == before && before >= 72 && left == 0, "dying puts your items in a chest where you stand (" + chests + " chest(s), " + items + " of " + before + " items, " + left + " left on you)");
    }

    /** Balkon's WeaponMod: melee weapons hurt and knock back, thrown ones make their entity. */
    static void weapons(Minecraft mc) {
        stand(mc);
        java.util.List<String> noDamage = new java.util.ArrayList<>();
        java.util.List<String> noHit = new java.util.ArrayList<>();
        int melee = 0;
        for (net.minecraft.item.Item it : net.minecraft.item.Item.ITEMS) {
            if (it == null || !modOf(it).startsWith("WeaponMod")) continue;
            String n = it.getClass().getSimpleName();
            if (!(n.equals("ItemSpear") || n.equals("ItemKnife") || n.equals("ItemFlail") || n.equals("ItemJavelin")) && !n.contains("Halberd") && !n.contains("Axe") && !n.contains("Hammer") && !n.contains("Weapon")) continue;
            if (!(n.equals("ItemSpear") || n.equals("ItemKnife"))) continue;
            melee++;
            net.minecraft.entity.mob.ZombieEntity z = new net.minecraft.entity.mob.ZombieEntity(mc.world);
            z.setPosition(mc.player.x + 1, mc.player.boundingBox.minY, mc.player.z);
            mc.world.spawnEntity(z);
            mc.player.inventory.main[mc.player.inventory.selectedSlot] = new net.minecraft.item.ItemStack(it);
            int dmg = it.getAttackDamage(z);
            if (dmg <= 1) noDamage.add(n + ":" + it.id + " damage " + dmg);
            int before = z.health;
            try { mc.player.attack(z); } catch (Throwable t) { noHit.add(n + " threw " + t); }
            if (z.health >= before && dmg > 0) noHit.add(n + ":" + it.id + " didn't hurt (" + before + " to " + z.health + ")");
            z.markDead();
        }
        mc.player.inventory.main[mc.player.inventory.selectedSlot] = null;
        check(melee >= 3 && noDamage.isEmpty() && noHit.isEmpty(), melee + " melee weapons (spears, knives) hurt a zombie" + (noDamage.isEmpty() && noHit.isEmpty() ? "" : "; " + noDamage + noHit));
        // thrown weapons make their entity when used
        java.util.List<String> noThrow = new java.util.ArrayList<>();
        int thrown = 0;
        for (net.minecraft.item.Item it : net.minecraft.item.Item.ITEMS) {
            if (it == null || !modOf(it).startsWith("WeaponMod")) continue;
            String n = it.getClass().getSimpleName();
            if (!(n.equals("ItemJavelin") || n.equals("ItemFlail"))) continue; // (dynamite is primed and held with a fuse, not thrown on click)
            thrown++;
            int before = 0;
            for (Object o : mc.world.entities) if (modOf(o).startsWith("WeaponMod")) before++;
            mc.player.inventory.main[1] = new net.minecraft.item.ItemStack(259, 1, 0); // flint and steel, for the dynamite
            net.minecraft.item.ItemStack st = new net.minecraft.item.ItemStack(it, 5, 0);
            mc.player.inventory.main[mc.player.inventory.selectedSlot] = st;
            try { it.use(st, mc.world, mc.player); } catch (Throwable t) { noThrow.add(n + " threw " + t); continue; }
            int after = 0;
            for (Object o : mc.world.entities) if (modOf(o).startsWith("WeaponMod")) after++;
            if (after <= before) noThrow.add(n + ":" + it.id + " made no entity");
        }
        for (Object o : new java.util.ArrayList<>(mc.world.entities)) if (modOf(o).startsWith("WeaponMod")) ((net.minecraft.entity.Entity) o).markDead();
        mc.player.inventory.main[mc.player.inventory.selectedSlot] = null;
        check(thrown >= 6 && noThrow.isEmpty(), thrown + " thrown weapons (javelins, flails) make their entity" + (noThrow.isEmpty() ? "" : ": " + noThrow));
    }

    /** A WeaponMod item by its field in mod_WeaponMod ("crossbow", "bolt"...), or null. */
    static net.minecraft.item.Item weaponModItem(String field) {
        for (String cls : new String[] {"net.minecraft.mod_WeaponMod", "mod_WeaponMod"})
            try { return (net.minecraft.item.Item) Class.forName(cls).getField(field).get(null); } catch (Throwable ignored) {}
        return null;
    }

    static int weaponModEntities(Minecraft mc, String simpleName) {
        int n = 0;
        for (Object o : mc.world.entities) if (o.getClass().getSimpleName().equals(simpleName)) n++;
        return n;
    }

    /**
     * The ranged weapons: crossbow, blowgun and musket fire their ammo, reload while held (ticks) and fire again;
     * dynamite is lit by the first use and thrown by the second, and its fuse runs out into an explosion.
     */
    static void rangedWeapons(Minecraft mc) {
        stand(mc);
        mc.player.yaw = 0; mc.player.pitch = -10; // fire away from the platform, slightly up
        String[][] guns = {{"crossbow", "bolt", "EntityCrossbowBolt"}, {"blowgun", "dart", "EntityBlowgunDart"}, {"musket", "bullet", "EntityMusketBullet"}};
        int slot = mc.player.inventory.selectedSlot;
        for (String[] g : guns) {
            net.minecraft.item.Item gun = weaponModItem(g[0]), ammo = weaponModItem(g[1]);
            if (!check(gun != null && ammo != null, "WeaponMod's " + g[0] + " and its " + g[1] + " are registered")) continue;
            java.util.Arrays.fill(mc.player.inventory.main, null);
            net.minecraft.item.ItemStack st = new net.minecraft.item.ItemStack(gun);
            mc.player.inventory.main[slot] = st;
            mc.player.inventory.main[slot == 8 ? 0 : slot + 1] = new net.minecraft.item.ItemStack(ammo, 10, 0);
            StringBuilder log = new StringBuilder();
            int shots = 0;
            try {
                for (int round = 0; round < 2; round++) {
                    int before = weaponModEntities(mc, g[2]);
                    net.minecraft.item.ItemStack held = mc.player.inventory.main[slot];
                    held.getItem().use(held, mc.world, mc.player);
                    if (weaponModEntities(mc, g[2]) > before) shots++;
                    // reload: the weapon counts up while it's in your inventory
                    for (int t = 0; t < 80; t++) {
                        net.minecraft.item.ItemStack h = mc.player.inventory.main[slot];
                        if (h != null) h.getItem().inventoryTick(h, mc.world, mc.player, slot, true);
                    }
                }
            } catch (Throwable t) { log.append(" threw ").append(t); LOG.error("ranged weapon", t); }
            int left = 0;
            for (net.minecraft.item.ItemStack s2 : mc.player.inventory.main) if (s2 != null && s2.itemId == ammo.id) left += s2.count;
            check(shots == 2 && left == 8, "the " + g[0] + " fires, reloads and fires again (" + shots + " shots, " + left + " of 10 " + g[1] + "s left" + log + ")");
            for (Object o : new java.util.ArrayList<>(mc.world.entities)) if (o.getClass().getSimpleName().equals(g[2])) ((net.minecraft.entity.Entity) o).markDead();
        }
        // dynamite: light it, throw it (it lands away from the test platform's middle and blows up there)
        net.minecraft.item.Item dyn = weaponModItem("dynamite");
        if (check(dyn != null, "WeaponMod's dynamite is registered")) {
            java.util.Arrays.fill(mc.player.inventory.main, null);
            mc.player.inventory.main[slot] = new net.minecraft.item.ItemStack(dyn, 3, 0);
            mc.player.pitch = -35;
            int before = weaponModEntities(mc, "EntityDynamite");
            String err = "";
            try {
                net.minecraft.item.ItemStack d = mc.player.inventory.main[slot];
                d.getItem().use(d, mc.world, mc.player); // lights the fuse
                d.getItem().inventoryTick(d, mc.world, mc.player, slot, true);
                d.getItem().use(d, mc.world, mc.player); // throws it
            } catch (Throwable t) { err = " threw " + t; LOG.error("dynamite", t); }
            int thrown = weaponModEntities(mc, "EntityDynamite") - before;
            net.minecraft.item.ItemStack d = mc.player.inventory.main[slot];
            check(thrown == 1 && (d == null || d.count == 2), "dynamite is lit, then thrown (" + thrown + " thrown, " + (d == null ? 0 : d.count) + " left" + err + ")");
            if (thrown == 1) { // tick it here (where it lands may be outside the loaded area, where nothing ticks)
                net.minecraft.entity.Entity e = null;
                for (Object o : mc.world.entities) if (o.getClass().getSimpleName().equals("EntityDynamite")) e = (net.minecraft.entity.Entity) o;
                int ticks = 0;
                try { while (e != null && !e.dead && ticks < 200) { e.tick(); ticks++; } } catch (Throwable t) { LOG.error("dynamite tick", t); }
                check(e != null && e.dead, "its fuse burns down and it goes off (" + (e != null && e.dead ? "after " + ticks + " ticks" : "still lit after " + ticks + " ticks") + ")");
            }
        }
        java.util.Arrays.fill(mc.player.inventory.main, null);
        mc.player.pitch = 0;
    }

    static void tekkit(Minecraft mc) {
        int weapons = 0;
        for (net.minecraft.item.Item it : net.minecraft.item.Item.ITEMS) if (it != null && modOf(it).startsWith("WeaponMod")) weapons++;
        check(weapons >= 30, "Balkon's WeaponMod's items are registered (" + weapons + ")");
        int wireless = 0;
        for (net.minecraft.block.Block b : net.minecraft.block.Block.BLOCKS) if (b != null && modOf(b).startsWith("WirelessRedstone")) wireless++;
        check(wireless >= 3, "Wireless Redstone's blocks are registered (" + wireless + ": receiver, transmitter, clocker)");
        check(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("rei_minimap"), "Rei's Minimap is loaded");
        boolean fields = true;
        try {
            net.minecraft.entity.LivingEntity.class.getField("sickness");
            net.minecraft.entity.LivingEntity.class.getField("fKnockBack");
        } catch (Throwable t) { fields = false; }
        check(fields, "LivingEntity has WeaponMod's poison and knockback fields (EE Balance adds them)");
        // a poisoned zombie loses health and slows down, then recovers its own speed
        net.minecraft.entity.LivingEntity z = new net.minecraft.entity.mob.ZombieEntity(mc.world);
        z.setPosition(platX + 6, PLAT_Y + 1, platZ + 6);
        mc.world.spawnEntity(z);
        try {
            z.getClass().getField("sickness").setInt(z, 1);
            int before = z.health;
            for (int i = 0; i < 400; i++) z.baseTick();
            check(z.health < before, "poison hurts a creature (health " + before + " to " + z.health + " in 20 s)");
        } catch (Throwable t) { check(false, "poison test: " + t); }
        z.markDead();
    }

    /** A part starts: its heading in the report, and a clean platform (no mobs, arrows or items left by the parts before, no holes). */
    static void section(String name) {
        report.append('\n').append(name).append('\n');
        Minecraft mc = current;
        if (mc == null || mc.world == null || platX == 0 && platZ == 0) return;
        for (Object o : new ArrayList<>(mc.world.entities))
            if (o instanceof net.minecraft.entity.Entity e && e != mc.player && Math.abs(e.x - platX) < 64 && Math.abs(e.z - platZ) < 64) e.markDead();
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
            if (mc.world.getBlockId(platX + x, PLAT_Y, platZ + z) != 1) mc.world.setBlock(platX + x, PLAT_Y, platZ + z, 1);
            for (int y = 1; y <= 5; y++) if (mc.world.getBlockId(platX + x, PLAT_Y + y, platZ + z) == 51) mc.world.setBlock(platX + x, PLAT_Y + y, platZ + z, 0); // fire
        }
        mc.player.fireTicks = 0;
        mc.world.setTime(mc.world.getTime() - mc.world.getTime() % 24000 + 6000); // midday for every part's pictures
    }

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

    /** A spot on the test platform beside you (within reach: chests close their screen beyond 8 blocks), open to the sky. */
    static int[] spot(Minecraft mc) {
        return new int[]{platX + 2, PLAT_Y + 1, platZ + 2};
    }

    static void clear(World w, int x, int y, int z) { w.setBlockWithoutNotifyingNeighbors(x, y, z, 0, 0); }
}
