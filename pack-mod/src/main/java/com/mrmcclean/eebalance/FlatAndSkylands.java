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
 * Superflat (no stone) stays as it is.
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
            betaOres(world, cx, cz);
            Random r = new Random(world.getSeed());
            long a = r.nextLong() / 2L * 2L + 1L, b = r.nextLong() / 2L * 2L + 1L;
            r.setSeed(cx * a + cz * b ^ world.getSeed());
            net.modificationstation.stationapi.api.StationAPI.EVENT_BUS.post(
                    net.modificationstation.stationapi.api.event.world.gen.WorldGenEvent.ChunkDecoration.builder()
                            .world(world).worldSource(generator).biome(world.method_1781().getBiome(cx * 16 + 16, cz * 16 + 16))
                            .x(cx * 16).z(cz * 16).random(r).build());
        } catch (Throwable t) {
            EEBalance.LOG.warn("Flat world decoration at chunk {} {}: {}", cx, cz, t.toString());
        }
        chunk.markDirty();
    }
}
