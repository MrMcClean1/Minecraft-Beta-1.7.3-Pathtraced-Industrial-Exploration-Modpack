package com.alexmcclellan.packtest.mixin;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.modificationstation.stationapi.api.registry.ItemRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashSet;
import java.util.Set;

/**
 * Logs an item being saved that StationAPI has no name for (saving it fails and stops the game): which item, its
 * class and where the save came from, once per item number.
 */
@Mixin(ItemStack.class)
abstract class ItemSaveLogMixin {
    private static final Logger LOG = LoggerFactory.getLogger("Pack test");
    private static final Set<Integer> SEEN = new HashSet<>();
    @Shadow public int itemId;

    @Inject(method = "writeNbt", at = @At("HEAD"))
    private void packtest$checkName(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> cir) {
        Item item = itemId >= 0 && itemId < Item.ITEMS.length ? Item.ITEMS[itemId] : null;
        if ((item != null && ItemRegistry.INSTANCE.getId(item) != null) || !SEEN.add(itemId)) return;
        StringBuilder from = new StringBuilder();
        StackWalker.getInstance().walk(s -> s.skip(1).limit(8).map(f -> f.getClassName().replaceAll(".*\\.", "") + "." + f.getMethodName()).toList())
                .forEach(f -> from.append(' ').append(f));
        LOG.warn("Saving item {} ({}) that has no registry name:{}", itemId, item == null ? "no item" : item.getClass().getName(), from);
    }
}
