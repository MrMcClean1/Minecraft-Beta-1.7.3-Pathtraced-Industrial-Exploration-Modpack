package com.mrmcclean.eebalance;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.World;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Random;

/**
 * Caves & Cliffs style large 3D-noise underground caverns for Beta 1.7.3 (EE Balance, Beta PT Modpack).
 * Runs right after Beta's own CaveCarver so classic spaghetti caves and Better World Options ravines
 * connect naturally into vaulted cheese caverns, support pillars, sweeping tunnels, and flooded
 * underground lakes (aquifers).
 *
 * Enabled by default; optional in Options > Pack Options (single player, config/eebalance.properties
 * largeCaverns=true|false) and server.properties (large-caverns=true|false).
 */
public final class LargeCaverns {
    private LargeCaverns() {}

    public static boolean enabled = true;
    private static boolean server;

    private static final int AIR = 0;
    private static final int STONE = 1;
    private static final int GRASS = 2;
    private static final int DIRT = 3;
    private static final int WATER_FLOW = 8;
    private static final int WATER_STILL = 9;
    private static final int LAVA_STILL = 11;
    private static final int GRAVEL = 13;
    private static final int SANDSTONE = 24;

    private static final int AQUIFER_WATER_Y = 22;
    private static final int LAVA_Y = 10;
    private static final int FLOOR_Y = 5;

    private static volatile NoiseSet cachedNoise;

    public static void reload(boolean isServer) { load(isServer); }

    static void load(boolean isServer) {
        server = isServer;
        Properties p = new Properties();
        Path f = server ? Path.of("server.properties") : FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        try {
            if (Files.exists(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); }
        } catch (Exception e) {
            EEBalance.LOG.warn("Large caverns: couldn't read {}: {}", f, e.toString());
        }
        String k = server ? "large-caverns" : "largeCaverns";
        String v = p.getProperty(k);
        enabled = v == null ? true : v.trim().equalsIgnoreCase("true");
        if (server && Files.exists(f) && v == null) {
            try {
                Files.writeString(f, "\n# Large caverns (EE Balance): Caves & Cliffs style open underground caverns, pillars and flooded lakes (true or false)\n"
                        + "large-caverns=true\n", java.nio.file.StandardOpenOption.APPEND);
            } catch (Exception ignored) {}
        }
        EEBalance.LOG.info("Large caverns: {}", enabled ? "on" : "off");
    }

    static String configLines() {
        return "# Caves & Cliffs style large underground caverns, pillars and flooded lakes (true or false); also in Options > Pack Options\n"
                + "largeCaverns=" + enabled + "\n";
    }

    public static void changed() {
        if (!server) EEBalance.saveSettings();
    }

    /** Called after Beta's CaveCarver finishes carving a chunk. Only touches the Overworld (dimension 0). */
    public static void carve(World world, int chunkX, int chunkZ, byte[] blocks) {
        if (!enabled || world == null || blocks == null || blocks.length < 32768) return;
        if (world.dimension != null && world.dimension.id != 0) return;
        carveBlocks(world.getSeed(), chunkX, chunkZ, blocks);
    }

