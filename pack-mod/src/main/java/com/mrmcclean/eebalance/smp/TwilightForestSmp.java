package com.mrmcclean.eebalance.smp;

import com.mrmcclean.eebalance.EEBalance;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.block.Block;
import net.minecraft.client.gui.screen.LoadingDisplay;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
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
import net.modificationstation.stationapi.api.event.registry.MobHandlerRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.registry.DimensionContainer;
import net.modificationstation.stationapi.api.registry.DimensionRegistry;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.server.event.entity.TrackEntityEvent;
import net.modificationstation.stationapi.api.util.Identifier;
import net.modificationstation.stationapi.api.util.Namespace;
import net.modificationstation.stationapi.api.world.dimension.DimensionHelper;
import net.modificationstation.stationapi.impl.world.chunk.FlattenedChunk;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Multiplayer support for Twilight Forest 1.4 on Beta 1.7.3 Babric + StationAPI + Apron servers.
 *
 * - Registers Dimension 7 under the exact StationAPI Identifier ("mod_TwilightForest:7") used by
 *   Apron's ShockAhPI bridge on clients, backed by twilightforest-server-1.4.zip's WorldProviderTwilightForest
 *   and ChunkProviderTwilightForest wrapped in StationAPI FlattenedChunk conversion.
 * - Supports BOTH portal triggers on the server:
 *     1. Classic Twilight Forest portal: 2x2 still water pool ringed by 12 flowers/mushrooms/tall grass + drop a Diamond.
 *     2. Native Beta 1.7.3 TF 1.4 portal: stand in a Nether Portal while holding a Red Mushroom (and return via Nether Portal).
 * - Registers stable StationAPI mob spawn handlers for EntityTwilightDeer, EntityTwilightBoar, and EntityTwilightBighorn.
 */
public final class TwilightForestSmp {
    public static final Identifier TWILIGHT_DIM_ID = Namespace.of("mod_TwilightForest").id("7");
    public static final Identifier OVERWORLD_DIM_ID = Identifier.of("overworld");

    public static final Identifier TF_DEER_ID = Identifier.of("eebalance:tf_deer");
    public static final Identifier TF_BOAR_ID = Identifier.of("eebalance:tf_boar");
    public static final Identifier TF_BIGHORN_ID = Identifier.of("eebalance:tf_bighorn");

    private static final int PORTAL_COOLDOWN_TICKS = 100; // 5s arrival grace
    private static final int NETHER_PORTAL_TRIGGER_TICKS = 35; // fires before vanilla Nether (80 ticks)

    private static volatile boolean serverRegistered;
    private static final Map<String, Integer> arrivalCooldown = new HashMap<>();
    private static final Map<String, Integer> netherPortalTicks = new HashMap<>();
    /** Active 2x2 water portal anchors: "dim:minX:y:minZ". */
    private static final Set<String> activePools = new LinkedHashSet<>();
    private static boolean poolsLoaded;

    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    private static Class<?> findClass(String simple) {
        for (String n : new String[]{"net.minecraft." + simple, simple}) {
            try { return Class.forName(n, true, TwilightForestSmp.class.getClassLoader()); } catch (Throwable ignored) {}
        }
        return null;
    }

