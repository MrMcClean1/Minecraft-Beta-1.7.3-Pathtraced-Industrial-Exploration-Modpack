package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.WorldGenAmounts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * World amounts for Better World Options' Indev worlds, which make their ores and lakes without Beta's features:
 * the finite (whole world at once) generator's ore abundance scales with the ore amount, and its lakes come or not
 * with the structure amount. Also marks which world the Indev generator is making for InfiniteIndevFeatures.
 */
@Pseudo
@Mixin(targets = "com.itselix99.betterworldoptions.api.chunk.FiniteChunkGenerator", remap = false)
public abstract class BwoIndevGeneratorMixin {
    @Inject(method = "pregenerateTerrain", at = @At("HEAD"), remap = false, require = 0)
    private void eebalance$world(CallbackInfo ci) { WorldGenAmounts.generating.set(WorldGenAmounts.worldOf(this)); }

    @ModifyVariable(method = "generateOres", at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false, require = 0)
    private int eebalance$abundance(int abundance) {
        float m = WorldGenAmounts.current(WorldGenAmounts.ORES);
        return m == 1f ? abundance : Math.round(abundance * m);
    }

    @Inject(method = {"placeLakes", "placeUndergroundLakes"}, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void eebalance$lakes(CallbackInfo ci) {
        if (WorldGenAmounts.current(WorldGenAmounts.STRUCTURES) <= 0f) ci.cancel();
    }
}
