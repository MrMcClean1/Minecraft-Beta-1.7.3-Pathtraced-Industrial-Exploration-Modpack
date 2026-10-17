package com.mrmcclean.eebalance;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.world.World;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.WeakHashMap;

/**
 * World generation amounts, per world: ore veins (Beta's and the mods' that use Beta's ore generator, like IC2's
 * copper, tin and uranium), other blocks in the ground (dirt, gravel, clay), structures (dungeons, lakes), the loot
 * in dungeon chests, and how many mobs spawn. 1 = as the game makes them, 0 = none, 3 = three times as many.
 *
 * Chosen on Create New World ("World amounts..."), kept in the world's data folder (eebalance-worldgen.dat, a text
 * file) so chunks made later match. A world without the file gets the defaults from config/eebalance.properties
 * (single player) or server.properties (a server), and keeps them from then on. At 1 nothing changes: the same
 * seed makes the same world as before.
 */
public final class WorldGenAmounts {
    private WorldGenAmounts() {}

    public static final int ORES = 0, BLOCKS = 1, STRUCTURES = 2, LOOT = 3, MOBS = 4;
    public static final String[] NAMES = {"Ores", "Other blocks", "Structures", "Dungeon loot", "Mobs"};
    private static final String[] KEYS = {"Ores", "Blocks", "Structures", "Loot", "Mobs"};
    public static final float[] STEPS = {0f, 0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f};

    /** Defaults for worlds without their own file. */
    public static final float[] defaults = {1f, 1f, 1f, 1f, 1f};
    /** What the Create New World screen chose, for the next new world (null: the defaults). */
    public static float[] pending;
    private static boolean server;
    private static final WeakHashMap<Object, float[]> perWorld = new WeakHashMap<>();
    /** The amounts of the world that last spawned mobs (Beta's spawn limits are shared by every world). */
    public static volatile float mobs = 1f;

    static void load(boolean isServer) {
        server = isServer;
        Properties p = new Properties();
        Path f = server ? Path.of("server.properties") : FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        try { if (Files.exists(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); } } catch (Exception ignored) {}
        for (int i = 0; i < 5; i++) defaults[i] = parse(p.getProperty(key(i)), 1f);
        if (server && Files.exists(f) && p.getProperty(key(0)) == null) {
            try {
                StringBuilder s = new StringBuilder("\n# World generation amounts (EE Balance), for chunks of worlds made from now on: 1 = normal, 0 = none,\n"
                        + "# 2 = twice as many. Ores, other blocks in the ground, structures (dungeons, lakes), dungeon loot, mobs.\n");
                for (int i = 0; i < 5; i++) s.append(key(i)).append("=1.0\n");
                Files.writeString(f, s.toString(), java.nio.file.StandardOpenOption.APPEND);
            } catch (Exception ignored) {}
        }
    }

    private static String key(int i) { return server ? "worldgen-" + KEYS[i].toLowerCase(Locale.ROOT) : "worldgen" + KEYS[i]; }
    private static float parse(String v, float def) {
        try { return v == null ? def : Math.max(0f, Math.min(10f, Float.parseFloat(v.trim()))); } catch (NumberFormatException e) { return def; }
    }

    static String configLines() {
        StringBuilder s = new StringBuilder("# world generation amounts for worlds without their own (Create New World > World amounts...):\n"
                + "# 1 = normal, 0 = none, 2 = twice as many. Ores, other blocks in the ground, structures, dungeon loot, mobs\n");
        for (int i = 0; i < 5; i++) s.append(key(i)).append('=').append(defaults[i]).append('\n');
        return s.toString();
    }

    public static String percent(float v) { return v <= 0f ? "None" : Math.round(v * 100) + "%"; }

    /** This world's amounts: from its file, or (a new world, or one from before) the chosen or default ones, saved. */
    public static float[] of(World world) {
        if (world == null) return defaults;
        Object key = storageOf(world);
        if (key == null) return defaults;
        synchronized (perWorld) {
            float[] a = perWorld.get(key);
            if (a != null) return a;
            File f = file(world);
            a = (pending != null ? pending : defaults).clone();
            if (f != null && f.exists()) {
                Properties p = new Properties();
                try (FileReader r = new FileReader(f)) { p.load(r); } catch (Exception ignored) {}
                for (int i = 0; i < 5; i++) a[i] = parse(p.getProperty(KEYS[i].toLowerCase(Locale.ROOT)), a[i]);
            } else {
                pending = null; // used up by this world
                if (f != null) try (FileWriter w = new FileWriter(f)) {
                    w.write("# World generation amounts for this world (EE Balance): 1 = normal, 0 = none, 2 = twice as many\n");
                    for (int i = 0; i < 5; i++) w.write(KEYS[i].toLowerCase(Locale.ROOT) + "=" + a[i] + "\n");
                } catch (Exception e) { EEBalance.LOG.warn("World amounts: couldn't save {}: {}", f, e.toString()); }
                EEBalance.LOG.info("World amounts for this world: ores {}, blocks {}, structures {}, loot {}, mobs {}", a[0], a[1], a[2], a[3], a[4]);
            }
            perWorld.put(key, a);
            return a;
        }
    }

    /** What identifies a world's save (its dimensions share it). */
    public static Object storageKey(World world) { Object k = storageOf(world); return k == null ? world : k; }

