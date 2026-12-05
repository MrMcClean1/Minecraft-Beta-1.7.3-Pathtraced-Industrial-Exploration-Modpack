package com.mrmcclean.eebalance.mixin;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.modificationstation.stationapi.api.recipe.FuelRegistry;
import net.modificationstation.stationapi.api.tag.TagKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Caches StationAPI's FuelRegistry.getFuelTime(ItemStack) by (itemId, damage), avoiding
 * Stream / IntStream / OptionalInt allocations on every furnace fuel lookup and shift-click.
 */
@Mixin(value = FuelRegistry.class, remap = false)
public abstract class FuelCacheMixin {
    @Shadow @Final private static Reference2IntMap<TagKey<Item>> TAG_FUEL_TIME;
    @Shadow @Final private static Reference2ObjectMap<Item, Int2IntMap> ITEM_FUEL_TIME;

    @Unique
    private static final ConcurrentHashMap<Long, Integer> eebalance$cache = new ConcurrentHashMap<>();

    @Unique
    private static volatile int eebalance$lastSize = -1;

    @Unique
    private static void eebalance$syncSize() {
        int sz = (TAG_FUEL_TIME == null ? 0 : TAG_FUEL_TIME.size()) + (ITEM_FUEL_TIME == null ? 0 : ITEM_FUEL_TIME.size());
        if (sz != eebalance$lastSize) {
            eebalance$cache.clear();
            eebalance$lastSize = sz;
        }
    }

    @Inject(method = "getFuelTime", at = @At("HEAD"), cancellable = true, remap = false)
    private static void eebalance$fastFuel(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (stack == null || stack.getItem() == null) return;
        eebalance$syncSize();
        long key = ((long) stack.itemId << 32) | (stack.getDamage() & 0xFFFFFFFFL);
        Integer cached = eebalance$cache.get(key);
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "getFuelTime", at = @At("RETURN"), remap = false)
    private static void eebalance$storeFuel(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (stack == null || stack.getItem() == null) return;
        if (eebalance$cache.size() >= 1024) eebalance$cache.clear();
        long key = ((long) stack.itemId << 32) | (stack.getDamage() & 0xFFFFFFFFL);
        Integer val = cir.getReturnValue();
        if (val != null) eebalance$cache.put(key, val);
    }
}
