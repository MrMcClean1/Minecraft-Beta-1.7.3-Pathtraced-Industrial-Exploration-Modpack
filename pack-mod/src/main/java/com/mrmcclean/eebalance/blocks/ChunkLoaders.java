package com.mrmcclean.eebalance.blocks;

import com.mrmcclean.eebalance.EEBalance;
import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Chunk Loaders: every loader keeps the 3 x 3 chunks around its own loaded (never dropped on a server, loaded again
 * when the world opens) and in the world's active set, so machines, furnaces, crops and saplings there keep going
 * with nobody nearby. The loaders of a world are kept in data/eebalance-chunkloaders.dat in its save folder (one
 * "dimension x y z" per line), so they work from the moment the world opens.
 */
public final class ChunkLoaders {
    private ChunkLoaders() {}

    public static final int RADIUS = 1; // chunks each side of the loader's: 3 x 3

    /** Per save (WorldGenAmounts.storageKey): dimension -> loader positions. */
    private static final Map<Object, Map<Integer, Set<List<Integer>>>> loaders = new WeakHashMap<>();
    private static final Map<World, Integer> lastCheck = new WeakHashMap<>();

    private static Map<Integer, Set<List<Integer>>> of(World world) {
        return loaders.computeIfAbsent(WorldGenAmounts.storageKey(world), k -> load(world));
    }

    private static Set<List<Integer>> here(World world) { return of(world).computeIfAbsent(dim(world), d -> new LinkedHashSet<>()); }

    private static int dim(World world) { try { return world.dimension.id; } catch (Throwable t) { return 0; } }

    private static File file(World world) {
        try {
            File f = ((com.mrmcclean.eebalance.mixin.WorldStorageAccessor) world).eebalance$storage().getWorldPropertiesFile("eebalance-chunkloaders");
            if (f != null && f.getParentFile() != null) f.getParentFile().mkdirs();
            return f;
        } catch (Throwable t) { return null; }
    }

    private static Map<Integer, Set<List<Integer>>> load(World world) {
        Map<Integer, Set<List<Integer>>> m = new HashMap<>();
        File f = file(world);
        if (f == null || !f.isFile()) return m;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] p = line.trim().split("\\s+");
                if (p.length != 4 || line.startsWith("#")) continue;
                m.computeIfAbsent(Integer.parseInt(p[0]), d -> new LinkedHashSet<>()).add(List.of(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])));
            }
        } catch (Exception e) { EEBalance.LOG.warn("Chunk loaders: couldn't read {}: {}", f, e.toString()); }
        return m;
    }

    private static void save(World world) {
        File f = file(world);
        if (f == null) return;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            w.write("# Chunk loaders in this world (EE Balance): dimension x y z\n");
            for (Map.Entry<Integer, Set<List<Integer>>> e : of(world).entrySet())
                for (List<Integer> p : e.getValue()) w.write(e.getKey() + " " + p.get(0) + " " + p.get(1) + " " + p.get(2) + "\n");
        } catch (Exception e) { EEBalance.LOG.warn("Chunk loaders: couldn't save {}: {}", f, e.toString()); }
    }

    public static synchronized void add(World world, int x, int y, int z) {
        if (here(world).add(List.of(x, y, z))) save(world);
    }

    public static synchronized void remove(World world, int x, int y, int z) {
        if (here(world).remove(List.of(x, y, z))) save(world);
    }

    /** How many loaders this world (dimension) has. */
    public static synchronized int count(World world) { return world == null ? 0 : here(world).size(); }

    /** Is chunk (cx, cz) held by a loader? */
    public static synchronized boolean held(World world, int cx, int cz) {
        if (world == null) return false;
        for (List<Integer> p : here(world))
            if (Math.abs((p.get(0) >> 4) - cx) <= RADIUS && Math.abs((p.get(2) >> 4) - cz) <= RADIUS) return true;
        return false;
    }

    /** The chunks the loaders hold, added to the world's active chunks (random ticks: crops, saplings, fire). */
    @SuppressWarnings("unchecked")
    public static synchronized void addActive(World world, Set<?> active) {
        if (world == null || active == null) return;
        Set<List<Integer>> ps = here(world);
        if (ps.isEmpty()) return;
        for (List<Integer> p : ps)
            for (int dx = -RADIUS; dx <= RADIUS; dx++) for (int dz = -RADIUS; dz <= RADIUS; dz++)
                ((Set<Object>) active).add(new ChunkPos((p.get(0) >> 4) + dx, (p.get(2) >> 4) + dz));
    }

    /**
     * Every 10 seconds (and on the world's first tick): load the loaders' chunks if they aren't, and forget loaders
     * that are gone (broken in a way that didn't tell us, or a world edited outside the game).
     */
    public static void tick(World world) {
        if (world == null || world.isRemote) return;
        int t = (int) (world.getTime() % 200);
        Integer last = lastCheck.get(world);
        if (last != null && t != 0) return;
        lastCheck.put(world, t);
        List<List<Integer>> ps;
        synchronized (ChunkLoaders.class) { ps = new ArrayList<>(here(world)); }
        boolean changed = false;
        for (List<Integer> p : ps) {
            int cx = p.get(0) >> 4, cz = p.get(2) >> 4;
            for (int dx = -RADIUS; dx <= RADIUS; dx++) for (int dz = -RADIUS; dz <= RADIUS; dz++)
                try { world.getChunk(cx + dx, cz + dz); } catch (Throwable ignored) {}
            if (PackBlocks.chunkLoader != null && world.getBlockId(p.get(0), p.get(1), p.get(2)) != PackBlocks.chunkLoader.id) {
                synchronized (ChunkLoaders.class) { here(world).remove(p); }
                changed = true;
            }
        }
        if (changed) synchronized (ChunkLoaders.class) { save(world); }
    }
}
