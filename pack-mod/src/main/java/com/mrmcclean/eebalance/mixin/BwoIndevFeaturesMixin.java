package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.WorldGenAmounts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/** World amounts, Better World Options' infinite Indev: ore abundance scales with the ore amount; lakes with structures. */
@Pseudo
@Mixin(targets = "com.itselix99.betterworldoptions.world.worldtypes.indev223.feature.InfiniteIndevFeatures", remap = false)
public abstract class BwoIndevFeaturesMixin {
    @ModifyVariable(method = "placeOre", at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false, require = 0)
    private static int eebalance$abundance(int abundance) {
        float m = WorldGenAmounts.current(WorldGenAmounts.ORES);
        return m == 1f ? abundance : Math.round(abundance * m);
    }

    @Inject(method = "placeLakes", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void eebalance$lakes(Random r, byte[] b, String s, CallbackInfo ci) { if (WorldGenAmounts.current(WorldGenAmounts.STRUCTURES) <= 0f) ci.cancel(); }

    @Inject(method = "placeUndergroundLakes", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void eebalance$caveLakes(Random r, byte[] b, CallbackInfo ci) { if (WorldGenAmounts.current(WorldGenAmounts.STRUCTURES) <= 0f) ci.cancel(); }
}
