package com.mrmcclean.eebalance.smp;

import com.mrmcclean.eebalance.EEBalance;
import com.mrmcclean.eebalance.PackModFixes;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.client.gui.screen.LoadingDisplay;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.PortalForcer;
import net.modificationstation.stationapi.api.event.registry.DimensionRegistryEvent;
import net.modificationstation.stationapi.api.registry.DimensionContainer;
import net.modificationstation.stationapi.api.registry.DimensionRegistry;
import net.modificationstation.stationapi.api.util.Identifier;
import net.modificationstation.stationapi.api.world.dimension.DimensionHelper;
import net.modificationstation.stationapi.impl.world.chunk.FlattenedChunk;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Dedicated-server Twilight Forest 1.4 dimension, FlattenedChunk adapter, and dual portal runtime.
 *
 * Optimizations:
 *  - Suppresses LightType.SKY cascades during chunk generation/decoration (eliminating the
 *    >100k sky-relight storm from canopy trees/hollow hills) and runs one populateHeightMap() pass.
 *  - Uses an injective 64-bit primitive LongOpenHashSet for active 2x2 water pools (0 allocations/tick).
 *  - Zero-allocation indexed scans over players and world entities on every server tick.
 */
@Environment(EnvType.SERVER)
public final class TwilightForestServer {
    private static final int PORTAL_COOLDOWN_TICKS = 100;
    private static final int NETHER_PORTAL_TRIGGER_TICKS = 35;

    /** 64-bit bijection: [63..59] biased dim (dim+16 in 0..31), [58..33] 26-bit x, [32..7] 26-bit z, [6..0] 7-bit y (0..127). */
    private static final int DIM_BIAS = 16;
    private static final long COORD_MASK = 0x3FFFFFFL;
    private static final long Y_MASK = 0x7FL;

    private static final int[][] POOL_RING = {
        {-1, 0}, {-1, 1}, {2, 0}, {2, 1},
        {0, -1}, {1, -1}, {0, 2}, {1, 2},
        {-1, -1}, {-1, 2}, {2, -1}, {2, 2}
    };

    private static volatile boolean serverRegistered;
    private static final Map<String, Integer> arrivalCooldown = new HashMap<>();
    private static final Map<String, Integer> netherPortalTicks = new HashMap<>();
    private static final LongOpenHashSet activePools = new LongOpenHashSet();
    private static boolean poolsLoaded;
    private static int tickCounter = 0;

    private TwilightForestServer() {}

    public static long packPoolKey(int dim, int x, int y, int z) {
        long d = ((long) ((dim + DIM_BIAS) & 0x1F)) << 59;
        long lx = ((long) x & COORD_MASK) << 33;
        long lz = ((long) z & COORD_MASK) << 7;
        long ly = ((long) y) & Y_MASK;
        return d | lx | lz | ly;
    }

    public static int unpackDim(long key) {
        return (int) ((key >>> 59) & 0x1FL) - DIM_BIAS;
    }

    public static int unpackX(long key) {
        // Sign-extend 26-bit signed coordinate
        return (int) ((key << 5) >> 38);
    }

    public static int unpackZ(long key) {
        return (int) ((key << 31) >> 38);
    }

    public static int unpackY(long key) {
        return (int) (key & Y_MASK);
    }

    public static void registerDimension(DimensionRegistryEvent event) {
        Class<?> providerCls = TwilightForestSmp.findClass("WorldProviderTwilightForest");
        if (providerCls == null) {
            EEBalance.LOG.info("Twilight Forest SMP: WorldProviderTwilightForest not installed on server; skipping Dim 7");
            return;
        }
        DimensionRegistry reg = (DimensionRegistry) event.registry;
        if (reg.get(TwilightForestSmp.TWILIGHT_DIM_ID) != null) return;
        reg.register(TwilightForestSmp.TWILIGHT_DIM_ID, 7, new DimensionContainer<>(id -> new TwilightServerDimension(id, providerCls)));
        serverRegistered = true;
        EEBalance.LOG.info("Twilight Forest SMP: registered {} (legacy id 7) on server", TwilightForestSmp.TWILIGHT_DIM_ID);
    }

    public static int twilightDimNumericId() {
        return DimensionRegistry.INSTANCE.getLegacyId(TwilightForestSmp.TWILIGHT_DIM_ID).orElse(7);
    }

