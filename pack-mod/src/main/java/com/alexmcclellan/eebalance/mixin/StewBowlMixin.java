package com.alexmcclellan.eebalance.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pack fix for FoodStacks: mushroom stew stacks, so eating one can't swap the stack for the bowl and FoodStacks throws
 * the bowl on the ground instead (lost in water or lava). Put it in the inventory; only what doesn't fit is dropped.
 */
@Mixin(PlayerEntity.class)
public class StewBowlMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void eebalance$bowlToInventory(ItemStack stack, CallbackInfo ci) {
        if (stack == null || Item.BOWL == null || stack.itemId != Item.BOWL.id) return;
        boolean fromStew = StackWalker.getInstance().walk(frames -> frames.limit(8).anyMatch(f -> f.getMethodName().contains("dropBowl")));
        if (!fromStew) return;
        PlayerEntity self = (PlayerEntity) (Object) this;
        self.inventory.addStack(stack);
        if (stack.count <= 0) ci.cancel();
    }
}
