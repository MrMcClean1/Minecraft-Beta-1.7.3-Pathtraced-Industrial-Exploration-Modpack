package com.mrmcclean.eebalance.mixin;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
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

/**
 * Caches StationAPI's FuelRegistry.getFuelTime(ItemStack) in a zero-boxing primitive
 * Long2IntOpenHashMap keyed by (itemId, damage), avoiding Stream / IntStream / OptionalInt /
 * boxed Long/Integer allocations on every furnace fuel lookup and shift-click.
 */
@Mixin(value = FuelRegistry.class, remap = false)
public abstract class FuelCacheMixin {
    @Shadow @Final private static Reference2IntMap<TagKey<Item>> TAG_FUEL_TIME;
    @Shadow @Final private static Reference2ObjectMap<Item, Int2IntMap> ITEM_FUEL_TIME;

    @Unique
    private static final int eebalance$MISS = Integer.MIN_VALUE;

    @Unique
    private static final Long2IntOpenHashMap eebalance$cache = new Long2IntOpenHashMap(256);

    @Unique
    private static int eebalance$lastSize = -1;

    static {
        eebalance$cache.defaultReturnValue(eebalance$MISS);
    }

    @Unique
    private static void eebalance$syncSizeLocked() {
        int sz = (TAG_FUEL_TIME == null ? 0 : TAG_FUEL_TIME.size()) + (ITEM_FUEL_TIME == null ? 0 : ITEM_FUEL_TIME.size());
        if (sz != eebalance$lastSize) {
            eebalance$cache.clear();
            eebalance$lastSize = sz;
        }
    }

    @Inject(method = "getFuelTime", at = @At("HEAD"), cancellable = true, remap = false)
    private static void eebalance$fastFuel(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (stack == null || stack.getItem() == null) return;
        long key = ((long) stack.itemId << 32) | (stack.getDamage() & 0xFFFFFFFFL);
        int cached;
        synchronized (eebalance$cache) {
            eebalance$syncSizeLocked();
            cached = eebalance$cache.get(key);
        }
        if (cached != eebalance$MISS) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "getFuelTime", at = @At("RETURN"), remap = false)
    private static void eebalance$storeFuel(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (stack == null || stack.getItem() == null) return;
        Integer val = cir.getReturnValue();
        if (val == null) return;
        long key = ((long) stack.itemId << 32) | (stack.getDamage() & 0xFFFFFFFFL);
        synchronized (eebalance$cache) {
            if (eebalance$cache.size() >= 1024) eebalance$cache.clear();
            eebalance$cache.put(key, val.intValue());
        }
    }
}
