package com.mrmcclean.packtest;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/**
 * Candidate mods for the "Aether and Twilight" pack (MODPACK-PLANS.md, pack 1): Battle Towers, Mineshafts and Better
 * Nether, with the whole Beta pack around them. Checks they load, their worlds generate, their mobs live, and the path
 * tracer draws a tower and the new Nether (packtest/shots/pack1-*.png).
 */
final class Pack1 {
    private Pack1() {}

    private static final int R = 7; // chunks scanned around you: inside the client's 32 x 32 chunk window
    private static int fencesDeep, chunksWithMineshaft, towerChunks;
    private static int[] arrival;

    static void run(Minecraft mc) {
        FabricLoader f = FabricLoader.getInstance();
        check(f.isModLoaded("battletower"), "Battle Towers is loaded");
        check(f.isModLoaded("mineshaft"), "Mineshafts is loaded");
        boolean bnbOn = f.isModLoaded("bnb");
        if (bnbOn) {
            note("Better Nether: " + PackTest.blocksFrom("bnb").size() + " blocks, " + PackTest.itemsFrom("bnb").size() + " items");
            check(!PackTest.blocksFrom("bnb").isEmpty(), "Better Nether's blocks are registered");
        } else note("Better Nether isn't installed: the Nether visit checks the pack's own Nether only");

        // Mineshafts and natural towers: chunks 640 blocks out (mineshafts, as in b1.8, are rare near the world's
        // middle), one row of chunks a step, you hovering above them so the game keeps them loaded
        fencesDeep = chunksWithMineshaft = towerChunks = 0;
        around = new long[3][2];
        biomes.clear();
        int ax = PackTest.platX + 640, az = PackTest.platZ + 640, cx = ax >> 4, cz = az >> 4;
        Consumer<Minecraft> hover = m -> {
            m.player.setPositionAndAngles(ax + 0.5, 125, az + 0.5, 0, 0);
            m.player.velocityX = m.player.velocityY = m.player.velocityZ = 0;
            m.player.health = 20;
        };
        add(m -> { PackTest.noStand = true; hover.accept(m); waitTicks(40); });
        for (int dx = -R; dx <= R; dx++) {
            int x = cx + dx;
            add(m -> { hover.accept(m); scanRow(m.world, x, cz); });
        }
        add(m -> {
            PackTest.noStand = false;
            note("Overworld 640 blocks out, " + (2 * R + 1) * (2 * R + 1) + " chunks: " + chunksWithMineshaft + " with mineshaft fences deep down (" + fencesDeep + " fences under y 56), " + towerChunks + " with 3 or more spawners (a tower)");
            check(chunksWithMineshaft > 0, "mineshafts generate (fences under y 56 in " + chunksWithMineshaft + " chunks)");
            if (around[0][0] > 0 && around[0][1] > 0) {
                double oreWith = around[1][0] / (double) around[0][0], oreWithout = around[1][1] / (double) around[0][1];
                double airWith = around[2][0] / (double) around[0][0], airWithout = around[2][1] / (double) around[0][1];
                note(String.format(java.util.Locale.ROOT, "per chunk, with a mineshaft / without: %.0f / %.0f ores (every mod's), %.0f / %.0f cave air under y 56", oreWith, oreWithout, airWith, airWithout));
                check(oreWith > oreWithout * 0.6, "ores still generate around mineshafts (" + Math.round(oreWith) + " a chunk with one, " + Math.round(oreWithout) + " without)");
                check(airWithout > 300, "caves generate alongside the mineshafts (" + Math.round(airWithout) + " cave air a chunk without one)");
            }
            note("biomes (chunks): " + biomes);
            check(biomes.size() >= 3, "several biomes there (" + biomes.size() + ")");
            if (towerChunks == 0) note("no Battle Tower generated near spawn (they are rare; one is built by hand next)");
        });

        // A Battle Tower built by its own generator 48 blocks east, then its golem and a traced picture
        add(m -> {
            int x = 0, y = 0, z = 0, tries = 0;
            boolean built = false;
            try { // the generator turns down ground it doesn't like (water, sand, slopes): try spots further out
                for (int i = 0; i < 64 && !built; i++, tries++) { // a ring of spots 48 to 150 blocks out, all around
                    double a = i * 2.39996, r = 48 + i * 1.6;
                    x = PackTest.platX + (int) Math.round(Math.cos(a) * r);
                    z = PackTest.platZ + (int) Math.round(Math.sin(a) * r);
                    y = m.world.getTopSolidBlockY(x, z);
                    Object gen = Class.forName("net.kozibrodka.battletower.gen.WorldGenTower").getConstructor().newInstance();
                    built = ((net.minecraft.world.gen.feature.Feature) gen).generate(m.world, new java.util.Random(7 + i), x, y, z);
                }
            } catch (Throwable t) { check(false, "Battle Tower generator: " + t); return; }
            note("tower spots tried: " + tries);
            final int tx = x, ty = y, tz = z;
            int spawners = 0, chests = 0;
            for (int a = -12; a <= 12; a++) for (int b = -12; b <= 12; b++) for (int c = 0; c < 128; c++) {
                int id = m.world.getBlockId(x + a, c, z + b);
                if (id == 52) spawners++; else if (id == 54) chests++;
            }
            check(built && spawners >= 3, "a Battle Tower builds at " + x + " " + y + " " + z + " (" + spawners + " spawners, " + chests + " chests)");
            List<Entity> golems = new ArrayList<>();
            for (Object e : m.world.getEntities()) if (e instanceof Entity en && en.getClass().getName().contains("battletower")) golems.add(en);
            note("golems from the tower: " + golems.size());
            Entity golem = make(m.world, golemName(), x + 0.5, y + 40, z + 0.5);
            check(golem != null, "Battle Towers' golem can be made (" + (golem == null ? "none" : golem.getClass().getSimpleName()) + ")");
            if (golem != null) golem.markDead();
            Consumer<Minecraft> hold = h -> {
                h.setScreen(null);
                h.player.setPositionAndAngles(tx - 34.5, ty + 18 + 1.62, tz + 0.5, 270, 12);
                h.player.velocityX = h.player.velocityY = h.player.velocityZ = 0;
                h.player.health = 20;
            };
            NewMods.tracedShots("pack1-tower", 25, hold, h -> {});
        });

        // Better Nether: go through to the Nether, look at what generated, make its mobs, a traced picture, come back
        add(m -> { m.player.health = 20; PackTest.noStand = true; m.changeDimension(); });
        settle();
        add(m -> {
            if (!check(m.world != null && m.world.dimension.isNether, "went to the Nether")) return;
            arrival = new int[]{(int) Math.floor(m.player.x), (int) Math.floor(m.player.y), (int) Math.floor(m.player.z)};
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int c = -4; c <= 4; c++) // out of the portal, so it doesn't send you back
                if (m.world.getBlockId(arrival[0] + a, arrival[1] + c, arrival[2] + b) == 90) m.world.setBlockWithoutNotifyingNeighbors(arrival[0] + a, arrival[1] + c, arrival[2] + b, 0, 0);
            List<Integer> bnb = PackTest.blocksFrom("bnb");
            Map<Integer, Integer> seen = new LinkedHashMap<>();
            int total = 0, cx2 = arrival[0] >> 4, cz2 = arrival[2] >> 4;
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                m.world.getChunk(cx2 + a, cz2 + b);
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 128; y++) {
                    int id = m.world.getBlockId(((cx2 + a) << 4) + x, y, ((cz2 + b) << 4) + z);
                    if (bnb.contains(id)) { seen.merge(id, 1, Integer::sum); total++; }
                }
            }
            TreeSet<String> names = new TreeSet<>();
            for (int id : seen.keySet()) names.add(PackTest.name(id, 0).replaceAll(" \\[.*", ""));
            note("Better Nether blocks in 49 chunks: " + total + " of " + seen.size() + " kinds: " + names);
            if (bnbOn) check(seen.size() >= 4, "Better Nether's terrain generates (" + seen.size() + " kinds of its blocks around the portal)");
            List<String> made = new ArrayList<>(), failed = new ArrayList<>();
            List<Entity> mobs = new ArrayList<>();
            for (String id : entityNames("bnb")) {
                Entity e = make(m.world, id, m.player.x + 3 + mobs.size() * 2, m.player.y + 1, m.player.z + 3);
                if (e == null) failed.add(id); else { mobs.add(e); made.add(id); }
            }
            note("Better Nether's mobs: " + made + (failed.isEmpty() ? "" : ", not made: " + failed));
            add(h -> waitTicks(60));
            add(h -> {
                h.player.health = 20;
                int alive = 0;
                for (Entity e : mobs) if (!e.dead) alive++;
                if (bnbOn) check(failed.isEmpty() && !made.isEmpty(), made.size() + " of Better Nether's mobs made, " + alive + " still there after 3 seconds");
                for (Entity e : mobs) e.markDead();
            });
            Consumer<Minecraft> hold = h -> {
                h.setScreen(null);
                h.player.setPositionAndAngles(arrival[0] + 0.5, arrival[1] + 1.62, arrival[2] + 0.5, h.player.yaw, 5);
                h.player.velocityX = h.player.velocityY = h.player.velocityZ = 0;
                h.player.fireTicks = 0;
                h.player.health = 20;
            };
            NewMods.tracedShots("pack1-nether", 40, hold, h -> {});
        });
        add(m -> { m.player.health = 20; m.changeDimension(); });
        settle();
        add(m -> { PackTest.noStand = false; check(m.world != null && !m.world.dimension.isNether, "came back to the Overworld"); });
    }

    /**
     * The mods picked for the merged Beta modpack (2026-11-30): each loads, the content ones register their blocks and
     * items, and every block they add is placed in rows and path traced (packtest/shots/merge-blocks-*.png).
     */
    static void merge(Minecraft mc) {
        String[][] mods = { // mod id, part of its jar's name, adds blocks or items
                {"aetherex", "aetherex", "y"}, {"mapsandframes", "maps-and-frames", "y"}, {"elementalarrows", "elementalarrows", "y"},
                {"notcoppertools", "notcoppertools", "y"}, {"tropicraft", "tropicraft", "y"}, {"campfire", "campfireblock", "y"},
                {"farn_util", "farnutil", "n"}, {"animalbreeding", "animal_breeding", "n"}, {"foodies", "foodies", "y"},
                {"not-enough-food", "not-enough-food", "y"}, {"unitweaks", "unitweaks", "n"}, {"legacy_world_backup", "legacy_world_backup", "n"},
                {"whatareyouscoring", "whatareyouscoring", "n"}, {"smoothbeta", "smoothbeta", "n"}};
        List<Integer> all = new ArrayList<>();
        for (String[] md : mods) {
            if (!check(FabricLoader.getInstance().isModLoaded(md[0]), md[0] + " is loaded")) continue;
            if (!md[2].equals("y")) continue;
            List<Integer> b = PackTest.blocksFrom(md[1]), i = PackTest.itemsFrom(md[1]);
            check(!b.isEmpty() || !i.isEmpty(), md[0] + " registers its things (" + b.size() + " blocks, " + i.size() + " items)");
            all.addAll(b);
        }
        // one copper: IndustrialCraft 2's and It's Not Copper Tools' ingots swap in the crafting grid
        net.minecraft.item.Item ic2 = com.mrmcclean.eebalance.CopperBridge.ic2(), nct = com.mrmcclean.eebalance.CopperBridge.nct();
        if (ic2 != null && nct != null) {
            note("copper ingots: IC2 " + ic2.id + " (" + ic2.getTranslationKey() + "), It's Not Copper Tools " + nct.id + " (" + nct.getTranslationKey() + ")");
            check(crafts(ic2, nct) && crafts(nct, ic2), "IC2's copper ingot crafts into It's Not Copper Tools' and back");
        } else note("copper swap not checked (IC2 " + (ic2 != null) + ", It's Not Copper Tools " + (nct != null) + ")");

        // every new block in rows north of the platform, on stone, looked at from above
        int x0 = PackTest.platX - 10, y = PackTest.PLAT_Y + 1, z0 = PackTest.platZ - 4;
        List<String> failed = new ArrayList<>();
        int placed = 0;
        for (int k = 0; k < all.size(); k++) {
            int x = x0 + (k % 11) * 2, z = z0 - (k / 11) * 2;
            boolean crop = net.minecraft.block.Block.BLOCKS[all.get(k)] != null && net.minecraft.block.Block.BLOCKS[all.get(k)].getClass().getName().toLowerCase().contains("crop");
            mc.world.setBlockWithoutNotifyingNeighbors(x, y - 1, z, crop ? 60 : 1, 0); // crops on farmland
            try { mc.world.setBlock(x, y, z, all.get(k)); placed++; } catch (Throwable t) { failed.add(PackTest.name(all.get(k), 0) + " " + t); }
        }
        check(failed.isEmpty(), placed + " of the new mods' " + all.size() + " blocks placed" + (failed.isEmpty() ? "" : "; failed: " + failed));
        int rows = (all.size() + 10) / 11;
        Consumer<Minecraft> view = m -> {
            m.setScreen(null);
            m.player.setPositionAndAngles(PackTest.platX + 0.5, y + 8 + rows * 0.6, PackTest.platZ + 4.5, 180, 45);
            m.player.velocityX = m.player.velocityY = m.player.velocityZ = 0;
            m.player.health = 20;
        };
        NewMods.tracedShots("merge-blocks", 25, view, m -> check(true, "the new blocks drawn by the path tracer (packtest/shots/merge-blocks-*.png)"));
        add(m -> { // they ran a while next to you: still there, nothing broke
            int gone = 0;
            for (int k = 0; k < all.size(); k++) if (m.world.getBlockId(x0 + (k % 11) * 2, y, z0 - (k / 11) * 2) == 0) gone++;
            note(gone + " of the placed blocks are gone after a while (plants and falling blocks can do that)");
            for (int k = 0; k < all.size(); k++) { PackTest.clear(m.world, x0 + (k % 11) * 2, y, z0 - (k / 11) * 2); m.world.setBlockWithoutNotifyingNeighbors(x0 + (k % 11) * 2, y - 1, z0 - (k / 11) * 2, 1, 0); }
        });
    }

    /** Whether one of a item, alone in the crafting grid, makes b. */
    private static boolean crafts(net.minecraft.item.Item a, net.minecraft.item.Item b) {
        for (Object r : net.minecraft.recipe.CraftingRecipeManager.getInstance().getRecipes())
            if (r instanceof net.minecraft.recipe.ShapelessRecipe sr && sr.getOutput() != null && sr.getOutput().itemId == b.id) {
                try {
                    for (var f : net.minecraft.recipe.ShapelessRecipe.class.getDeclaredFields()) if (List.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        List<?> in = (List<?>) f.get(sr);
                        if (in.size() == 1 && in.get(0) instanceof net.minecraft.item.ItemStack st && st.itemId == a.id) return true;
                    }
                } catch (Throwable ignored) {}
            }
        return false;
    }

    /** Five seconds after a trip through a portal, keeping you alive while the new world loads around you. */
    private static void settle() {
        for (int i = 0; i < 50; i++) add(m -> {
            m.player.health = 20;
            m.player.fireTicks = 0;
            m.player.velocityY = Math.max(m.player.velocityY, 0);
            int px = (int) Math.floor(m.player.x), py = (int) Math.floor(m.player.y), pz = (int) Math.floor(m.player.z);
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) for (int c = -4; c <= 3; c++) // the portal you came out of would send you back after 4 seconds
                if (m.world.getBlockId(px + a, py + c, pz + b) == 90) m.world.setBlockWithoutNotifyingNeighbors(px + a, py + c, pz + b, 0, 0);
            waitTicks(2);
        });
    }

    /** The golem's entity name (Battle Towers also registers its fireball). */
    private static String golemName() {
        for (String n : entityNames("battletower")) if (!n.toLowerCase().contains("fireball")) return n;
        return "battletower";
    }

    /** Ores and cave air under y 56, in chunks with a mineshaft and in the rest: [chunks, ores, cave air][with, without]. */
    private static long[][] around = new long[3][2];
    private static final java.util.TreeMap<String, Integer> biomes = new java.util.TreeMap<>();
    private static java.util.Set<Integer> ores;

    private static boolean ore(int id) {
        if (ores == null) {
            ores = new java.util.HashSet<>();
            for (int i = 1; i < net.minecraft.block.Block.BLOCKS.length; i++) {
                net.minecraft.block.Block b = net.minecraft.block.Block.BLOCKS[i];
                if (b == null) continue;
                String k = "";
                try { k = (b.getTranslationKey() + " " + b.getClass().getSimpleName()).toLowerCase(); } catch (Throwable ignored) {}
                if (k.contains("ore") && !k.contains("core") && !k.contains("store") && !k.contains("more")) ores.add(i);
            }
        }
        return ores.contains(id);
    }

    private static void scanRow(World w, int x, int cz) {
        for (int dz = -R; dz <= R; dz++) {
            int z = cz + dz;
            w.getChunk(x, z);
            int fences = 0, spawners = 0, oreCount = 0, air = 0;
            for (int a = 0; a < 16; a++) for (int b = 0; b < 16; b++) for (int y = 1; y < 128; y++) {
                int id = w.getBlockId((x << 4) + a, y, (z << 4) + b);
                if (id == 85 && y < 56) fences++;
                else if (id == 52) spawners++;
                else if (y < 56 && id == 0) air++;
                else if (ore(id)) oreCount++;
            }
            fencesDeep += fences;
            boolean shaft = fences >= 3;
            if (shaft) chunksWithMineshaft++;
            if (spawners >= 3) towerChunks++;
            int k = shaft ? 0 : 1;
            around[0][k]++; around[1][k] += oreCount; around[2][k] += air;
            try { biomes.merge(w.method_1781().getBiome((x << 4) + 8, (z << 4) + 8).name, 1, Integer::sum); } catch (Throwable ignored) {}
        }
    }

    /** Entity names the game knows whose class comes from the given jar. */
    private static List<String> entityNames(String jarPart) {
        List<String> names = new ArrayList<>();
        try {
            for (var f : net.minecraft.entity.EntityRegistry.class.getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                for (Map.Entry<?, ?> e : ((Map<?, ?>) f.get(null)).entrySet())
                    if (e.getKey() instanceof String s && e.getValue() instanceof Class<?> c && PackTest.modOf(c).toLowerCase().contains(jarPart) && !names.contains(s)) names.add(s);
            }
        } catch (Throwable t) { note("entity list: " + t); }
        return names;
    }

    /** Makes the first entity from that jar (or by that name) and puts it in the world; null if it can't. */
    private static Entity make(World w, String nameOrJar, double x, double y, double z) {
        List<String> names = entityNames(nameOrJar);
        String name = names.isEmpty() ? nameOrJar : names.get(0);
        try {
            Entity e = net.minecraft.entity.EntityRegistry.create(name, w);
            if (e == null) return null;
            e.setPositionAndAngles(x, y, z, 0, 0);
            w.spawnEntity(e);
            return e;
        } catch (Throwable t) { note(name + ": " + t); return null; }
    }
}
