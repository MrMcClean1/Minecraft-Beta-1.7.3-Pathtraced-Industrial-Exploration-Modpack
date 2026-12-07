package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.EEBalance;
import com.mrmcclean.eebalance.ItemIds;
import net.minecraft.block.Block;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents picking up an ItemEntity with an unmapped/null Item from throwing a NullPointerException
 * inside PlayerInventory.addStack (which kicks the player with "Internal Server Error").
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityPickupGuardMixin {
    @Shadow public ItemStack stack;

    @Inject(method = "onPlayerInteraction", at = @At("HEAD"), cancellable = true)
    private void eebalance$guardInvalidPickup(PlayerEntity player, CallbackInfo ci) {
        if (this.stack == null || this.stack.count <= 0) {
            ((ItemEntity) (Object) this).markDead();
            ci.cancel();
            return;
        }
        int id = this.stack.itemId;
        if (id <= 0 || id >= Item.ITEMS.length || Item.ITEMS[id] == null) {
            int fixed = ItemIds.fix(id);
            if (fixed > 0 && fixed < Item.ITEMS.length && Item.ITEMS[fixed] != null) {
                this.stack.itemId = fixed;
                return;
            }
            Block b = (id > 0 && id < Block.BLOCKS.length) ? Block.BLOCKS[id] : null;
            EEBalance.LOG.warn("ItemEntityPickupGuard: discarded invalid dropped itemId={} (block={}) near player {}",
                id, b != null ? b.getClass().getName() : "none", player != null ? player.name : "?");
            ((ItemEntity) (Object) this).markDead();
            ci.cancel();
        }
    }
}
