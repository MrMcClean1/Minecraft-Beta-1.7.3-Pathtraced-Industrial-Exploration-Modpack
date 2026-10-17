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

    public static boolean generate(Object feature, World world, Random random, int x, int y, int z) {
        Feature f = (Feature) feature;
        if (world == null || world.isRemote) return f.generate(world, random, x, y, z);
        int cat = category(feature.getClass());
        if (cat < 0) return f.generate(world, random, x, y, z);
        float m = WorldGenAmounts.of(world)[cat];
        if (m == 1f) return f.generate(world, random, x, y, z);
        // a structure from a mod is big (an Aether dungeon, a hollow hill): extras go a chunk or so away
        return WorldGenAmounts.repeat(world, random, x, y, z, cat, m, cat == WorldGenAmounts.STRUCTURES ? 24 : 0,
                (r, px, py, pz) -> f.generate(world, r, px, py, pz));
    }
}