    public static void serverTick(MinecraftServer server) {
        if (!serverRegistered || server == null || server.worlds == null) return;
        ensurePoolsLoaded(server);

        if (server.playerManager == null || server.playerManager.players == null) return;
        @SuppressWarnings("unchecked")
        List<ServerPlayerEntity> players = (List<ServerPlayerEntity>) server.playerManager.players;
        int playerCount = players.size();
        if (playerCount == 0) return;

        int tfDim = twilightDimNumericId();

        // 1. Scan dropped Diamonds in water every 4 ticks (zero-allocation indexed scan; only when players are online)
        if ((++tickCounter & 3) == 0) {
            for (ServerWorld w : server.worlds) {
                if (w == null || w.dimension == null) continue;
                int dimId = w.dimension.id;
                if (dimId != 0 && dimId != tfDim) continue;
                checkDiamondActivations(server, w, dimId);
            }
        }

        // 2. Check online players for portal entry (backwards index loop safe against teleport mutations)
        for (int i = players.size() - 1; i >= 0; i--) {
            if (i >= players.size()) continue;
            ServerPlayerEntity p = players.get(i);
            if (p == null || p.dead || p.world == null || p.world.dimension == null) continue;
            Integer cdObj = arrivalCooldown.get(p.name);
            if (cdObj != null && cdObj > 0) {
                if (cdObj == 1) arrivalCooldown.remove(p.name);
                else arrivalCooldown.put(p.name, cdObj - 1);
                netherPortalTicks.remove(p.name);
                continue;
            }
            int dimId = p.world.dimension.id;
            if (dimId != 0 && dimId != tfDim) continue;

            int px = (int) Math.floor(p.x);
            int py = (int) Math.floor(p.y);
            int pz = (int) Math.floor(p.z);

            if (!activePools.isEmpty() && (isInActivePool(dimId, px, py, pz) || isInActivePool(dimId, px, py - 1, pz))) {
                int target = (dimId == 0) ? tfDim : 0;
                teleportPlayer(p, target, true);
                continue;
            }

            boolean inNetherPortal = p.world.getBlockId(px, py, pz) == Block.NETHER_PORTAL.id
                    || p.world.getBlockId(px, py + 1, pz) == Block.NETHER_PORTAL.id;
            if (inNetherPortal) {
                boolean allowed = (dimId == tfDim);
                if (dimId == 0) {
                    ItemStack held = p.inventory.getSelectedItem();
                    allowed = held != null && held.itemId == Block.RED_MUSHROOM.id;
                }
                if (allowed) {
                    int t = netherPortalTicks.getOrDefault(p.name, 0) + 1;
                    if (t >= NETHER_PORTAL_TRIGGER_TICKS) {
                        netherPortalTicks.remove(p.name);
                        int target = (dimId == 0) ? tfDim : 0;
                        teleportPlayer(p, target, false);
                    } else {
                        netherPortalTicks.put(p.name, t);
                    }
                } else {
                    netherPortalTicks.remove(p.name);
                }
            } else if (!netherPortalTicks.isEmpty()) {
                netherPortalTicks.remove(p.name);
            }
        }
    }

    private static void teleportPlayer(ServerPlayerEntity player, int targetDim, boolean waterPortal) {
        arrivalCooldown.put(player.name, PORTAL_COOLDOWN_TICKS);
        Identifier targetId = (targetDim == 0) ? TwilightForestSmp.OVERWORLD_DIM_ID : TwilightForestSmp.TWILIGHT_DIM_ID;
        PortalForcer forcer = waterPortal ? new TwilightWaterPortalForcer(targetDim) : new PortalForcer();
        try {
            DimensionHelper.switchDimension(player, targetId, 1.0, forcer);
        } catch (Throwable t) {
            EEBalance.LOG.warn("Twilight Forest SMP: teleport failed for {}: {}", player.name, t.toString());
        }
    }

