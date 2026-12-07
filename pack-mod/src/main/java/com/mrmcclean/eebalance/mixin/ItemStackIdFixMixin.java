package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.EEBalance;
import com.mrmcclean.eebalance.ItemIds;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pack fix: a stack made from a ModLoader block's number gets its block item's number instead (see ItemIds),
 * and guards ItemStack methods against unmapped null-Item stacks so a bad drop can never kick players
 * or crash chunk saving under StationAPI Flattening.
 */
@Mixin(ItemStack.class)
public class ItemStackIdFixMixin {
    private static final Set<Integer> EEBALANCE$LOGGED_UNMAPPED = ConcurrentHashMap.newKeySet();

    @Inject(method = "<init>(III)V", at = @At("TAIL"))
    private void eebalance$fixId(int id, int count, int damage, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        self.itemId = ItemIds.fix(self.itemId);
        if (self.itemId > 0 && !eebalance$hasValidItem(self) && EEBALANCE$LOGGED_UNMAPPED.add(self.itemId)) {
            Block b = (self.itemId < Block.BLOCKS.length) ? Block.BLOCKS[self.itemId] : null;
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            String caller = st.length > 4 ? st[4].toString() : "unknown";
            EEBalance.LOG.warn("ItemStackIdFixMixin: unmapped itemId={} (block={}) created at {}",
                self.itemId, b != null ? b.getClass().getName() : "none", caller);
        }
    }

    @Inject(method = "readNbt", at = @At("TAIL"))
    private void eebalance$fixIdOnRead(NbtCompound nbt, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        self.itemId = ItemIds.fix(self.itemId);
    }

    @Inject(method = "getMaxCount", at = @At("HEAD"), cancellable = true)
    private void eebalance$guardNullItemMaxCount(CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!eebalance$hasValidItem(self)) {
            self.itemId = ItemIds.fix(self.itemId);
            if (!eebalance$hasValidItem(self)) {
                cir.setReturnValue(1);
            }
        }
    }

    @Inject(method = "hasSubtypes", at = @At("HEAD"), cancellable = true)
    private void eebalance$guardNullItemHasSubtypes(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!eebalance$hasValidItem(self)) {
            self.itemId = ItemIds.fix(self.itemId);
            if (!eebalance$hasValidItem(self)) {
                cir.setReturnValue(false);
            }
        }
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
