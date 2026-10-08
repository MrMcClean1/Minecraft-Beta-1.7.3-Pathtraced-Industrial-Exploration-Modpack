package com.alexmcclellan.eebalance.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pack fix for BuildCraft (StationAPI port 1.7.0): its oil generator is only made when the world's
 * Init event fires, but a brand new world decorates its first chunks (while Beta looks for a spawn
 * point) before that, so creating a new world crashed with a NullPointerException in
 * ChunkDecorationListener. Make the generator on first use if it isn't there yet.
 * Does nothing when BuildCraft isn't installed.
 */
@Pseudo
@Mixin(targets = "net.danygames2014.buildcraft.worldgen.ChunkDecorationListener", remap = false)
public class BuildCraftOilFixMixin {
    @Inject(method = "decorateOverworld", at = @At("HEAD"), remap = false, require = 0)
    private void eebalance$makeOilGenerator(CallbackInfo ci) {
        try {
            java.lang.reflect.Field f = getClass().getField("oilSpringFeature");
            if (f.get(this) == null)
                f.set(this, Class.forName("net.danygames2014.buildcraft.worldgen.oil.OilSpringFeature", true, getClass().getClassLoader())
                        .getConstructor().newInstance());
        } catch (Throwable ignored) {}
    }
}
