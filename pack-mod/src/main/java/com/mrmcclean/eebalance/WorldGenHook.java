package com.mrmcclean.eebalance;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.ClayOreFeature;
import net.minecraft.world.gen.feature.DungeonFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.LakeFeature;
import net.minecraft.world.gen.feature.OreFeature;

import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A mod asked one of its features to generate (FeatureCallTransformer sends those calls here). By the feature's
 * name: ores (the Aether's ambrosium, zanite, gravitite...), other blocks (quicksoil, clay), or structures
 * (dungeons, hollow hills, wells, huts, stone circles, monoliths, lakes); anything else (trees, flowers, clouds)
 * generates as the mod made it.
 */
public final class WorldGenHook {
    private WorldGenHook() {}

    private static final Map<Class<?>, Integer> CATEGORY = new ConcurrentHashMap<>();
    private static final String[] STRUCTURES = {"dungeon", "hill", "hut", "well", "monolith", "circle", "foundation", "lake",
            "building", "ruin", "tower", "maze", "temple", "house"};

    static int category(Class<?> c) {
        return CATEGORY.computeIfAbsent(c, k -> {
            // Beta's own: FeatureAmountsMixin already scales them
            if (OreFeature.class.isAssignableFrom(k) || ClayOreFeature.class.isAssignableFrom(k)
                    || DungeonFeature.class.isAssignableFrom(k) || LakeFeature.class.isAssignableFrom(k)) return -1;
            String n = k.getSimpleName().toLowerCase(Locale.ROOT);
            if (n.contains("minable") || n.contains("ore")) return WorldGenAmounts.ORES;
            if (n.contains("quicksoil") || n.contains("clay")) return WorldGenAmounts.BLOCKS;
            for (String s : STRUCTURES) if (n.contains(s)) return WorldGenAmounts.STRUCTURES;
            return -1;
        });
    }

    private static final Map<Class<?>, java.lang.reflect.Field> BLOCK_FIELD = new ConcurrentHashMap<>();

    /** An ore-like feature that keeps its block in an int field: an ore, or another block (dirt, gravel). */
    private static int oreOrBlock(Object feature) {
        java.lang.reflect.Field f = BLOCK_FIELD.computeIfAbsent(feature.getClass(), c -> {
            for (java.lang.reflect.Field x : c.getDeclaredFields())
                if (x.getType() == int.class && !java.lang.reflect.Modifier.isStatic(x.getModifiers())) { x.setAccessible(true); return x; }
            return null;
        });
        if (f == null) return WorldGenAmounts.ORES;
        try { return WorldGenAmounts.isOre(f.getInt(feature)) ? WorldGenAmounts.ORES : WorldGenAmounts.BLOCKS; } catch (Throwable t) { return WorldGenAmounts.ORES; }
    }

    private static java.lang.reflect.Method grow;

    /**
     * IC2's rubber trees, as IC2 makes them (y is how many tries), but safe over the void: IC2 looks down a column
     * for the ground with no bottom, so over empty space (Skylands, floating islands, the end of a finite world) it
     * never stopped and the world hung while generating. A column with nothing in it counts as a failed try.
     */
    private static boolean rubberTrees(Object feature, World world, Random random, int x, int tries, int z) {
        try {
            if (grow == null) {
                for (java.lang.reflect.Method m : feature.getClass().getMethods())
                    if (m.getName().equals("grow") && m.getParameterCount() == 5) { m.setAccessible(true); grow = m; }
            }
            while (tries > 0) {
                int top = 128;
                while (top > 0 && world.getBlockId(x, top - 1, z) == 0) top--;
                boolean ok = top > 0 && (Boolean) grow.invoke(feature, world, x, top, z, random);
                if (!ok) tries -= 3;
                x += random.nextInt(15) - 7;
                z += random.nextInt(15) - 7;
                tries--;
            }
        } catch (Throwable t) { return false; }
        return true;
    }

    public static boolean generate(Object feature, World world, Random random, int x, int y, int z) {
        // Tropicraft makes its features when a world finishes loading, but a new world decorates chunks while it looks
        // for its spawn point, before that: skip them then instead of crashing
        if (feature == null) return false;
        boolean made = generateAmount(feature, world, random, x, y, z);
        // End game: a Twilight Forest hollow hill's chests get treasure for its size
        if (made && feature.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("hollowhill"))
            com.mrmcclean.eebalance.endgame.EndGame.hollowHill(world, feature, x, y, z);
        return made;
    }

    private static boolean generateAmount(Object feature, World world, Random random, int x, int y, int z) {
        Feature f = (Feature) feature;
        if (feature.getClass().getName().endsWith("WorldGenRubTree")) return rubberTrees(feature, world, random, x, y, z);
        if (world == null || world.isRemote) return f.generate(world, random, x, y, z);
        int cat = category(feature.getClass());
        if (cat < 0) return f.generate(world, random, x, y, z);
        if (cat == WorldGenAmounts.ORES) cat = oreOrBlock(feature); // Better World Options' OldOreFeature makes dirt and gravel too
        float m = WorldGenAmounts.of(world)[cat];
        if (m == 1f) return f.generate(world, random, x, y, z);
        // a structure from a mod is big (an Aether dungeon, a hollow hill): extras go a chunk or so away
        return WorldGenAmounts.repeat(world, random, x, y, z, cat, m, cat == WorldGenAmounts.STRUCTURES ? 24 : 0,
                (r, px, py, pz) -> f.generate(world, r, px, py, pz));
    }
}
