package com.mrmcclean.eebalance;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.gen.feature.ClayOreFeature;
import net.minecraft.world.gen.feature.OreFeature;

import java.util.Random;
import java.util.WeakHashMap;

/**
 * Better World Options' Flat and Skylands worlds with the pack's mods and world amounts. Neither made ores: Flat
 * skips a chunk's decoration altogether (so the mods' world generation, IC2's ores and rubber trees, never ran
 * either), Skylands' own decoration has no ores, and the islands sit above the heights the ores are made at.
 * Here: Beta's ores are made in both (through Beta's ore feature, so world amounts apply), the mods' decoration runs
 * in Flat (StationAPI's event, as other worlds get it), and in Skylands any ore vein is moved to the height of the island's stone where it's being made (Flat's stone
 * runs from the bottom to y 60, like Beta's, so veins stay put there).
 * Flat also gets what Beta's decoration gives a world, since it had none of it: ponds with sand and clay around
 * them, lava lakes and lava and water springs (obsidian, buckets of lava), dungeons, trees (no wood at all before),
 * flowers, grass, mushrooms, pumpkins, sugar cane and cactus. Both get more of
 * IC2's rubber trees, which IC2 makes in few forest chunks (2% of a forest's), so there's resin to be had.
 * Superflat stays as Better World Options makes it (it decorates that one itself, mods included).
 */
public final class FlatAndSkylands {
    private FlatAndSkylands() {}

    private static final WeakHashMap<World, String> TYPE = new WeakHashMap<>();

    /** "Flat", "Skylands" or "" (another world type, Superflat, or no Better World Options). */
    public static String type(World world) {
        if (world == null) return "";
        synchronized (TYPE) {
            String t = TYPE.get(world);
            if (t != null) return t;
            t = "";
            try {
                Object props = world.getProperties();
                String wt = (String) props.getClass().getMethod("bwo_getWorldType").invoke(props);
                if ("Skylands".equals(wt)) t = "Skylands";
                else if ("Flat".equals(wt)) {
                    boolean superflat = false;
                    try {
                        Class<?> ot = Class.forName("com.itselix99.betterworldoptions.api.options.OptionType");
                        for (Object o : ot.getEnumConstants()) {
                            try { superflat |= (Boolean) props.getClass().getMethod("bwo_getBooleanOptionValue", String.class, ot).invoke(props, "Superflat", o); } catch (Throwable ignored) {}
                        }
                    } catch (Throwable ignored) {}
                    t = superflat ? "" : "Flat";
                }
            } catch (Throwable ignored) {}
            if (world.dimension != null && world.dimension.id != 0) t = "";
            TYPE.put(world, t);
            return t;
        }
    }

    public static boolean active(World world) { return !type(world).isEmpty(); }

    /**
     * The stone heights in the column at x, z (or the nearest of a few columns of the chunk with stone): {lowest,
     * highest}, or null when there's no stone there (open sky between islands).
     */
    public static int[] stoneBand(World world, int x, int z) {
        int[][] tries = {{0, 0}, {-4, -4}, {4, 4}, {-4, 4}, {4, -4}, {0, 6}, {6, 0}};
        for (int[] t : tries) {
            int lo = -1, hi = -1;
            for (int y = 1; y < 128; y++) if (world.getBlockId(x + t[0], y, z + t[1]) == Block.STONE.id) { if (lo < 0) lo = y; hi = y; }
            if (lo >= 0 && hi - lo >= 2) return new int[]{lo, hi};
        }
        return null;
    }

    /** An ore vein's height (made for Beta's 0-127) moved into the stone here, or -1 when there's none. */
    public static int remapY(World world, int x, int y, int z) {
        if ("Flat".equals(type(world))) return y; // Flat's stone is where Beta's is (up to y 60): veins stay where Beta puts them
        int[] band = stoneBand(world, x + 8, z + 8);
        if (band == null) return -1;
        int ny = band[0] + (int) ((long) Math.max(0, Math.min(127, y)) * (band[1] - band[0] + 1) / 128);
        return Math.max(band[0], Math.min(band[1], ny)) - 2; // OreFeature draws its vein 2 to 4 above y
    }

