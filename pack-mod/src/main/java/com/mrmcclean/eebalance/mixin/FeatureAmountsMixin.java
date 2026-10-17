package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.ClayOreFeature;
import net.minecraft.world.gen.feature.DungeonFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.LakeFeature;
import net.minecraft.world.gen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/**
 * World amounts (WorldGenAmounts): each ore vein, dirt/gravel/clay patch, dungeon or lake the game (or a mod using
 * Beta's generators) asks for is made 0, 1 or more times. The first one is the game's own, made with the game's
 * random numbers; extra ones go somewhere else in the same chunk. At 100% nothing here runs: the world is exactly as before.
 */
@Mixin({OreFeature.class, ClayOreFeature.class, DungeonFeature.class, LakeFeature.class})
public abstract class FeatureAmountsMixin extends Feature {
    @Unique private static final ThreadLocal<Boolean> eebalance$inside = ThreadLocal.withInitial(() -> false);

    @Unique private static boolean eebalance$betaOre(int id) { return id == 14 || id == 15 || id == 16 || id == 21 || id == 56 || id == 73; }

    @Inject(method = "generate", at = @At("HEAD"), cancellable = true)
    private void eebalance$amount(World world, Random random, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (eebalance$inside.get() || world == null || world.isRemote) return;
        Object self = this;
        int cat;
        if (self instanceof OreFeature ore) cat = WorldGenAmounts.isOre(((OreFeatureAccessor) ore).eebalance$oreBlockId()) ? WorldGenAmounts.ORES : WorldGenAmounts.BLOCKS;
        else if (self instanceof ClayOreFeature) cat = WorldGenAmounts.BLOCKS;
        else cat = WorldGenAmounts.STRUCTURES;
        float m = WorldGenAmounts.of(world)[cat];
        // Flat and Skylands: an ore vein goes where the stone is (FlatAndSkylands), or nowhere over open sky
        if (cat != WorldGenAmounts.STRUCTURES && com.mrmcclean.eebalance.FlatAndSkylands.active(world)) {
            // Skylands: a mod's ore (IC2's copper, tin, uranium: small veins, made for thick ground) gets more tries, each
            // where some island's stone is, or it's almost never found on the islands
            if (cat == WorldGenAmounts.ORES && self instanceof OreFeature ore && !eebalance$betaOre(((OreFeatureAccessor) ore).eebalance$oreBlockId())
                    && "Skylands".equals(com.mrmcclean.eebalance.FlatAndSkylands.type(world))) {
                boolean any = false;
                int bx = x & ~15, bz = z & ~15;
                eebalance$inside.set(true);
                try {
                    for (int k = 0; k < Math.round(6 * m); k++) {
                        int px = k == 0 ? x : bx + random.nextInt(16), pz = k == 0 ? z : bz + random.nextInt(16);
                        int py = com.mrmcclean.eebalance.FlatAndSkylands.remapY(world, px, k == 0 ? y : random.nextInt(128), pz);
                        if (py >= 0) any |= this.generate(world, random, px, py, pz);
                    }
                } finally {
                    eebalance$inside.set(false);
                }
                cir.setReturnValue(any);
                return;
            }
            int ny = com.mrmcclean.eebalance.FlatAndSkylands.remapY(world, x, y, z);
            if (ny < 0) { cir.setReturnValue(false); return; }
            y = ny;
        } else if (m == 1f) return;
        final int fy = y;
        eebalance$inside.set(true);
        try {
            cir.setReturnValue(WorldGenAmounts.repeat(world, random, x, fy, z, cat, m, cat == WorldGenAmounts.STRUCTURES ? -1 : 0,
                    (r, px, py, pz) -> this.generate(world, r, px, py, pz)));
        } finally {
            eebalance$inside.set(false);
        }
    }
}
