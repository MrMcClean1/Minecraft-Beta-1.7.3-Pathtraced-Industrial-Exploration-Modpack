package com.mrmcclean.eebalance;

import java.lang.reflect.Field;
import java.util.List;

/** Small fixes for the pack's classic ModLoader mods, done by reflection (they're loaded after the pack's mixins). */
public final class PackModFixes {
    /** It's Not Copper Tools' block registration may run (blocks.PackBlocks.notCopperToolsLast). */
    public static boolean nctBlocksNow;

    /** While on, the world queues no relighting (mixin.NoRelightMixin; set by NctLeavesQueueMixin). */
    public static boolean noRelight;

    /** While on, the world skips LightType.SKY queues while preserving LightType.BLOCK (Twilight Forest chunk decorate). */
    public static boolean noSkyRelight;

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

    static long packPos(int x, int y, int z) {
        return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (z & 0x3FFFFFF)) << 12) | (y & 0xFFF);
    }

    static int unpackX(long p) { return (int) (p >> 38); }
    static int unpackZ(long p) { int v = (int) ((p >> 12) & 0x3FFFFFFL); return v >= 0x2000000 ? v - 0x4000000 : v; }
    static int unpackY(long p) { return (int) (p & 0xFFFL); }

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

    /** Zero-boxing open-addressing long -> byte(1..7) table + 7-bucket level-order BFS for NCT leaves. */
    private static long[] htKeys = new long[2048];
    private static byte[] htVals = new byte[2048];
    private static int[] htUsed = new int[2048];
    private static final int[][] buckets = new int[8][256];
    private static final int[] bucketLen = new int[8];

    private static int htMask(int cap) { return cap - 1; }
    private static int htHash(long k) {
        k ^= (k >>> 33);
        k *= 0xff51afd7ed558ccdL;
        k ^= (k >>> 33);
        return (int) k;
    }

    private static int htPut(long key, byte val, int mask) {
        int slot = htHash(key) & mask;
        while (true) {
            byte cur = htVals[slot];
            if (cur == 0) {
                htKeys[slot] = key;
                htVals[slot] = val;
                return slot;
            }
            if (htKeys[slot] == key) return -1;
            slot = (slot + 1) & mask;
        }
    }

    private static int htFind(long key, int mask) {
        int slot = htHash(key) & mask;
        while (true) {
            byte cur = htVals[slot];
            if (cur == 0) return -1;
            if (htKeys[slot] == key) return slot;
            slot = (slot + 1) & mask;
        }
    }

    private static void pushBucket(int d, int slot) {
        int len = bucketLen[d];
        int[] arr = buckets[d];
        if (len >= arr.length) {
            arr = java.util.Arrays.copyOf(arr, arr.length * 2);
            buckets[d] = arr;
        }
        arr[len] = slot;
        bucketLen[d] = len + 1;
    }

    /**
     * Single-pass multi-source 7-bucket level-order BFS for all NCT leaves placed during chunk decoration.
     * Zero boxing allocations; every leaf is relaxed at most once in strict ascending distance order (1..6).
     */
    private static void flushNctLeaves(net.minecraft.world.World world) {
        int count = deferredCount;
        deferredCount = 0;
        if (world == null || count == 0 || !ensureNctLeafProps()) return;

        int cap = 16;
        while (cap < count * 2) cap <<= 1;
        if (htKeys.length < cap) {
            htKeys = new long[cap];
            htVals = new byte[cap];
            htUsed = new int[cap];
        }
        int mask = htMask(cap);
        int usedCount = 0;
        for (int d = 1; d <= 6; d++) bucketLen[d] = 0;

        // Collect unique non-persistent NCT leaves
        for (int i = 0; i < count; i++) {
            long key = deferredLeaves[i];
            if (htFind(key, mask) >= 0) continue;
            int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
            if (!world.isPosLoaded(x, y, z)) continue;
            net.modificationstation.stationapi.api.block.BlockState st = world.getBlockState(x, y, z);
            if (!nctLeavesClass.isInstance(st.getBlock())) continue;
            if (Boolean.TRUE.equals(st.get(nctPersistentProp))) continue;
            int slot = htPut(key, (byte) 7, mask);
            if (slot >= 0) htUsed[usedCount++] = slot;
        }
        if (usedCount == 0) return;

        try {
            // Seed distances from adjacent logs or already-settled leaves into distance buckets 1..6
            for (int i = 0; i < usedCount; i++) {
                int slot = htUsed[i];
                long key = htKeys[slot];
                int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
                int best = 7;
                for (int[] d : DIRS6) {
                    int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                    if (ny < 0 || ny > 255) continue;
                    long nKey = packPos(nx, ny, nz);
                    if (htFind(nKey, mask) >= 0) continue;
                    if (!world.isPosLoaded(nx, ny, nz)) continue;
                    net.modificationstation.stationapi.api.block.BlockState nSt = world.getBlockState(nx, ny, nz);
                    if (isLogState(nSt)) { best = 1; break; }
                    if (nctLeavesClass.isInstance(nSt.getBlock())) {
                        int nd = nSt.get(nctDistanceProp);
                        if (nd >= 1 && nd + 1 < best) best = nd + 1;
                    }
                }
                if (best < 7) {
                    htVals[slot] = (byte) best;
                    pushBucket(best, slot);
                }
            }

            // Strict level-order BFS across buckets 1..5 -> relaxing into bucket d+1
            for (int curD = 1; curD <= 5; curD++) {
                int nextD = curD + 1;
                int[] b = buckets[curD];
                int bLen = bucketLen[curD];
                for (int bi = 0; bi < bLen; bi++) {
                    int slot = b[bi];
                    if (htVals[slot] != curD) continue;
                    long key = htKeys[slot];
                    int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
                    for (int[] d : DIRS6) {
                        int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                        if (ny < 0 || ny > 255) continue;
                        int nSlot = htFind(packPos(nx, ny, nz), mask);
                        if (nSlot >= 0 && htVals[nSlot] > nextD) {
                            htVals[nSlot] = (byte) nextD;
                            pushBucket(nextD, nSlot);
                        }
                    }
                }
            }

            // Write final distances once with relighting suppressed
            boolean prevNoRelight = noRelight;
            noRelight = true;
            try {
                for (int i = 0; i < usedCount; i++) {
                    int slot = htUsed[i];
                    long key = htKeys[slot];
                    int finalDist = htVals[slot];
                    int x = unpackX(key), y = unpackY(key), z = unpackZ(key);
                    net.modificationstation.stationapi.api.block.BlockState st = world.getBlockState(x, y, z);
                    if (nctLeavesClass.isInstance(st.getBlock()) && st.get(nctDistanceProp) != finalDist) {
                        world.setBlockStateWithoutNotifyingNeighbors(x, y, z, st.with(nctDistanceProp, finalDist));
                    }
                }
            } finally {
                noRelight = prevNoRelight;
            }
        } finally {
            // Clear only touched slots in O(usedCount)
            for (int i = 0; i < usedCount; i++) htVals[htUsed[i]] = 0;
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
