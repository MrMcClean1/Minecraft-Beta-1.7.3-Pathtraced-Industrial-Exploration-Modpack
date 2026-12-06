package com.mrmcclean.eebalance.mixin;

import net.minecraft.world.LightType;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No relighting queued while PackModFixes.noRelight is on: block changes that can't change light (a leaf's distance). */
@Mixin(World.class)
public class NoRelightMixin {
    @Inject(method = "queueLightUpdate(Lnet/minecraft/world/LightType;IIIIIIZ)V", at = @At("HEAD"), cancellable = true)
    private void eebalance$skip(LightType type, int x1, int y1, int z1, int x2, int y2, int z2, boolean b, CallbackInfo ci) {
        if (com.mrmcclean.eebalance.PackModFixes.noRelight
                || (com.mrmcclean.eebalance.PackModFixes.noSkyRelight && type == LightType.SKY)) {
            ci.cancel();
        }
    }

    @Inject(method = "queueLightUpdate(Lnet/minecraft/world/LightType;IIIIII)V", at = @At("HEAD"), cancellable = true)
    private void eebalance$skip(LightType type, int x1, int y1, int z1, int x2, int y2, int z2, CallbackInfo ci) {
        if (com.mrmcclean.eebalance.PackModFixes.noRelight
                || (com.mrmcclean.eebalance.PackModFixes.noSkyRelight && type == LightType.SKY)) {
            ci.cancel();
        }
    }
}
