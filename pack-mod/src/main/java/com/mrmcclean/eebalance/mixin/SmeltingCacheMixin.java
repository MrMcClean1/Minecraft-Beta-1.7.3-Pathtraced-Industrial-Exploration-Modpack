package com.mrmcclean.eebalance.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.recipe.SmeltingRecipeManager;
import net.modificationstation.stationapi.api.recipe.SmeltingRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Caches StationAPI's SmeltingRegistry.getResultFor(ItemStack) in a zero-boxing primitive
 * Long2ObjectOpenHashMap keyed by (itemId, damage).
 * Always stores and returns defensive ItemStack.copy() instances so callers mutating stack count
 * or damage can never corrupt the shared cache entry.
 */
@Mixin(value = SmeltingRegistry.class, remap = false)
public abstract class SmeltingCacheMixin {
    @Unique
    private static final Object eebalance$NO_RESULT = new Object();

    @Unique
    private static final Long2ObjectOpenHashMap<Object> eebalance$cache = new Long2ObjectOpenHashMap<>(256);

    @Unique
    private static int eebalance$lastSize = -1;

    @Unique
    private static boolean eebalance$cacheable(ItemStack stack) {
        if (stack == null) return false;
        Item item = stack.getItem();
        if (item == null || item.isDamageable()) return false;
        try {
            NbtCompound nbt = stack.getStationNbt();
            return nbt == null || nbt.values().isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    @Unique
    private static long eebalance$key(ItemStack stack) {
        return ((long) stack.itemId << 32) | (stack.getDamage() & 0xFFFFFFFFL);
    }

    @Unique
    private static void eebalance$syncSizeLocked() {
        Map<?, ?> map = SmeltingRecipeManager.getInstance().getRecipes();
        int sz = map == null ? 0 : map.size();
        if (sz != eebalance$lastSize) {
            eebalance$cache.clear();
            eebalance$lastSize = sz;
        }
    }

    @Inject(method = "getResultFor", at = @At("HEAD"), cancellable = true, remap = false)
    private static void eebalance$fastGet(ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        if (!eebalance$cacheable(stack)) return;
        long key = eebalance$key(stack);
        Object cached;
        synchronized (eebalance$cache) {
            eebalance$syncSizeLocked();
            cached = eebalance$cache.get(key);
        }
        if (cached != null) {
            cir.setReturnValue(cached == eebalance$NO_RESULT ? null : ((ItemStack) cached).copy());
        }
    }

    @Inject(method = "getResultFor", at = @At("RETURN"), remap = false)
    private static void eebalance$store(ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        if (!eebalance$cacheable(stack)) return;
        long key = eebalance$key(stack);
        ItemStack res = cir.getReturnValue();
        Object toStore = res == null ? eebalance$NO_RESULT : res.copy();
        synchronized (eebalance$cache) {
            if (eebalance$cache.size() >= 1024) eebalance$cache.clear();
            eebalance$cache.put(key, toStore);
        }
    }
}
