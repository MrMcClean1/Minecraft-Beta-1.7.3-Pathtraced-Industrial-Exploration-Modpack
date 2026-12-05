package com.mrmcclean.eebalance.mixin;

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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Caches StationAPI's SmeltingRegistry.getResultFor(ItemStack) by (itemId, damage).
 * Without this, every active furnace ticks through SmeltingRecipeManager.getRecipes().entrySet()
 * linearly with TagKey checks on every single server tick.
 */
@Mixin(value = SmeltingRegistry.class, remap = false)
public abstract class SmeltingCacheMixin {
    @Unique
    private static final Object eebalance$NO_RESULT = new Object();

    @Unique
    private static final ConcurrentHashMap<Long, Object> eebalance$cache = new ConcurrentHashMap<>();

    @Unique
    private static volatile int eebalance$lastSize = -1;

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
    private static void eebalance$syncSize() {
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
        eebalance$syncSize();
        Object cached = eebalance$cache.get(eebalance$key(stack));
        if (cached != null) {
            cir.setReturnValue(cached == eebalance$NO_RESULT ? null : (ItemStack) cached);
        }
    }

    @Inject(method = "getResultFor", at = @At("RETURN"), remap = false)
    private static void eebalance$store(ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        if (!eebalance$cacheable(stack)) return;
        if (eebalance$cache.size() >= 1024) eebalance$cache.clear();
        ItemStack res = cir.getReturnValue();
        eebalance$cache.put(eebalance$key(stack), res == null ? eebalance$NO_RESULT : res);
    }
}
