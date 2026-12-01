package com.mrmcclean.eebalance.mixin;

import net.modificationstation.stationapi.api.event.registry.BlockRegistryEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * It's Not Copper Tools' own block registration waits until EE Balance calls it, after every other mod's blocks
 * (blocks.PackBlocks.notCopperToolsLast says why).
 */
@Pseudo
@Mixin(targets = "io.github.GlacialSkyfarer.notcoppertools.events.init.CommonListener", remap = false)
public class NctBlocksLastMixin {
    @Inject(method = "registerBlocks", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void eebalance$waitForTheRest(BlockRegistryEvent event, CallbackInfo ci) {
        if (!com.mrmcclean.eebalance.PackModFixes.nctBlocksNow) ci.cancel();
    }
}
