package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.ItemIds;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pack fix: a stack made from a ModLoader block's number gets its block item's number instead (see ItemIds). */
@Mixin(ItemStack.class)
public class ItemStackIdFixMixin {
    @Inject(method = "<init>(III)V", at = @At("TAIL"))
    private void eebalance$fixId(int id, int count, int damage, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        self.itemId = ItemIds.fix(self.itemId);
    }
}