    private static void checkDiamondActivations(MinecraftServer server, ServerWorld w, int dimId) {
        @SuppressWarnings("unchecked")
        List<Entity> ents = (List<Entity>) w.entities;
        int n = ents.size();
        for (int i = 0; i < n; i++) {
            if (i >= ents.size()) break;
            Entity e = ents.get(i);
            if (!(e instanceof ItemEntity item) || item.dead || item.stack == null) continue;
            if (item.stack.itemId != Item.DIAMOND.id || item.stack.count <= 0) continue;
            int ix = (int) Math.floor(item.x);
            int iy = (int) Math.floor(item.y);
            int iz = (int) Math.floor(item.z);
            int[] anchor = findValidWaterPoolAnchor(w, ix, iy, iz);
            if (anchor == null) anchor = findValidWaterPoolAnchor(w, ix, iy - 1, iz);
            if (anchor == null) continue;

            long key = packPoolKey(dimId, anchor[0], anchor[1], anchor[2]);
            if (activePools.contains(key)) continue;

            item.stack.count--;
            if (item.stack.count <= 0) item.markDead();

            w.spawnGlobalEntity(new LightningEntity(w, anchor[0] + 1.0, anchor[1] + 1.0, anchor[2] + 1.0));
            activePools.add(key);
            savePools(server);
            EEBalance.LOG.info("Twilight Forest SMP: activated 2x2 water portal at {}:{}:{}:{}", dimId, anchor[0], anchor[1], anchor[2]);

            if (server.playerManager != null) {
                @SuppressWarnings("unchecked")
                List<ServerPlayerEntity> pls = (List<ServerPlayerEntity>) server.playerManager.players;
                for (int pi = 0; pi < pls.size(); pi++) {
                    ServerPlayerEntity p = pls.get(pi);
                    if (p != null && p.world == w && p.getSquaredDistance(anchor[0] + 1, anchor[1], anchor[2] + 1) < 1024) {
                        p.sendMessage("A Twilight Forest portal opens in the pool! Step in to enter.");
                    }
                }
            }
        }
    }

    private static boolean isWater(World w, int x, int y, int z) {
        int id = w.getBlockId(x, y, z);
        return id == Block.WATER.id || id == Block.FLOWING_WATER.id;
    }

    private static boolean isPortalPlant(World w, int x, int y, int z) {
        int id = w.getBlockId(x, y, z);
        if (id == Block.DANDELION.id || id == Block.ROSE.id
                || id == Block.BROWN_MUSHROOM.id || id == Block.RED_MUSHROOM.id
                || id == Block.GRASS.id || id == Block.SAPLING.id) {
            return true;
        }
        Block b = (id > 0 && id < Block.BLOCKS.length) ? Block.BLOCKS[id] : null;
        return b instanceof net.minecraft.block.PlantBlock;
    }

    private static boolean isDirtOrGrass(World w, int x, int y, int z) {
        int id = w.getBlockId(x, y, z);
        return id == Block.GRASS_BLOCK.id || id == Block.DIRT.id;
    }

    private static int[] findValidWaterPoolAnchor(World w, int x, int y, int z) {
        if (!isWater(w, x, y, z)) return null;
        for (int ox = -1; ox <= 0; ox++) {
            for (int oz = -1; oz <= 0; oz++) {
                int ax = x + ox;
                int az = z + oz;
                if (isValidPoolAt(w, ax, y, az)) return new int[]{ax, y, az};
            }
        }
        return null;
    }

