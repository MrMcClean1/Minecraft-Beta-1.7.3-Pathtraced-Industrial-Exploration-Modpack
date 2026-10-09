package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.ItemIds;
import net.minecraft.recipe.SmeltingRecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Pack fix: a smelting recipe keyed by a ModLoader block's number (IC2's copper and tin ore) is keyed by its item instead. */
@Mixin(SmeltingRecipeManager.class)
public class SmeltingIdFixMixin {
    @ModifyVariable(method = "addRecipe", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int eebalance$fixInput(int inputId) {
        return ItemIds.fix(inputId);
    }
}
