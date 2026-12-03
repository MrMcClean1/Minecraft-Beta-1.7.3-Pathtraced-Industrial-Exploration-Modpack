package com.mrmcclean.eebalance;

import java.lang.reflect.Field;
import java.util.List;

/** Small fixes for the pack's classic ModLoader mods, done by reflection (they're loaded after the pack's mixins). */
public final class PackModFixes {
    /** It's Not Copper Tools' block registration may run (blocks.PackBlocks.notCopperToolsLast). */
    public static boolean nctBlocksNow;

    /** While on, the world queues no relighting (mixin.NoRelightMixin; set by NctLeavesQueueMixin). */
    public static boolean noRelight;

    /** Depth of active chunk decoration (ChunkCacheFlatMixin / ServerChunkCacheFlatMixin); defers NCT leaf distance BFS. */
    public static int decoratingDepth;
    private static long[] deferredLeaves = new long[1024];
    private static int deferredCount;
    private static boolean nctLeafLookupDone;
    private static Class<?> nctLeavesClass;
    private static net.modificationstation.stationapi.api.state.property.IntProperty nctDistanceProp;
    private static net.modificationstation.stationapi.api.state.property.BooleanProperty nctPersistentProp;
    private static final java.util.IdentityHashMap<net.minecraft.block.Block, Boolean> logBlockCache = new java.util.IdentityHashMap<>();
    private static final int[][] DIRS6 = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};

    public static void beginDecorate() {
        decoratingDepth++;
    }

    public static void endDecorate(net.minecraft.world.World world) {
        if (decoratingDepth > 0) decoratingDepth--;
        if (decoratingDepth == 0 && deferredCount > 0) {
            flushNctLeaves(world);
        }
    }

    public static void deferNctLeaf(int x, int y, int z) {
        if (y < 0 || y > 255) return;
        if (deferredCount >= deferredLeaves.length) {
            deferredLeaves = java.util.Arrays.copyOf(deferredLeaves, deferredLeaves.length * 2);
        }
        deferredLeaves[deferredCount++] = packPos(x, y, z);
    }

    private static long packPos(int x, int y, int z) {
        return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (z & 0x3FFFFFF)) << 12) | (y & 0xFFF);
    }

    private static int unpackX(long p) { int v = (int) (p >> 38); return v >= 0x2000000 ? v - 0x4000000 : v; }
    private static int unpackZ(long p) { int v = (int) ((p >> 12) & 0x3FFFFFFL); return v >= 0x2000000 ? v - 0x4000000 : v; }
    private static int unpackY(long p) { return (int) (p & 0xFFFL); }

    private static boolean ensureNctLeafProps() {
        if (!nctLeafLookupDone) {
            nctLeafLookupDone = true;
            try {
                nctLeavesClass = Class.forName("io.github.GlacialSkyfarer.notcoppertools.block.NCTLeavesBlock");
                nctDistanceProp = (net.modificationstation.stationapi.api.state.property.IntProperty) nctLeavesClass.getField("DISTANCE").get(null);
                nctPersistentProp = (net.modificationstation.stationapi.api.state.property.BooleanProperty) nctLeavesClass.getField("PERSISTENT").get(null);
            } catch (Throwable ignored) {
                nctLeavesClass = null;
            }
        }
        return nctLeavesClass != null && nctDistanceProp != null && nctPersistentProp != null;
    }

    private static boolean isLogState(net.modificationstation.stationapi.api.block.BlockState st) {
        net.minecraft.block.Block b = st.getBlock();
        Boolean cached = logBlockCache.get(b);
        if (cached != null) return cached;
        boolean res = st.isIn(net.modificationstation.stationapi.api.registry.tag.BlockTags.LOGS);
        logBlockCache.put(b, res);
        return res;
    }

    /**
     * Single-pass multi-source BFS for all NCT leaves placed during chunk decoration.
     * Avoids thousands of redundant recursive/queued updateDistance calls per tree while setting exact distances (1..7).
     */
    private static void flushNctLeaves(net.minecraft.world.World world) {
        int count = deferredCount;
        deferredCount = 0;
        if (world == null || count == 0 || !ensureNctLeafProps()) return;
        java.util.HashMap<Long, Integer> distMap = new java.util.HashMap<>(count * 2);
        long[] queue = new long[count];
        int qHead = 0, qTail = 0;
        // Collect unique non-persistent NCT leaves and seed distance from adjacent logs or already-settled leaves
        for (int i = 0; i < count; i++) {
            long key = deferredLeaves[i];
            if (distMap.containsKey(key)) continue;
            int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
            if (!world.isPosLoaded(x, y, z)) continue;
            net.modificationstation.stationapi.api.block.BlockState st = world.getBlockState(x, y, z);
            if (!nctLeavesClass.isInstance(st.getBlock())) continue;
            if (Boolean.TRUE.equals(st.get(nctPersistentProp))) continue;
            distMap.put(key, 7);
        }
        if (distMap.isEmpty()) return;
        for (java.util.Map.Entry<Long, Integer> e : distMap.entrySet()) {
            long key = e.getKey();
            int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
            int best = 7;
            for (int[] d : DIRS6) {
                int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                if (ny < 0 || ny > 127) continue;
                long nKey = packPos(nx, ny, nz);
                if (distMap.containsKey(nKey)) continue; // deferred leaf: resolved by BFS
                if (!world.isPosLoaded(nx, ny, nz)) continue;
                net.modificationstation.stationapi.api.block.BlockState nSt = world.getBlockState(nx, ny, nz);
                if (isLogState(nSt)) {
                    best = 1;
                    break;
                }
                if (nctLeavesClass.isInstance(nSt.getBlock())) {
                    int nd = nSt.get(nctDistanceProp);
                    if (nd >= 1 && nd + 1 < best) best = nd + 1;
                }
            }
            if (best < 7) {
                e.setValue(best);
                if (qTail >= queue.length) queue = java.util.Arrays.copyOf(queue, queue.length * 2);
                queue[qTail++] = key;
            }
        }
        // BFS outward through deferred leaves (levels 1..6)
        while (qHead < qTail) {
            long key = queue[qHead++];
            int cur = distMap.get(key);
            if (cur >= 6) continue;
            int nextD = cur + 1;
            int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
            for (int[] d : DIRS6) {
                int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                if (ny < 0 || ny > 127) continue;
                long nKey = packPos(nx, ny, nz);
                Integer prev = distMap.get(nKey);
                if (prev != null && prev > nextD) {
                    distMap.put(nKey, nextD);
                    if (qTail >= queue.length) queue = java.util.Arrays.copyOf(queue, queue.length * 2);
                    queue[qTail++] = nKey;
                }
            }
        }
        // Write final distances once with relighting suppressed
        boolean prevNoRelight = noRelight;
        noRelight = true;
        try {
            for (java.util.Map.Entry<Long, Integer> e : distMap.entrySet()) {
                long key = e.getKey();
                int finalDist = e.getValue();
                int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
                net.modificationstation.stationapi.api.block.BlockState st = world.getBlockState(x, y, z);
                if (nctLeavesClass.isInstance(st.getBlock()) && st.get(nctDistanceProp) != finalDist) {
                    world.setBlockStateWithoutNotifyingNeighbors(x, y, z, st.with(nctDistanceProp, finalDist));
                }
            }
        } finally {
            noRelight = prevNoRelight;
        }
    }

    private static net.minecraft.item.Item[] nctDiscs;

    /**
     * It's Not Copper Tools adds music discs to dungeon chests by patching Beta's dungeon code at the same spot Apron
     * patches, which crashed the game, so the pack's copy of it leaves that patch out (notcoppertools-*-betapt.jar)
     * and the discs are put in here instead: a dungeon chest's music disc becomes any of the discs, Beta's two and
     * It's Not Copper Tools' ten, as its own patch did.
     */
    public static void nctDungeonDiscs(net.minecraft.world.World world, java.util.Random random, int x, int y, int z) {
        if (nctDiscs == null) {
            java.util.List<net.minecraft.item.Item> l = new java.util.ArrayList<>();
            try {
                for (java.lang.reflect.Field f : Class.forName("io.github.GlacialSkyfarer.notcoppertools.item.Items").getFields())
                    if (f.getName().startsWith("MUSIC_DISC_") && f.get(null) instanceof net.minecraft.item.Item i) l.add(i);
            } catch (Throwable notInstalled) {}
            if (!l.isEmpty()) { l.add(net.minecraft.item.Item.RECORD_THIRTEEN); l.add(net.minecraft.item.Item.RECORD_CAT); }
            nctDiscs = l.toArray(new net.minecraft.item.Item[0]);
        }
        if (nctDiscs.length == 0) return;
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = 0; dy <= 1; dy++) {
            if (!(world.getBlockEntity(x + dx, y + dy, z + dz) instanceof net.minecraft.block.entity.ChestBlockEntity chest)) continue;
            for (int i = 0; i < chest.size(); i++) {
                net.minecraft.item.ItemStack s = chest.getStack(i);
                if (s != null && (s.itemId == net.minecraft.item.Item.RECORD_THIRTEEN.id || s.itemId == net.minecraft.item.Item.RECORD_CAT.id))
                    chest.setStack(i, new net.minecraft.item.ItemStack(nctDiscs[random.nextInt(nctDiscs.length)]));
            }
        }
    }

    private PackModFixes() {}

    /** A classic mod's class: Apron's remapper moves classes out of the default package into net.minecraft. */
    private static Class<?> find(String name) {
        for (String n : new String[] {"net.minecraft." + name, name})
            try {
                return Class.forName(n, false, PackModFixes.class.getClassLoader());
            } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Block Helper checks for a newer version and says so in chat at every world join. The pack pins its mods, so that
     * line can never be acted on: the check's result is never shown (Block Helper's "updatecheck" setting, kept off).
     * Run when the title screen opens, after Block Helper has read its settings.
     */
    public static void quietBlockHelper() {
        Class<?> bh = find("mod_BlockHelper");
        if (bh == null) return;
        try {
            Object updater = bh.getField("UPDATER").get(null);
            if (updater != null) updater.getClass().getField("notify").setBoolean(updater, false);
        } catch (Throwable t) {
            EEBalance.LOG.warn("Block Helper's update message: {}", t.toString());
        }
    }

    private static boolean mineFactoryDone;

    /**
     * MineFactory Reloaded's moving conveyor and harvester faces. The pack ships AnimateBlockFaces=false: then the mod
     * adds still pictures for those faces, which is what gives them a real sprite under StationAPI (with true it adds
     * only animations, whose placeholder texture numbers landed on the grass block's top). Here its animations are
     * added on top of the still pictures, once, just before Apron hands animations to StationAPI's atlas
     * (ApronAnimationSpriteMixin then finds the sprite each one belongs to).
     */
    public static void mineFactoryAnimations() {
        if (mineFactoryDone) return;
        mineFactoryDone = true;
        Class<?> mf = find("mod_MineFactory");
        Class<?> ml;
        try { ml = Class.forName("modloader.ModLoader", false, PackModFixes.class.getClassLoader()); } catch (Throwable t) { ml = null; }
        if (mf == null || ml == null) return;
        try {
            Field animate = mf.getField("AnimateBlockFaces");
            if (animate.getBoolean(null)) { EEBalance.LOG.info("MineFactory animates its own faces"); return; }
            Object mod = null;
            for (Object m : (List<?>) ml.getMethod("getLoadedMods").invoke(null)) if (mf.isInstance(m)) mod = m;
            if (mod == null) { EEBalance.LOG.info("MineFactory: mod instance not found"); return; }
            animate.setBoolean(null, true);
            try {
                for (java.lang.reflect.Method m : mf.getMethods())
                    if (m.getName().equals("RegisterAnimation") && m.getParameterCount() == 1) { m.invoke(mod, (Object) null); break; }
            } finally {
                animate.setBoolean(null, false);
            }
            EEBalance.LOG.info("MineFactory Reloaded's conveyor and harvester animations added");
        } catch (Throwable t) {
            EEBalance.LOG.warn("MineFactory Reloaded's animations: {}", t.toString());
        }
    }
}
