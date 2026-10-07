package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.EEBalance;
import net.minecraft.recipe.CraftingRecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The first time anything is crafted (all mods have added their recipes by then, on a client or a server),
 * Equivalent Exchange's recipes are set to the chosen difficulty.
 */
@Mixin(CraftingRecipeManager.class)
public abstract class CraftingRecipeManagerMixin {
    @Inject(method = "craft", at = @At("HEAD"))
    private void eebalance$applyFirst(CallbackInfoReturnable<?> cir) {
        EEBalance.applyOnce();
    }
}