    /** Pure block-array cavern carver (deterministic per world seed, safe for offline verification). */
    public static void carveBlocks(long seed, int chunkX, int chunkZ, byte[] blocks) {
        if (!enabled || blocks == null || blocks.length < 32768) return;

        // Scan each column to find surface height, water presence, and ensure this isn't a void/flat chunk.
        int[] surfaceY = new int[256];
        int[] waterMinY = new int[256];
        boolean[] hasWater = new boolean[256];
        int solidColumns = 0;

        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int col = (lx << 4) | lz;
                int base = (lx << 11) | (lz << 7);
                int top = 0;
                int minW = 128;
                boolean water = false;
                for (int y = 127; y >= 1; y--) {
                    int id = blocks[base | y] & 0xFF;
                    if (id == AIR) continue;
                    if (top == 0) top = y;
                    if (id == WATER_FLOW || id == WATER_STILL) {
                        water = true;
                        if (y < minW) minW = y;
                    }
                }
                surfaceY[col] = top;
                hasWater[col] = water;
                waterMinY[col] = water ? minW : 128;
                if (top >= 20) solidColumns++;
            }
        }
        // Skip void / skylands / ultra-thin flat chunks.
        if (solidColumns < 64) return;

        // Dilate water protection by 1 block horizontally inside the chunk to stop diagonal ocean leaks.
        int[] maxCarveY = new int[256];
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int col = (lx << 4) | lz;
                int surf = surfaceY[col];
                if (surf < 16) {
                    maxCarveY[col] = 0;
                    continue;
                }
                boolean nearWater = hasWater[col];
                int minW = waterMinY[col];
                if (lx > 0 && hasWater[col - 16]) { nearWater = true; minW = Math.min(minW, waterMinY[col - 16]); }
                if (lx < 15 && hasWater[col + 16]) { nearWater = true; minW = Math.min(minW, waterMinY[col + 16]); }
                if (lz > 0 && hasWater[col - 1]) { nearWater = true; minW = Math.min(minW, waterMinY[col - 1]); }
                if (lz < 15 && hasWater[col + 1]) { nearWater = true; minW = Math.min(minW, waterMinY[col + 1]); }

                if (nearWater) {
                    maxCarveY[col] = Math.min(surf - 4, minW - 4);
                } else if (surf <= 65) {
                    // Coastal/lowland terrain: stay below sea-level water table so neighboring ocean chunks never flood in.
                    maxCarveY[col] = Math.min(surf - 4, 56);
                } else {
                    // Hills and mountains: allow dramatic cavern mouths up to the surface.
                    maxCarveY[col] = Math.min(surf, 118);
                }
            }
        }

        NoiseSet ns = noiseFor(seed);
        int baseWx = chunkX << 4;
        int baseWz = chunkZ << 4;

        // Evaluate 3D noise on a 4x4x4 coarse grid (5 x 5 x 33 points) and trilinearly interpolate.
        // Index layout: ((gx * 5 + gz) * 33 + gy)
        final int gridSize = 5 * 5 * 33;
        double[] cheeseGrid = new double[gridSize];
        double[] spagAGrid = new double[gridSize];
        double[] spagBGrid = new double[gridSize];
        double[] aqCol = new double[25]; // 5x5 horizontal aquifer field

        for (int gx = 0; gx < 5; gx++) {
            double wx = baseWx + (gx << 2);
            for (int gz = 0; gz < 5; gz++) {
                double wz = baseWz + (gz << 2);
                double aq = ns.aquifer.sample(wx / 120.0, 0.37, wz / 120.0);
                aqCol[gx * 5 + gz] = aq;

                int colOff = (gx * 5 + gz) * 33;
                for (int gy = 0; gy < 33; gy++) {
                    double wy = gy << 2;
                    double reg = ns.region.sample(wx / 140.0, wy / 72.0, wz / 140.0);
                    double c1 = ns.cheese1.sample(wx / 46.0, wy / 25.0, wz / 46.0);
                    double c2 = ns.cheese2.sample(wx / 21.0, wy / 13.0, wz / 21.0);
                    double pil = ns.pillar.sample(wx / 10.5, wy / 52.0, wz / 10.5);

                    double cheeseScore = 0.72 * c1 + 0.28 * c2 + 0.38 * reg;
                    if (pil > 0.25) {
                        cheeseScore -= (pil - 0.25) * 0.95;
                    }
                    cheeseGrid[colOff + gy] = cheeseScore;

                    spagAGrid[colOff + gy] = ns.spagA.sample(wx / 36.0, wy / 22.0, wz / 36.0);
                    spagBGrid[colOff + gy] = ns.spagB.sample(wx / 36.0, wy / 22.0, wz / 36.0);
                }
            }
        }

        // Interpolate each 4x4x4 cell into the chunk block array.
        for (int cx = 0; cx < 4; cx++) {
            for (int cz = 0; cz < 4; cz++) {
                int aq00Idx = cx * 5 + cz;
                double aq00 = aqCol[aq00Idx];
                double aq10 = aqCol[aq00Idx + 5];
                double aq01 = aqCol[aq00Idx + 1];
                double aq11 = aqCol[aq00Idx + 6];

                int g00 = aq00Idx * 33;
                int g10 = (aq00Idx + 5) * 33;
                int g01 = (aq00Idx + 1) * 33;
                int g11 = (aq00Idx + 6) * 33;

                for (int dx = 0; dx < 4; dx++) {
                    int lx = (cx << 2) + dx;
                    double tx = dx * 0.25;
                    double itx = 1.0 - tx;

                    for (int dz = 0; dz < 4; dz++) {
                        int lz = (cz << 2) + dz;
                        int col = (lx << 4) | lz;
                        int limitY = maxCarveY[col];
                        if (limitY < FLOOR_Y) continue;

                        int surf = surfaceY[col];
                        double tz = dz * 0.25;
                        double itz = 1.0 - tz;

                        double w00 = itx * itz;
                        double w10 = tx * itz;
                        double w01 = itx * tz;
                        double w11 = tx * tz;

                        double aq = aq00 * w00 + aq10 * w10 + aq01 * w01 + aq11 * w11;
                        boolean isAquifer = aq > 0.24;
                        boolean isAquiferBuffer = aq > 0.14;
                        // Smooth natural rock dam right along the aquifer boundary below water level so lakes stay enclosed.
                        double damBias = 0.0;
                        double damDist = Math.abs(aq - 0.21);
                        if (damDist < 0.04) {
                            damBias = (1.0 - damDist / 0.04) * 0.28;
                        }

                        int base = (lx << 11) | (lz << 7);
                        int maxCellY = Math.min(31, limitY >> 2);

                        for (int cy = 1; cy <= maxCellY; cy++) {
                            double chBot = cheeseGrid[g00 + cy] * w00 + cheeseGrid[g10 + cy] * w10
                                    + cheeseGrid[g01 + cy] * w01 + cheeseGrid[g11 + cy] * w11;
                            double chTop = cheeseGrid[g00 + cy + 1] * w00 + cheeseGrid[g10 + cy + 1] * w10
                                    + cheeseGrid[g01 + cy + 1] * w01 + cheeseGrid[g11 + cy + 1] * w11;

                            double saBot = spagAGrid[g00 + cy] * w00 + spagAGrid[g10 + cy] * w10
                                    + spagAGrid[g01 + cy] * w01 + spagAGrid[g11 + cy] * w11;
                            double saTop = spagAGrid[g00 + cy + 1] * w00 + spagAGrid[g10 + cy + 1] * w10
                                    + spagAGrid[g01 + cy + 1] * w01 + spagAGrid[g11 + cy + 1] * w11;

                            double sbBot = spagBGrid[g00 + cy] * w00 + spagBGrid[g10 + cy] * w10
                                    + spagBGrid[g01 + cy] * w01 + spagBGrid[g11 + cy] * w11;
                            double sbTop = spagBGrid[g00 + cy + 1] * w00 + spagBGrid[g10 + cy + 1] * w10
                                    + spagBGrid[g01 + cy + 1] * w01 + spagBGrid[g11 + cy + 1] * w11;

                            int yStart = cy << 2;
                            for (int dy = 0; dy < 4; dy++) {
                                int y = yStart + dy;
                                if (y < FLOOR_Y || y > limitY) continue;
                                // In the buffer between lava and aquifer zones, keep deep floor solid so water never hits lava.
                                if (isAquiferBuffer && !isAquifer && y <= LAVA_Y) continue;

                                int idx = base | y;
                                int id = blocks[idx] & 0xFF;
                                if (!isCarvable(id)) continue;

                                double ty = dy * 0.25;
                                double cheese = chBot + (chTop - chBot) * ty;
                                double sa = saBot + (saTop - saBot) * ty;
                                double sb = sbBot + (sbTop - sbBot) * ty;

                                double cheeseThresh = 0.25 + verticalCheesePenalty(y);
                                if (y <= AQUIFER_WATER_Y + 2 && damBias > 0.0) {
                                    cheeseThresh += damBias;
                                }
                                // Keep surface crust mostly intact except for bold cavern openings in hills.
                                int depth = surf - y;
                                if (depth < 8) {
                                    cheeseThresh += (8 - depth) * 0.018;
                                }

                                double spagThresh = verticalSpaghettiThresh(y);
                                if (y <= AQUIFER_WATER_Y + 2 && damBias > 0.0) {
                                    spagThresh *= Math.max(0.0, 1.0 - damBias * 3.5);
                                }

                                boolean carveCheese = cheese > cheeseThresh;
                                boolean carveSpaghetti = (sa * sa + sb * sb) < spagThresh;
                                if (!carveCheese && !carveSpaghetti) continue;

                                if (isAquifer && y <= AQUIFER_WATER_Y) {
                                    blocks[idx] = (byte) WATER_STILL;
                                } else if (!isAquiferBuffer && y <= LAVA_Y) {
                                    blocks[idx] = (byte) LAVA_STILL;
                                } else {
                                    blocks[idx] = (byte) AIR;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean isCarvable(int id) {
        return id == STONE || id == DIRT || id == GRASS || id == GRAVEL || id == SANDSTONE;
    }

    private static double verticalCheesePenalty(int y) {
        if (y < 12) return (12 - y) * 0.022;
        if (y <= 44) return 0.0;
        if (y <= 56) return (y - 44) * 0.015;
        return 0.18 + (y - 56) * 0.024;
    }

    private static double verticalSpaghettiThresh(int y) {
        if (y < 10) return 0.0032 + (y - FLOOR_Y) * 0.0006;
        if (y <= 56) return 0.0062;
        if (y <= 88) return Math.max(0.0028, 0.0062 - (y - 56) * 0.000105);
        return 0.0024;
    }

    private static NoiseSet noiseFor(long seed) {
        NoiseSet ns = cachedNoise;
        if (ns != null && ns.seed == seed) return ns;
        ns = new NoiseSet(seed);
        cachedNoise = ns;
        return ns;
    }

    private static final class NoiseSet {
        final long seed;
        final Perlin3D region;
        final Perlin3D cheese1;
        final Perlin3D cheese2;
        final Perlin3D pillar;
        final Perlin3D spagA;
        final Perlin3D spagB;
        final Perlin3D aquifer;

        NoiseSet(long seed) {
            this.seed = seed;
            this.region  = new Perlin3D(seed ^ 0x517CC1B727220A95L);
            this.cheese1 = new Perlin3D(seed ^ 0x9E3779B97F4A7C15L);
            this.cheese2 = new Perlin3D(seed ^ 0xBF58476D1CE4E5B9L);
            this.pillar  = new Perlin3D(seed ^ 0x94D049BB133111EBL);
            this.spagA   = new Perlin3D(seed ^ 0xD6E8FEB86659FD93L);
            this.spagB   = new Perlin3D(seed ^ 0xA5A3564E27F8862DL);
            this.aquifer = new Perlin3D(seed ^ 0x3C6EF372FE94F82BL);
        }
    }

    /** Fast Improved 3D Perlin noise (Ken Perlin 2002 quintic fade, 12 edge gradients). */
    private static final class Perlin3D {
        private final short[] perm = new short[512];

        Perlin3D(long seed) {
            Random r = new Random(seed);
            short[] p = new short[256];
            for (int i = 0; i < 256; i++) p[i] = (short) i;
            for (int i = 255; i > 0; i--) {
                int j = r.nextInt(i + 1);
                short tmp = p[i];
                p[i] = p[j];
                p[j] = tmp;
            }
            for (int i = 0; i < 512; i++) perm[i] = p[i & 255];
        }

        double sample(double x, double y, double z) {
            int fx = (int) Math.floor(x);
            int fy = (int) Math.floor(y);
            int fz = (int) Math.floor(z);

            int X = fx & 255;
            int Y = fy & 255;
            int Z = fz & 255;

            double dx = x - fx;
            double dy = y - fy;
            double dz = z - fz;

            double u = fade(dx);
            double v = fade(dy);
            double w = fade(dz);

            int A  = perm[X] + Y;
            int AA = perm[A] + Z;
            int AB = perm[A + 1] + Z;
            int B  = perm[X + 1] + Y;
            int BA = perm[B] + Z;
            int BB = perm[B + 1] + Z;

            double x1 = lerp(u, grad(perm[AA], dx, dy, dz), grad(perm[BA], dx - 1, dy, dz));
            double x2 = lerp(u, grad(perm[AB], dx, dy - 1, dz), grad(perm[BB], dx - 1, dy - 1, dz));
            double y1 = lerp(v, x1, x2);

            double x3 = lerp(u, grad(perm[AA + 1], dx, dy, dz - 1), grad(perm[BA + 1], dx - 1, dy, dz - 1));
            double x4 = lerp(u, grad(perm[AB + 1], dx, dy - 1, dz - 1), grad(perm[BB + 1], dx - 1, dy - 1, dz - 1));
            double y2 = lerp(v, x3, x4);

            return lerp(w, y1, y2);
        }

        private static double fade(double t) {
            return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
        }

        private static double lerp(double t, double a, double b) {
            return a + t * (b - a);
        }

        private static double grad(int hash, double x, double y, double z) {
            int h = hash & 15;
            double u = h < 8 ? x : y;
            double v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
            return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
        }
    }
}