    @EventListener
    public void registerDimensions(DimensionRegistryEvent event) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) return;
        Class<?> providerCls = findClass("WorldProviderTwilightForest");
        if (providerCls == null) {
            EEBalance.LOG.info("Twilight Forest SMP: WorldProviderTwilightForest not installed on server; skipping Dim 7");
            return;
        }
        DimensionRegistry reg = (DimensionRegistry) event.registry;
        if (reg.get(TWILIGHT_DIM_ID) != null) return;
        reg.register(TWILIGHT_DIM_ID, 7, new DimensionContainer<>(id -> new TwilightServerDimension(id, providerCls)));
        serverRegistered = true;
        EEBalance.LOG.info("Twilight Forest SMP: registered {} (legacy id 7) on server", TWILIGHT_DIM_ID);
    }

    @EventListener
    public void registerMobHandlers(MobHandlerRegistryEvent event) {
        registerMob(event, TF_DEER_ID, "EntityTwilightDeer");
        registerMob(event, TF_BOAR_ID, "EntityTwilightBoar");
        registerMob(event, TF_BIGHORN_ID, "EntityTwilightBighorn");
    }

    private static void registerMob(MobHandlerRegistryEvent event, Identifier id, String simpleName) {
        if (event.registry.get(id) != null) return;
        Class<?> cls = findClass(simpleName);
        if (cls == null) return;
        try {
            Constructor<?> ctor = cls.getConstructor(World.class);
            Registry.register(event.registry, id, world -> {
                try { return (LivingEntity) ctor.newInstance(world); } catch (Throwable t) { return null; }
            });
        } catch (Throwable t) {
            EEBalance.LOG.warn("Twilight Forest SMP: couldn't register mob handler {}: {}", simpleName, t.toString());
        }
    }

    @EventListener
    public void trackEntities(TrackEntityEvent event) {
        if (event.entityToTrack == null) return;
        String n = event.entityToTrack.getClass().getSimpleName();
        if ("EntityTwilightDeer".equals(n) || "EntityTwilightBoar".equals(n) || "EntityTwilightBighorn".equals(n)) {
            event.track(80, 3, true);
        }
    }

    private static int tickCounter = 0;

    public static int twilightDimNumericId() {
        return DimensionRegistry.INSTANCE.getLegacyId(TWILIGHT_DIM_ID).orElse(7);
    }

    public static void serverTick(MinecraftServer server) {
        if (!serverRegistered || server == null || server.worlds == null) return;
        ensurePoolsLoaded(server);

        int tfDim = twilightDimNumericId();

        // 1. Scan dropped Diamonds in water every 4 ticks (in Overworld and Twilight Forest)
        if ((++tickCounter & 3) == 0) {
            for (ServerWorld w : server.worlds) {
                if (w == null || w.dimension == null) continue;
                int dimId = w.dimension.id;
                if (dimId != 0 && dimId != tfDim) continue;
                checkDiamondActivations(server, w, dimId);
            }
        }

        // 2. Check players for portal entry (both energized 2x2 water pools and Nether Portal + Red Mushroom)
        if (server.playerManager == null || server.playerManager.players == null) return;
        @SuppressWarnings("unchecked")
        List<ServerPlayerEntity> players = new ArrayList<>((List<ServerPlayerEntity>) server.playerManager.players);
        for (ServerPlayerEntity p : players) {
            if (p == null || p.dead || p.world == null || p.world.dimension == null) continue;
            int cd = arrivalCooldown.getOrDefault(p.name, 0);
            if (cd > 0) {
                if (cd == 1) arrivalCooldown.remove(p.name);
                else arrivalCooldown.put(p.name, cd - 1);
                netherPortalTicks.remove(p.name);
                continue;
            }
            int dimId = p.world.dimension.id;
            if (dimId != 0 && dimId != tfDim) continue;

            int px = (int) Math.floor(p.x);
            int py = (int) Math.floor(p.y);
            int pz = (int) Math.floor(p.z);

            // Trigger A: Standing in an activated 2x2 Twilight Forest water pool
            if (isInActivePool(dimId, px, py, pz) || isInActivePool(dimId, px, py - 1, pz)) {
                int target = (dimId == 0) ? tfDim : 0;
                teleportPlayer(p, target, true);
                continue;
            }

            // Trigger B: Native Beta 1.7.3 TF 1.4 trigger (Nether Portal + Red Mushroom to enter, Nether Portal to return)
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
            } else {
                netherPortalTicks.remove(p.name);
            }
        }
    }

    private static void teleportPlayer(ServerPlayerEntity player, int targetDim, boolean waterPortal) {
        arrivalCooldown.put(player.name, PORTAL_COOLDOWN_TICKS);
        Identifier targetId = (targetDim == 0) ? OVERWORLD_DIM_ID : TWILIGHT_DIM_ID;
        PortalForcer forcer = waterPortal ? new TwilightWaterPortalForcer(targetDim) : new PortalForcer();
        try {
            DimensionHelper.switchDimension(player, targetId, 1.0, forcer);
        } catch (Throwable t) {
            EEBalance.LOG.warn("Twilight Forest SMP: teleport failed for {}: {}", player.name, t.toString());
        }
    }

    private static void checkDiamondActivations(MinecraftServer server, ServerWorld w, int dimId) {
        @SuppressWarnings("unchecked")
        List<Entity> ents = new ArrayList<>((List<Entity>) w.entities);
        for (Entity e : ents) {
            if (!(e instanceof ItemEntity item) || item.dead || item.stack == null) continue;
            if (item.stack.itemId != Item.DIAMOND.id || item.stack.count <= 0) continue;
            int ix = (int) Math.floor(item.x);
            int iy = (int) Math.floor(item.y);
            int iz = (int) Math.floor(item.z);
            int[] anchor = findValidWaterPoolAnchor(w, ix, iy, iz);
            if (anchor == null) anchor = findValidWaterPoolAnchor(w, ix, iy - 1, iz);
            if (anchor == null) continue;

            String key = poolKey(dimId, anchor[0], anchor[1], anchor[2]);
            if (activePools.contains(key)) continue;

            // Consume 1 diamond, strike lightning, and activate the 2x2 pool
            item.stack.count--;
            if (item.stack.count <= 0) item.markDead();

            w.spawnGlobalEntity(new LightningEntity(w, anchor[0] + 1.0, anchor[1] + 1.0, anchor[2] + 1.0));
            activePools.add(key);
            savePools(server);
            EEBalance.LOG.info("Twilight Forest SMP: activated 2x2 water portal at {}", key);

            if (server.playerManager != null) {
                @SuppressWarnings("unchecked")
                List<ServerPlayerEntity> pls = (List<ServerPlayerEntity>) server.playerManager.players;
                for (ServerPlayerEntity p : pls) {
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
        // Also accept modded flowers/plants (e.g. Tropicraft/Aether flowers) that are non-solid non-air plants
        Block b = (id > 0 && id < Block.BLOCKS.length) ? Block.BLOCKS[id] : null;
        return b != null && b instanceof net.minecraft.block.PlantBlock;
    }

    private static boolean isDirtOrGrass(World w, int x, int y, int z) {
        int id = w.getBlockId(x, y, z);
        return id == Block.GRASS_BLOCK.id || id == Block.DIRT.id;
    }

    /** Checks all 4 possible 2x2 water pool orientations containing (x, y, z). Returns {minX, y, minZ} or null. */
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
        // 2x2 water interior
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                if (!isWater(w, ax + dx, y, az + dz)) return false;
            }
        }
        // 12 surrounding edge blocks: dirt/grass at y with plant/flower at y+1 (strict perimeter, not corners required to be solid)
        int[][] ring = {
                {-1, 0}, {-1, 1}, {2, 0}, {2, 1},
                {0, -1}, {1, -1}, {0, 2}, {1, 2},
                {-1, -1}, {-1, 2}, {2, -1}, {2, 2}
        };
        for (int[] off : ring) {
            int bx = ax + off[0];
            int bz = az + off[1];
            if (!isDirtOrGrass(w, bx, y, bz)) return false;
            if (!isPortalPlant(w, bx, y + 1, bz)) return false;
        }
        return true;
    }

    private static boolean isInActivePool(int dimId, int x, int y, int z) {
        for (int ox = -1; ox <= 0; ox++) {
            for (int oz = -1; oz <= 0; oz++) {
                if (activePools.contains(poolKey(dimId, x + ox, y, z + oz))) return true;
            }
        }
        return false;
    }

    private static String poolKey(int dim, int ax, int y, int az) {
        return dim + ":" + ax + ":" + y + ":" + az;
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
                if (!t.isEmpty() && !t.startsWith("#")) activePools.add(t);
            }
        } catch (Throwable ignored) {}
    }

    private static void savePools(MinecraftServer server) {
        try {
            Path f = poolsFile(server);
            Files.createDirectories(f.getParent());
            List<String> lines = new ArrayList<>();
            lines.add("# Active Twilight Forest 2x2 water portals (dim:minX:y:minZ)");
            lines.addAll(activePools);
            Files.write(f, lines, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {}
    }

    /** Finds or builds a safe 2x2 water + flower return pool on the surface of the destination dimension. */
    private static final class TwilightWaterPortalForcer extends PortalForcer {
        private final int targetDim;

        TwilightWaterPortalForcer(int targetDim) {
            this.targetDim = targetDim;
        }

        @Override
        public void moveToPortal(World world, Entity entity) {
            int tx = (int) Math.floor(entity.x);
            int tz = (int) Math.floor(entity.z);

            // 1. Reuse an existing activated pool within 64 blocks if present
            int[] existing = findNearestPool(targetDim, tx, tz, 64);
            if (existing != null) {
                entity.setPositionAndAnglesKeepPrevAngles(existing[0] + 2.5, existing[1] + 1.2, existing[2] + 0.5, entity.yaw, 0f);
                entity.velocityX = entity.velocityY = entity.velocityZ = 0;
                return;
            }

            // 2. Find solid surface near (tx, tz) and build a 2x2 water + flower return pool
            int surfY = findSurfaceY(world, tx, tz);
            int ax = tx;
            int az = tz;
            // Clear 4x4x4 space above the pool and build solid dirt/grass rim + 2x2 still water + flowers
            for (int dx = -1; dx <= 2; dx++) {
                for (int dz = -1; dz <= 2; dz++) {
                    world.setBlock(ax + dx, surfY - 1, az + dz, Block.DIRT.id);
                    for (int dy = 1; dy <= 4; dy++) {
                        world.setBlock(ax + dx, surfY + dy, az + dz, 0);
                    }
                    boolean interior = (dx == 0 || dx == 1) && (dz == 0 || dz == 1);
                    if (interior) {
                        world.setBlock(ax + dx, surfY, az + dz, Block.WATER.id);
                    } else {
                        world.setBlock(ax + dx, surfY, az + dz, Block.GRASS_BLOCK.id);
                        world.setBlock(ax + dx, surfY + 1, az + dz, ((dx + dz) & 1) == 0 ? Block.DANDELION.id : Block.ROSE.id);
                    }
                }
            }
            activePools.add(poolKey(targetDim, ax, surfY, az));
            if (FabricLoader.getInstance().getGameInstance() instanceof MinecraftServer srv) {
                savePools(srv);
            }
            entity.setPositionAndAnglesKeepPrevAngles(ax + 2.5, surfY + 1.2, az + 0.5, entity.yaw, 0f);
            entity.velocityX = entity.velocityY = entity.velocityZ = 0;
        }

        private static int[] findNearestPool(int dim, int x, int z, int radius) {
            int bestDistSq = radius * radius;
            int[] best = null;
            String prefix = dim + ":";
            for (String key : activePools) {
                if (!key.startsWith(prefix)) continue;
                String[] parts = key.split(":");
                if (parts.length != 4) continue;
                try {
                    int px = Integer.parseInt(parts[1]);
                    int py = Integer.parseInt(parts[2]);
                    int pz = Integer.parseInt(parts[3]);
                    int dsq = (px - x) * (px - x) + (pz - z) * (pz - z);
                    if (dsq <= bestDistSq) {
                        bestDistSq = dsq;
                        best = new int[]{px, py, pz};
                    }
                } catch (NumberFormatException ignored) {}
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

    /**
     * Server Dimension wrapper around twilightforest-server-1.4.zip's WorldProviderTwilightForest.
     * Ensures Dimension.id stays assigned to the StationAPI serial ID and wraps ChunkProviderTwilightForest
     * so every generated byte[32768] legacy chunk is converted into a StationAPI FlattenedChunk.
     */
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
                // Delegate sets its biomeSource to WorldChunkManagerTwilightForest(world)
                Class<?> wcm = findClass("WorldChunkManagerTwilightForest");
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

    /** Wraps ChunkProviderTwilightForest so every newly generated legacy Chunk becomes a populated FlattenedChunk. */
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
            Chunk c = delegate.getChunk(x, z);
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
            delegate.decorate(source, x, z);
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