    /** Beta's ores for a chunk, as Beta's own decoration makes them (same counts, same random numbers). */
    public static void betaOres(World world, int cx, int cz) {
        Random r = new Random(world.getSeed());
        long a = r.nextLong() / 2L * 2L + 1L, b = r.nextLong() / 2L * 2L + 1L;
        r.setSeed(cx * a + cz * b ^ world.getSeed() ^ 0x5EEDL);
        int x0 = cx * 16, z0 = cz * 16;
        for (int i = 0; i < 10; i++) new ClayOreFeature(32).generate(world, r, x0 + r.nextInt(16), r.nextInt(128), z0 + r.nextInt(16));
        int[][] ores = {{Block.DIRT.id, 32, 20, 128}, {Block.GRAVEL.id, 32, 10, 128}, {Block.COAL_ORE.id, 16, 20, 128}, {Block.IRON_ORE.id, 8, 20, 64},
                {Block.GOLD_ORE.id, 8, 2, 32}, {Block.REDSTONE_ORE.id, 7, 8, 16}, {Block.DIAMOND_ORE.id, 7, 1, 16}};
        for (int[] o : ores)
            for (int i = 0; i < o[2]; i++) new OreFeature(o[0], o[1]).generate(world, r, x0 + r.nextInt(16), r.nextInt(o[3]), z0 + r.nextInt(16));
        new OreFeature(Block.LAPIS_ORE.id, 6).generate(world, r, x0 + r.nextInt(16), r.nextInt(16) + r.nextInt(16), z0 + r.nextInt(16));
    }

    /**
     * A Flat chunk being decorated (Better World Options would skip it): Beta's ores and the mods' decoration, once
     * (the chunk then counts as decorated, and is saved so).
     */
    public static void decorateFlat(World world, ChunkSource generator, Chunk chunk, int cx, int cz) {
        if (chunk == null || chunk.terrainPopulated || !"Flat".equals(type(world))) return;
        chunk.terrainPopulated = true;
        try {
            net.minecraft.block.SandBlock.fallInstantly = true;
            lakesFlat(world, cx, cz);
            betaOres(world, cx, cz);
            shoresFlat(world, cx, cz);
            plantsFlat(world, cx, cz);
            Random r = new Random(world.getSeed());
            long a = r.nextLong() / 2L * 2L + 1L, b = r.nextLong() / 2L * 2L + 1L;
            r.setSeed(cx * a + cz * b ^ world.getSeed());
            net.modificationstation.stationapi.api.StationAPI.EVENT_BUS.post(
                    net.modificationstation.stationapi.api.event.world.gen.WorldGenEvent.ChunkDecoration.builder()
                            .world(world).worldSource(generator).biome(world.method_1781().getBiome(cx * 16 + 16, cz * 16 + 16))
                            .x(cx * 16).z(cz * 16).random(r).build());
            rubberTrees(world, cx, cz);
        } catch (Throwable t) {
            EEBalance.LOG.warn("Flat world decoration at chunk {} {}: {}", cx, cz, t.toString());
        } finally {
            net.minecraft.block.SandBlock.fallInstantly = false;
        }
        chunk.markDirty();
    }

    private static Random chunkRandom(World world, int cx, int cz, long salt) {
        Random r = new Random(world.getSeed() ^ salt);
        long a = r.nextLong() / 2L * 2L + 1L, b = r.nextLong() / 2L * 2L + 1L;
        r.setSeed(cx * a + cz * b ^ world.getSeed() ^ salt);
        return r;
    }

