package com.mrmcclean.eebalance.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * Pack fix for Apron with SmoothBeta: Apron tells SmoothBeta about each classic mod's entity (Equivalent Exchange's,
 * IndustrialCraft's...) through SmoothBeta's old registerNoID, which SmoothBeta 1.1.8 no longer has, and the game
 * crashed at start. The entity goes into SmoothBeta's table of names to constructors here instead, as registerNoID did.
 */
@Pseudo
@Mixin(targets = "io.github.fabriccompatibilitylayers.modloader.stapi.compat.SmoothBetaCompat", remap = false)
public class ApronSmoothBetaMixin {
    @Inject(method = "registerEntity", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    @SuppressWarnings("unchecked")
    private static void eebalance$byName(Class<?> type, String name, CallbackInfo ci) {
        ci.cancel();
        try {
            Class<?> reg = Class.forName("net.mine_diver.smoothbeta.entity.SmoothEntityRegistry");
            Method find = reg.getDeclaredMethod("findConstructor", Class.class);
            find.setAccessible(true);
            for (java.lang.reflect.Field f : reg.getDeclaredFields())
                if (Map.class.isAssignableFrom(f.getType()) && !f.getType().getName().contains("Int2Object")) {
                    f.setAccessible(true);
                    ((Map<String, Object>) f.get(null)).put(name, find.invoke(null, type));
                    return;
                }
        } catch (Throwable t) {
            org.apache.logging.log4j.LogManager.getLogger("EE Balance").warn("SmoothBeta couldn't take {} ({}): {}", name, type.getName(), t.toString());
        }
    }
}
