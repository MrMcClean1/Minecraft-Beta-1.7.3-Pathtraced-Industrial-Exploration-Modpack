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
        if (m == 1f) return;
        Random own = new Random(world.getSeed() ^ (x * 341873128712L + z * 132897987541L + y * 42317861L + cat * 7919L));
        int n = (int) m;
        if (own.nextFloat() < m - n) n++;
        boolean structure = cat == WorldGenAmounts.STRUCTURES, any = false;
        eebalance$inside.set(true);
        try {
            for (int i = 0; i < n; i++) {
                if (i == 0) {
                    any |= this.generate(world, random, x, y, z);
                    own.setSeed(own.nextLong() ^ random.nextLong()); // extras differ from call to call, as the game's do
                    continue;
                }
                // an ore or patch: anywhere in the chunk, at a height near the game's; a dungeon or lake: close by
                int nx = structure ? x + own.nextInt(9) - 4 : (x & ~15) + own.nextInt(16);
                int nz = structure ? z + own.nextInt(9) - 4 : (z & ~15) + own.nextInt(16);
                int ny = Math.max(1, Math.min(120, y + own.nextInt(9) - 4));
                any |= this.generate(world, own, nx, ny, nz);
            }
        } finally {
            eebalance$inside.set(false);
        }
        cir.setReturnValue(any);
    }
}