    /** Beta's ponds, lava lakes and dungeons, as often as Beta makes them (world amounts apply: they're Beta's features). */
    public static void lakesFlat(World world, int cx, int cz) {
        Random r = chunkRandom(world, cx, cz, 0x1A4EL);
        int x0 = cx * 16, z0 = cz * 16;
        if (r.nextInt(4) == 0)
            new net.minecraft.world.gen.feature.LakeFeature(Block.WATER.id).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        if (r.nextInt(8) == 0) {
            int x = x0 + r.nextInt(16) + 8, y = r.nextInt(r.nextInt(120) + 8), z = z0 + r.nextInt(16) + 8;
            if (y < 64 || r.nextInt(10) == 0) new net.minecraft.world.gen.feature.LakeFeature(Block.LAVA.id).generate(world, r, x, y, z);
        }
        // a dungeon now and then: Beta's needs a cave to open onto, and Flat's ground is solid, so a short tunnel is dug
        // through where it goes (filled in again if the dungeon doesn't fit)
        if (r.nextInt(25) == 0) { // Beta's rate: about one dungeon in 25 to 35 chunks (counted in Default and Superflat worlds)
            int x = x0 + r.nextInt(16) + 8, y = 10 + r.nextInt(40), z = z0 + r.nextInt(16) + 8;
            java.util.List<int[]> dug = new java.util.ArrayList<>();
            for (int dx = -7; dx <= 7; dx++) for (int dy = 0; dy <= 1; dy++)
                if (world.getBlockId(x + dx, y + dy, z) == Block.STONE.id) { world.setBlockWithoutNotifyingNeighbors(x + dx, y + dy, z, 0); dug.add(new int[]{x + dx, y + dy, z}); }
            if (!new net.minecraft.world.gen.feature.DungeonFeature().generate(world, r, x, y, z))
                for (int[] d : dug) if (world.getBlockId(d[0], d[1], d[2]) == 0) world.setBlockWithoutNotifyingNeighbors(d[0], d[1], d[2], Block.STONE.id);
        }
    }

