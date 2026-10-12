package com.alexmcclellan.eebalance.mixin.ami;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The recipe viewer finds an item's kinds by asking its name for each damage value, and fails on a null name: the
 * whole item is then left out of the list (Advanced Machines' machines answer null past their last kind). For an item
 * that answers null for any of the first 16 values, this lists just the values with a name of their own.
 */
@Mixin(targets = "net.glasslauncher.mods.alwaysmoreitems.util.StackHelper", remap = false)
public abstract class StackHelperMixin {
    @Inject(method = "getSubtypes(Lnet/minecraft/class_124;I)Ljava/util/List;", at = @At("HEAD"), cancellable = true, remap = false)
    private void eebalance$namedKindsOnly(Item item, int count, CallbackInfoReturnable<List<ItemStack>> cir) {
        if (item == null || !item.hasSubtypes()) return;
        List<ItemStack> named = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean sawNull = false;
        for (int meta = 0; meta < 16; meta++) {
            String key = eebalance$name(item, meta);
            if (key == null) { sawNull = true; continue; }
            if (seen.add(key)) named.add(new ItemStack(item, count, meta));
        }
        if (sawNull && !named.isEmpty()) cir.setReturnValue(named);
    }

    @Unique
    private static String eebalance$name(Item item, int meta) {
        try {
            return item.getTranslationKey(new ItemStack(item, 1, meta));
        } catch (Throwable t) {
            return null;
        }
    }
}
