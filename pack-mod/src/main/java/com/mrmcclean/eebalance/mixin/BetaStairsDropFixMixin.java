package com.mrmcclean.eebalance.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.StairsBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/**
 * Clean-room vanilla fix (B173-03): Wooden and cobblestone stairs drop themselves.
 */
@Mixin(StairsBlock.class)
public abstract class BetaStairsDropFixMixin {
    @Inject(method = "getDroppedItemId", at = @At("HEAD"), cancellable = true)
    private void eebalance$dropSelf(int blockMeta, Random random, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(((Block) (Object) this).id);
    }
}