    /**
     * Sand on a pond's shore and part of its bed, then Beta's clay in the water (Flat's ground is all grass and dirt:
     * no sand for glass otherwise, and Beta's clay only grows where water meets sand).
     */
    public static void shoresFlat(World world, int cx, int cz) {
        Random r = chunkRandom(world, cx, cz, 0x5A4DL);
        int x0 = cx * 16 + 8, z0 = cz * 16 + 8;
        java.util.List<int[]> water = new java.util.ArrayList<>(), surface = new java.util.ArrayList<>(), sand = new java.util.ArrayList<>();
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int top = 127;
            while (top > 1 && world.getBlockId(x, top, z) == 0) top--;
            int id = world.getBlockId(x, top, z);
            if (id == Block.WATER.id || id == Block.FLOWING_WATER.id) {
                int bed = top - 1;
                while (bed > 1 && (world.getBlockId(x, bed, z) == Block.WATER.id || world.getBlockId(x, bed, z) == Block.FLOWING_WATER.id)) bed--;
                water.add(new int[]{x, bed + 1, z}); // the deepest water: clay grows in the sand around it
                surface.add(new int[]{x, top, z});
                int b = world.getBlockId(x, bed, z);
                if ((b == Block.DIRT.id || b == Block.GRASS_BLOCK.id) && r.nextInt(3) != 0) world.setBlockWithoutNotifyingNeighbors(x, bed, z, Block.SAND.id);
            } else if (id == Block.GRASS_BLOCK.id || id == Block.DIRT.id) {
                boolean shore = false;
                for (int dx = -2; dx <= 2 && !shore; dx++) for (int dz = -2; dz <= 2 && !shore; dz++)
                    for (int dy = 0; dy <= 1 && !shore; dy++) {
                        int n = world.getBlockId(x + dx, top + dy, z + dz);
                        shore = n == Block.WATER.id || n == Block.FLOWING_WATER.id;
                    }
                if (shore) {
                    sand.add(new int[]{x, top, z});
                    world.setBlockWithoutNotifyingNeighbors(x, top, z, Block.SAND.id);
                    if (world.getBlockId(x, top - 1, z) == Block.DIRT.id) world.setBlockWithoutNotifyingNeighbors(x, top - 1, z, Block.SAND.id);
                    if (world.getBlockId(x, top + 1, z) == Block.GRASS.id) world.setBlockWithoutNotifyingNeighbors(x, top + 1, z, 0);
                }
            }
        }
        if (water.isEmpty()) return;
        // sugar cane and cactus where they can grow: beside the water, and on the shore's sand (Beta's own patches
        // pick heights at random, which on this flat ground almost never land on the shore)
        for (int i = 0; i < 10; i++) {
            int[] w = surface.get(r.nextInt(surface.size()));
            new net.minecraft.world.gen.feature.SugarCanePatchFeature().generate(world, r, w[0], w[1] + 1, w[2]);
        }
        // cactus: on shore sand with open air on all four sides (as Beta's cactus needs), 1 to 3 high, a few per pond
        if (!sand.isEmpty() && r.nextInt(2) == 0) {
            int placed = 0;
            for (int i = 0; i < 20 && placed < 1 + r.nextInt(3); i++) {
                int[] w = sand.get(r.nextInt(sand.size()));
                int x = w[0], y = w[1] + 1, z = w[2];
                if (world.getBlockId(x, y - 1, z) != Block.SAND.id || world.getBlockId(x, y, z) != 0) continue;
                if (world.getBlockId(x + 1, y, z) != 0 || world.getBlockId(x - 1, y, z) != 0 || world.getBlockId(x, y, z + 1) != 0 || world.getBlockId(x, y, z - 1) != 0) continue;
                int h = 1 + r.nextInt(r.nextInt(3) + 1);
                for (int k = 0; k < h && world.getBlockId(x, y + k, z) == 0; k++) world.setBlockWithoutNotifyingNeighbors(x, y + k, z, Block.CACTUS.id);
                placed++;
            }
        }
        for (int i = 0; i < 6; i++) {
            int[] w = water.get(r.nextInt(water.size()));
            // a patch of clay in the bed's sand, as Beta's clay feature makes one (it centres its patch 8 blocks off)
            int rad = 1 + r.nextInt(2);
            for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) for (int dy = -2; dy <= 0; dy++)
                if (dx * dx + dz * dz <= rad * rad + 1 && world.getBlockId(w[0] + dx, w[1] - 1 + dy, w[2] + dz) == Block.SAND.id)
                    world.setBlockWithoutNotifyingNeighbors(w[0] + dx, w[1] - 1 + dy, w[2] + dz, Block.CLAY.id);
        }
    }

    /** Beta's surface decoration for a Flat chunk, as Beta's own generator does it for its biome (no lakes or caves). */
    public static void plantsFlat(World world, int cx, int cz) {
        Random r = chunkRandom(world, cx, cz, 0x7EEE5L);
        int x0 = cx * 16, z0 = cz * 16;
        net.minecraft.world.biome.Biome bi = world.method_1781().getBiome(x0 + 16, z0 + 16);
        int extra = (int) ((r.nextDouble() * 4.0 + 4.0) / 3.0);
        int trees = r.nextInt(10) == 0 ? 1 : 0;
        if (bi == net.minecraft.world.biome.Biome.FOREST || bi == net.minecraft.world.biome.Biome.RAINFOREST || bi == net.minecraft.world.biome.Biome.TAIGA) trees += extra + 5;
        if (bi == net.minecraft.world.biome.Biome.SEASONAL_FOREST) trees += extra + 2;
        if (bi == net.minecraft.world.biome.Biome.DESERT || bi == net.minecraft.world.biome.Biome.TUNDRA) trees -= 20;
        // Plains: Beta grows none there, and a Flat world is all plains: a tree every few chunks, so there's wood
        if (bi == net.minecraft.world.biome.Biome.PLAINS) trees = r.nextInt(3) == 0 ? 1 : 0;
        for (int i = 0; i < trees; i++) {
            int x = x0 + r.nextInt(16) + 8, z = z0 + r.nextInt(16) + 8;
            net.minecraft.world.gen.feature.Feature f = bi.getRandomTreeFeature(r);
            f.prepare(1.0, 1.0, 1.0);
            f.generate(world, r, x, world.getTopY(x, z), z);
        }
        int flowers = bi == net.minecraft.world.biome.Biome.FOREST || bi == net.minecraft.world.biome.Biome.TAIGA ? 2 : bi == net.minecraft.world.biome.Biome.SEASONAL_FOREST ? 4 : bi == net.minecraft.world.biome.Biome.PLAINS ? 3 : 0;
        for (int i = 0; i < flowers; i++) new net.minecraft.world.gen.feature.PlantPatchFeature(Block.DANDELION.id).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        int grass = bi == net.minecraft.world.biome.Biome.RAINFOREST || bi == net.minecraft.world.biome.Biome.PLAINS ? 10 : bi == net.minecraft.world.biome.Biome.FOREST || bi == net.minecraft.world.biome.Biome.SEASONAL_FOREST ? 2 : bi == net.minecraft.world.biome.Biome.TAIGA ? 1 : 0;
        for (int i = 0; i < grass; i++) new net.minecraft.world.gen.feature.GrassPatchFeature(Block.GRASS.id, bi == net.minecraft.world.biome.Biome.RAINFOREST && r.nextInt(3) != 0 ? 2 : 1).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        if (r.nextInt(2) == 0) new net.minecraft.world.gen.feature.PlantPatchFeature(Block.ROSE.id).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        if (r.nextInt(4) == 0) new net.minecraft.world.gen.feature.PlantPatchFeature(Block.BROWN_MUSHROOM.id).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        if (r.nextInt(8) == 0) new net.minecraft.world.gen.feature.PlantPatchFeature(Block.RED_MUSHROOM.id).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        if (r.nextInt(32) == 0) new net.minecraft.world.gen.feature.PumpkinPatchFeature().generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        // sugar cane beside water, cactus on sand (the ponds' shores), and the springs in the caves
        for (int i = 0; i < 10; i++) new net.minecraft.world.gen.feature.SugarCanePatchFeature().generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        if (r.nextInt(4) == 0) new net.minecraft.world.gen.feature.CactusPatchFeature().generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(128), z0 + r.nextInt(16) + 8);
        for (int i = 0; i < 50; i++) new net.minecraft.world.gen.feature.SpringFeature(Block.FLOWING_WATER.id).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(r.nextInt(120) + 8), z0 + r.nextInt(16) + 8);
        for (int i = 0; i < 20; i++) new net.minecraft.world.gen.feature.SpringFeature(Block.FLOWING_LAVA.id).generate(world, r, x0 + r.nextInt(16) + 8, r.nextInt(r.nextInt(r.nextInt(112) + 8) + 8), z0 + r.nextInt(16) + 8);
    }

    private static Object rubberTree;
    private static boolean rubberLooked;

    /**
     * IC2's rubber trees, more of them (Flat and Skylands): by biome, a swamp's chunk most often, a forest's often, open
     * land now and then, never desert or snow. Grown with IC2's own tree (through WorldGenHook, which stops over open sky).
     */
    public static void rubberTrees(World world, int cx, int cz) {
        if (!rubberLooked) {
            rubberLooked = true;
            for (String n : new String[]{"ic2.WorldGenRubTree", "net.minecraft.WorldGenRubTree"})
                try { rubberTree = Class.forName(n).getConstructor().newInstance(); break; } catch (Throwable ignored) {}
        }
        if (rubberTree == null) return;
        Random r = chunkRandom(world, cx, cz, 0x2B8E2L);
        int x0 = cx * 16, z0 = cz * 16;
        net.minecraft.world.biome.Biome bi = world.method_1781().getBiome(x0 + 16, z0 + 16);
        int chance = bi == net.minecraft.world.biome.Biome.SWAMPLAND ? 50 : bi == net.minecraft.world.biome.Biome.RAINFOREST ? 30
                : bi == net.minecraft.world.biome.Biome.FOREST || bi == net.minecraft.world.biome.Biome.SEASONAL_FOREST || bi == net.minecraft.world.biome.Biome.TAIGA ? 15
                : bi == net.minecraft.world.biome.Biome.DESERT || bi == net.minecraft.world.biome.Biome.ICE_DESERT || bi == net.minecraft.world.biome.Biome.TUNDRA ? 0 : 5;
        if ("Skylands".equals(type(world))) chance *= 2; // islands: less ground per chunk to grow on
        if (r.nextInt(100) >= chance) return;
        // start on grass (Skylands: most columns are open sky, and IC2's tree gives up after a few misses)
        for (int k = 0; k < 24; k++) {
            int x = x0 + 8 + r.nextInt(16), z = z0 + 8 + r.nextInt(16), top = 127;
            while (top > 0 && world.getBlockId(x, top, z) == 0) top--;
            if (world.getBlockId(x, top, z) != Block.GRASS_BLOCK.id) continue;
            WorldGenHook.generate(rubberTree, world, r, x, 4 + r.nextInt(5), z);
            return;
        }
    }
}