    private static boolean isValidPoolAt(World w, int ax, int y, int az) {
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                if (!isWater(w, ax + dx, y, az + dz)) return false;
            }
        }
        for (int[] off : POOL_RING) {
            int bx = ax + off[0];
            int bz = az + off[1];
            if (!isDirtOrGrass(w, bx, y, bz)) return false;
            if (!isPortalPlant(w, bx, y + 1, bz)) return false;
        }
        return true;
    }

    private static boolean isInActivePool(int dimId, int x, int y, int z) {
        if (y < 0 || y > 127) return false;
        return activePools.contains(packPoolKey(dimId, x, y, z))
            || activePools.contains(packPoolKey(dimId, x - 1, y, z))
            || activePools.contains(packPoolKey(dimId, x, y, z - 1))
            || activePools.contains(packPoolKey(dimId, x - 1, y, z - 1));
    }

    private static Path poolsFile(MinecraftServer server) {
        String levelName = server.properties != null ? server.properties.getProperty("level-name", "world") : "world";
        return Path.of(levelName, "data", "twilight-portals.txt");
    }

    private static void ensurePoolsLoaded(MinecraftServer server) {
        if (poolsLoaded) return;
        poolsLoaded = true;
        Path f = poolsFile(server);
        if (!Files.isRegularFile(f)) return;
        try {
            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] parts = t.split(":");
                if (parts.length == 4) {
                    int dim = Integer.parseInt(parts[0]);
                    int px = Integer.parseInt(parts[1]);
                    int py = Integer.parseInt(parts[2]);
                    int pz = Integer.parseInt(parts[3]);
                    activePools.add(packPoolKey(dim, px, py, pz));
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void savePools(MinecraftServer server) {
        try {
            Path f = poolsFile(server);
            Files.createDirectories(f.getParent());
            List<String> lines = new ArrayList<>(activePools.size() + 1);
            lines.add("# Active Twilight Forest 2x2 water portals (dim:minX:y:minZ)");
            LongIterator it = activePools.iterator();
            while (it.hasNext()) {
                long k = it.nextLong();
                lines.add(unpackDim(k) + ":" + unpackX(k) + ":" + unpackY(k) + ":" + unpackZ(k));
            }
            Files.write(f, lines, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {}
    }

    private static final class TwilightWaterPortalForcer extends PortalForcer {
        private final int targetDim;

        TwilightWaterPortalForcer(int targetDim) {
            this.targetDim = targetDim;
        }

        @Override
        public void moveToPortal(World world, Entity entity) {
            int tx = (int) Math.floor(entity.x);
            int tz = (int) Math.floor(entity.z);

            int[] existing = findNearestPool(targetDim, tx, tz, 64);
            if (existing != null) {
                entity.setPositionAndAnglesKeepPrevAngles(existing[0] + 2.5, existing[1] + 1.2, existing[2] + 0.5, entity.yaw, 0f);
                entity.velocityX = entity.velocityY = entity.velocityZ = 0;
                return;
            }

            int surfY = findSurfaceY(world, tx, tz);
            int ax = tx;
            int az = tz;
            boolean prevSky = PackModFixes.noSkyRelight;
            PackModFixes.noSkyRelight = true;
            try {
                for (int dx = -1; dx <= 2; dx++) {
                    for (int dz = -1; dz <= 2; dz++) {
                        world.setBlockWithoutNotifyingNeighbors(ax + dx, surfY - 1, az + dz, Block.DIRT.id);
                        for (int dy = 1; dy <= 4; dy++) {
                            world.setBlockWithoutNotifyingNeighbors(ax + dx, surfY + dy, az + dz, 0);
                        }
                        boolean interior = (dx == 0 || dx == 1) && (dz == 0 || dz == 1);
                        if (interior) {
                            world.setBlockWithoutNotifyingNeighbors(ax + dx, surfY, az + dz, Block.WATER.id);
                        } else {
                            world.setBlockWithoutNotifyingNeighbors(ax + dx, surfY, az + dz, Block.GRASS_BLOCK.id);
                            world.setBlockWithoutNotifyingNeighbors(ax + dx, surfY + 1, az + dz, ((dx + dz) & 1) == 0 ? Block.DANDELION.id : Block.ROSE.id);
                        }
                    }
                }
            } finally {
                PackModFixes.noSkyRelight = prevSky;
            }
            world.setBlocksDirty(ax - 1, surfY - 1, az - 1, ax + 2, surfY + 4, az + 2);
            activePools.add(packPoolKey(targetDim, ax, surfY, az));
            if (FabricLoader.getInstance().getGameInstance() instanceof MinecraftServer srv) {
                savePools(srv);
            }
            entity.setPositionAndAnglesKeepPrevAngles(ax + 2.5, surfY + 1.2, az + 0.5, entity.yaw, 0f);
            entity.velocityX = entity.velocityY = entity.velocityZ = 0;
        }

        private static int[] findNearestPool(int dim, int x, int z, int radius) {
            int bestDistSq = radius * radius;
            int[] best = null;
            LongIterator it = activePools.iterator();
            while (it.hasNext()) {
                long k = it.nextLong();
                if (unpackDim(k) != dim) continue;
                int px = unpackX(k);
                int py = unpackY(k);
                int pz = unpackZ(k);
                int dsq = (px - x) * (px - x) + (pz - z) * (pz - z);
                if (dsq <= bestDistSq) {
                    bestDistSq = dsq;
                    best = new int[]{px, py, pz};
                }
            }
            return best;
        }

        private static int findSurfaceY(World w, int x, int z) {
            for (int y = 110; y >= 32; y--) {
                int id = w.getBlockId(x, y, z);
                if (id != 0 && id != Block.LEAVES.id && id != Block.LOG.id && id != Block.WATER.id && id != Block.FLOWING_WATER.id) {
                    return Math.min(100, y);
                }
            }
            return 64;
        }
    }

    private static final class TwilightServerDimension extends Dimension {
        private final Dimension delegate;
        private final int assignedId;

        TwilightServerDimension(int id, Class<?> providerCls) {
            this.assignedId = id;
            this.id = id;
            Dimension d;
            try {
                d = (Dimension) providerCls.getDeclaredConstructor().newInstance();
            } catch (Throwable t) {
                throw new RuntimeException("Failed to instantiate WorldProviderTwilightForest", t);
            }
            this.delegate = d;
        }

        @Override
        protected void initBiomeSource() {
            this.delegate.world = this.world;
            try {
                Class<?> wcm = TwilightForestSmp.findClass("WorldChunkManagerTwilightForest");
                if (wcm != null) {
                    this.biomeSource = (net.minecraft.world.biome.source.BiomeSource) wcm.getConstructor(World.class).newInstance(this.world);
                } else {
                    super.initBiomeSource();
                }
            } catch (Throwable t) {
                EEBalance.LOG.warn("Twilight Forest SMP: biome source fallback: {}", t.toString());
                super.initBiomeSource();
            }
            this.delegate.biomeSource = this.biomeSource;
            this.id = this.assignedId;
            this.delegate.id = this.assignedId;
        }

        @Override
        public ChunkSource createChunkGenerator() {
            this.delegate.world = this.world;
            this.delegate.biomeSource = this.biomeSource;
            ChunkSource raw = this.delegate.createChunkGenerator();
            return new FlattenedTwilightChunkSource(this.world, raw);
        }

        @Override
        public float getTimeOfDay(long time, float tickDelta) {
            return 0.25f;
        }

        @Override
        public float getCloudHeight() {
            return 64.0f;
        }

        @Override
        public boolean isValidSpawnPoint(int x, int z) {
            return this.delegate.isValidSpawnPoint(x, z);
        }

        @Override
        public boolean hasWorldSpawn() {
            return true;
        }
    }

    /**
     * Wraps ChunkProviderTwilightForest:
     *  - Converts newly generated legacy byte[32768] chunks to StationAPI FlattenedChunk.
     *  - Suppresses LightType.SKY cascades during chunk generation and canopy/hill decoration
     *    (keeping LightType.BLOCK for Hollow Hill glowstone/torches), then runs one clean
     *    populateHeightMap() pass so DIM 7 never triggers >1M lighting update stalls.
     */
    private static final class FlattenedTwilightChunkSource implements ChunkSource {
        private final World world;
        private final ChunkSource delegate;

        FlattenedTwilightChunkSource(World world, ChunkSource delegate) {
            this.world = world;
            this.delegate = delegate;
        }

        @Override
        public boolean isChunkLoaded(int x, int z) {
            return delegate.isChunkLoaded(x, z);
        }

        @Override
        public Chunk getChunk(int x, int z) {
            boolean prevSky = PackModFixes.noSkyRelight;
            PackModFixes.noSkyRelight = true;
            Chunk c;
            try {
                c = delegate.getChunk(x, z);
            } finally {
                PackModFixes.noSkyRelight = prevSky;
            }
            if (c != null && !(c instanceof FlattenedChunk) && c.blocks != null) {
                FlattenedChunk fc = new FlattenedChunk(world, x, z);
                fc.fromLegacy(c.blocks);
                fc.populateHeightMap();
                return fc;
            }
            return c;
        }

        @Override
        public Chunk loadChunk(int x, int z) {
            return getChunk(x, z);
        }

        @Override
        public void decorate(ChunkSource source, int x, int z) {
            boolean prevSky = PackModFixes.noSkyRelight;
            PackModFixes.noSkyRelight = true;
            try {
                delegate.decorate(source, x, z);
            } finally {
                PackModFixes.noSkyRelight = prevSky;
            }
            // Single clean skylight column pass after all canopy trees and hollow hills are placed
            Chunk c = world.getChunk(x, z);
            if (c != null) {
                c.populateHeightMap();
            }
        }

        @Override
        public boolean save(boolean saveEntities, LoadingDisplay display) {
            return delegate.save(saveEntities, display);
        }

        @Override
        public boolean tick() {
            return delegate.tick();
        }

        @Override
        public boolean canSave() {
            return delegate.canSave();
        }

        @Override
        public String getDebugInfo() {
            return "TwilightForestSMP(" + delegate.getDebugInfo() + ")";
        }
    }
}
