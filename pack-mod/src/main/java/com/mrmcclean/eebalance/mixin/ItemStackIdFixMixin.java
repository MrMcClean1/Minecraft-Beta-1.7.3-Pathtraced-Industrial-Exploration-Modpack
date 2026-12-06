package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.ItemIds;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pack fix: a stack made from a ModLoader block's number gets its block item's number instead (see ItemIds),
 * and guards isDamageable/writeNbt against unmapped null-Item stacks so a bad drop can never kick players
 * or crash chunk saving under StationAPI Flattening.
 */
@Mixin(ItemStack.class)
public class ItemStackIdFixMixin {
    @Inject(method = "<init>(III)V", at = @At("TAIL"))
    private void eebalance$fixId(int id, int count, int damage, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        self.itemId = ItemIds.fix(self.itemId);
    }

    @Inject(method = "readNbt", at = @At("TAIL"))
    private void eebalance$fixIdOnRead(NbtCompound nbt, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        self.itemId = ItemIds.fix(self.itemId);
    }

    @Inject(method = "isDamageable", at = @At("HEAD"), cancellable = true)
    private void eebalance$guardNullItemDamageable(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!eebalance$hasValidItem(self)) {
            self.itemId = ItemIds.fix(self.itemId);
            if (!eebalance$hasValidItem(self)) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "writeNbt", at = @At("HEAD"), cancellable = true)
    private void eebalance$guardNullItemWriteNbt(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!eebalance$hasValidItem(self)) {
            self.itemId = ItemIds.fix(self.itemId);
            if (!eebalance$hasValidItem(self)) {
                nbt.putShort("id", (short) 0);
                nbt.putByte("Count", (byte) 0);
                nbt.putShort("Damage", (short) 0);
                cir.setReturnValue(nbt);
            }
        }
    }

    private static boolean eebalance$hasValidItem(ItemStack s) {
        return s.itemId > 0 && s.itemId < Item.ITEMS.length && Item.ITEMS[s.itemId] != null;
    }
}
