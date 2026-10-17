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
