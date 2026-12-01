package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

/**
 * Pack fix for SmoothBeta: it makes every entity from a fast constructor taking just the world, and stopped the game
 * at start when one has none (Logistics Pipes' items moving in pipes are only ever made by the pipes). Such an entity
 * gets the game's own answer instead: none.
 */
@Pseudo
@Mixin(targets = "net.mine_diver.smoothbeta.entity.SmoothEntityRegistry", remap = false)
public class SmoothBetaEntityMixin {
    @Inject(method = "findConstructor", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void eebalance$noWorldConstructor(Class<?> type, CallbackInfoReturnable<Function<World, Entity>> cir) {
        try { type.getDeclaredConstructor(World.class); }
        catch (NoSuchMethodException e) { cir.setReturnValue(world -> null); }
    }
}
