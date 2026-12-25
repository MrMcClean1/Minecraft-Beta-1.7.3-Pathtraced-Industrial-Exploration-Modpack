package com.mrmcclean.eebalance.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.BookshelfBlock;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/**
 * Clean-room vanilla fix (B173-03): Bookshelves drop 3 books instead of nothing.
 */
@Mixin(Block.class)
public abstract class BetaBookshelfDropFixMixin {
    @Inject(method = "getDroppedItemId", at = @At("HEAD"), cancellable = true)
    private void eebalance$bookshelfDropItem(int blockMeta, Random random, CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof BookshelfBlock) {
            cir.setReturnValue(Item.BOOK.id);
        }
    }

    @Inject(method = "getDroppedItemCount", at = @At("HEAD"), cancellable = true)
    private void eebalance$bookshelfDropCount(Random random, CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof BookshelfBlock) {
            cir.setReturnValue(3);
        }
    }
}