    private static Object storageOf(World world) {
        try { return ((com.mrmcclean.eebalance.mixin.WorldStorageAccessor) world).eebalance$storage(); } catch (Throwable t) { return null; }
    }
    /** This world's file (data/eebalance-worldgen.dat in its save folder), or null. */
    public static File file(World world) {
        try {
            Object st = storageOf(world);
            File f = st == null ? null : ((net.minecraft.world.storage.WorldStorage) st).getWorldPropertiesFile("eebalance-worldgen");
            if (f != null && f.getParentFile() != null) f.getParentFile().mkdirs();
            return f;
        } catch (Throwable t) { return null; }
    }

    /** The world a generator without a world of its own in reach is making (Better World Options' Indev). */
    public static final ThreadLocal<World> generating = new ThreadLocal<>();

    /** Amount m of category cat for the world being made (generating), 1 when none is known. */
    public static float current(int cat) { World w = generating.get(); return w == null ? 1f : of(w)[cat]; }

    /** A generator object's world (Better World Options' generators keep it in a field named world). */
    public static World worldOf(Object generator) {
        for (Class<?> c = generator.getClass(); c != null; c = c.getSuperclass())
            for (java.lang.reflect.Field f : c.getDeclaredFields())
                if (World.class.isAssignableFrom(f.getType()) && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    try { f.setAccessible(true); return (World) f.get(generator); } catch (Throwable t) { return null; }
                }
        return null;
    }

    public interface Gen { boolean run(java.util.Random random, int x, int y, int z); }

    /**
     * Makes a feature 0, 1 or more times for amount m (each call makes it 0 to 2 times, and more above 200%). The
     * first is the game's own, with the game's random numbers; extras go elsewhere: in the same chunk (far = 0: ores,
     * patches), close by (far = -1: Beta's dungeons and lakes), or about `far` blocks away (a mod's big structures).
     */
    public static boolean repeat(World world, java.util.Random random, int x, int y, int z, int cat, float m, int far, Gen gen) {
        java.util.Random own = new java.util.Random(world.getSeed() ^ (x * 341873128712L + z * 132897987541L + y * 42317861L + cat * 7919L));
        int n = (int) m;
        if (own.nextFloat() < m - n) n++;
        boolean any = false;
        for (int i = 0; i < n; i++) {
            if (i == 0) { any |= gen.run(random, x, y, z); own.setSeed(own.nextLong() ^ random.nextLong()); continue; }
            int nx, nz, ny = Math.max(1, Math.min(120, y + own.nextInt(9) - 4));
            if (far > 0) {
                double a = own.nextDouble() * Math.PI * 2;
                nx = x + (int) (Math.cos(a) * far); nz = z + (int) (Math.sin(a) * far); ny = y;
            } else if (far < 0) { nx = x + own.nextInt(9) - 4; nz = z + own.nextInt(9) - 4; }
            else { nx = (x & ~15) + own.nextInt(16); nz = (z & ~15) + own.nextInt(16); }
            any |= gen.run(own, nx, ny, nz);
        }
        return any;
    }

    /** Ready-made amounts: normal, plenty (more of everything), scarce (less), hardcore (scarce ores and loot, more mobs). */
    public static final String[] PRESETS = {"normal", "plenty", "scarce", "hardcore"};
    private static final float[][] PRESET_VALUES = {{1f, 1f, 1f, 1f, 1f}, {2f, 1.5f, 1.5f, 1.5f, 1f}, {0.5f, 0.75f, 0.75f, 0.5f, 1f}, {0.5f, 1f, 1f, 0.5f, 1.5f}};

    public static float[] preset(String name) {
        for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i].equalsIgnoreCase(name)) return PRESET_VALUES[i].clone();
        return null;
    }

    /** Which preset these amounts are, or -1. */
    public static int presetOf(float[] a) {
        for (int i = 0; i < PRESETS.length; i++) if (java.util.Arrays.equals(PRESET_VALUES[i], a)) return i;
        return -1;
    }

    public static int index(String name) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equalsIgnoreCase(name)) return i;
        return -1;
    }

    /** Writes a world's (changed) amounts to its file: chunks made from now on follow them. */
    public static void save(World world) {
        float[] a = of(world);
        File f = file(world);
        if (f == null) return;
        try (FileWriter w = new FileWriter(f)) {
            w.write("# World generation amounts for this world (EE Balance): 1 = normal, 0 = none, 2 = twice as many\n");
            for (int i = 0; i < 5; i++) w.write(KEYS[i].toLowerCase(Locale.ROOT) + "=" + a[i] + "\n");
        } catch (Exception e) { EEBalance.LOG.warn("World amounts: couldn't save {}: {}", f, e.toString()); }
    }

    /** Ore blocks: Beta's, and modded blocks named as ores. */
    public static boolean isOre(int id) {
        if (id == Block.COAL_ORE.id || id == Block.IRON_ORE.id || id == Block.GOLD_ORE.id || id == Block.DIAMOND_ORE.id
                || id == Block.REDSTONE_ORE.id || id == Block.LIT_REDSTONE_ORE.id || id == Block.LAPIS_ORE.id) return true;
        Block b = id > 0 && id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
        String n = b != null ? b.getTranslationKey() : null;
        return n != null && n.toLowerCase(Locale.ROOT).contains("ore");
    }
}
