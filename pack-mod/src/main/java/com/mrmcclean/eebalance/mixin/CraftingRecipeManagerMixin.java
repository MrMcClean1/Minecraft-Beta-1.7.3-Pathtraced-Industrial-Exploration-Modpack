package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.EEBalance;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.CraftingRecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1. The first time anything is crafted (all mods have added their recipes by then, on a client or a server),
 *    Equivalent Exchange's recipes are set to the chosen difficulty.
 * 2. Fast-paths empty crafting grids and caches recipe lookups (positive and negative) in a bounded LRU map,
 *    so crafting tables and shift-click crafting avoid linearly scanning 2,000+ recipes on slow CPUs (Raspberry Pi)
 *    while preserving all recipe mixins (StationAPI CraftingResultEvent, BuildCraft facades, NameTag, TrophyCraftMixin).
 */
@Mixin(value = CraftingRecipeManager.class, priority = 1500)
public abstract class CraftingRecipeManagerMixin {
    @Shadow private List recipes;

    @Unique
    private static final CraftingRecipe eebalance$NO_RECIPE = new CraftingRecipe() {
        @Override public boolean matches(CraftingInventory inv) { return false; }
        @Override public ItemStack craft(CraftingInventory inv) { return null; }
        @Override public int getSize() { return 0; }
        @Override public ItemStack getOutput() { return null; }
    };

    @Unique
    private static final class eebalance$GridKey {
        final int size;
        final long[] slots;
        final int hash;

        eebalance$GridKey(int size, long[] slots) {
            this.size = size;
            this.slots = slots;
            this.hash = 31 * size + Arrays.hashCode(slots);
        }

        @Override public int hashCode() { return hash; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof eebalance$GridKey other)) return false;
            return this.size == other.size && Arrays.equals(this.slots, other.slots);
        }
    }

    @Unique
    private static final class eebalance$CallState {
        int depth;
        boolean skipLoop;
        boolean ranFullScan;
        CraftingRecipe fastRecipe;
        CraftingRecipe matchedRecipe;
        eebalance$GridKey key;
        int listSizeAtStart;
    }

    @Unique
    private static final ThreadLocal<eebalance$CallState> eebalance$STATE = ThreadLocal.withInitial(eebalance$CallState::new);

    @Unique
    private final Map<eebalance$GridKey, CraftingRecipe> eebalance$cache = new LinkedHashMap<eebalance$GridKey, CraftingRecipe>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<eebalance$GridKey, CraftingRecipe> eldest) {
            return size() > 512;
        }
    };

    @Unique
    private int eebalance$cachedRecipeCount = -1;

    @Unique
    private static boolean eebalance$hasNbt(ItemStack s) {
        try {
            NbtCompound nbt = s.getStationNbt();
            return nbt != null && !nbt.values().isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    @Inject(method = "craft", at = @At("HEAD"))
    private void eebalance$applyFirstAndCheckCache(CraftingInventory inv, CallbackInfoReturnable<ItemStack> cir) {
        EEBalance.applyOnce();
        eebalance$CallState st = eebalance$STATE.get();
        if (st.depth++ > 0) return;

        st.skipLoop = false;
        st.ranFullScan = false;
        st.fastRecipe = null;
        st.matchedRecipe = null;
        st.key = null;

        if (inv == null || recipes == null) return;
        int n = inv.size();
        if (n <= 0 || n > 16) return;

        // Zero-allocation fast-path for empty crafting grids (>80% of inventory screen events)
        boolean any = false;
        for (int i = 0; i < n; i++) {
            if (inv.getStack(i) != null) {
                any = true;
                break;
            }
        }
        if (!any) {
            st.skipLoop = true;
            return;
        }

        boolean cacheable = true;
        long[] sig = new long[n];
        for (int i = 0; i < n; i++) {
            ItemStack s = inv.getStack(i);
            if (s == null) {
                sig[i] = -1L;
            } else {
                Item item = s.getItem();
                if (item == null || item.isDamageable() || eebalance$hasNbt(s)) {
                    cacheable = false;
                    break;
                }
                sig[i] = ((long) s.itemId << 32) | (s.getDamage() & 0xFFFFFFFFL);
            }
        }
        if (!cacheable) return;

        int listSize = recipes.size();
        eebalance$GridKey key = new eebalance$GridKey(n, sig);
        CraftingRecipe cached;
        synchronized (eebalance$cache) {
            if (eebalance$cachedRecipeCount != listSize) {
                eebalance$cache.clear();
                eebalance$cachedRecipeCount = listSize;
            }
            cached = eebalance$cache.get(key);
        }

        if (cached == eebalance$NO_RECIPE) {
            st.skipLoop = true;
            return;
        }
        if (cached != null) {
            if (cached.matches(inv)) {
                st.fastRecipe = cached;
                return;
            }
            synchronized (eebalance$cache) {
                eebalance$cache.remove(key);
            }
        }

        st.key = key;
        st.listSizeAtStart = listSize;
        st.ranFullScan = true;
    }

    @Redirect(method = "craft", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I"))
    private int eebalance$loopSize(List<?> list) {
        eebalance$CallState st = eebalance$STATE.get();
        if (st.depth == 1) {
            if (st.skipLoop) return 0;
            if (st.fastRecipe != null) return 1;
        }
        return list.size();
    }

    @Redirect(method = "craft", at = @At(value = "INVOKE", target = "Ljava/util/List;get(I)Ljava/lang/Object;"))
    private Object eebalance$loopGet(List<?> list, int index) {
        eebalance$CallState st = eebalance$STATE.get();
        if (st.depth == 1 && st.fastRecipe != null) {
            return st.fastRecipe;
        }
        return list.get(index);
    }

    @Redirect(method = "craft", at = @At(value = "INVOKE", target = "Lnet/minecraft/recipe/CraftingRecipe;matches(Lnet/minecraft/inventory/CraftingInventory;)Z"))
    private boolean eebalance$trackMatch(CraftingRecipe recipe, CraftingInventory inv) {
        eebalance$CallState st = eebalance$STATE.get();
        if (st.depth == 1 && st.fastRecipe == recipe) {
            st.matchedRecipe = recipe;
            return true;
        }
        boolean matched = recipe.matches(inv);
        if (matched && st.depth == 1) {
            st.matchedRecipe = recipe;
        }
        return matched;
    }

    @Inject(method = "craft", at = @At("RETURN"))
    private void eebalance$recordCache(CraftingInventory inv, CallbackInfoReturnable<ItemStack> cir) {
        eebalance$CallState st = eebalance$STATE.get();
        int d = --st.depth;
        if (d < 0) {
            st.depth = 0;
            return;
        }
        if (d > 0) return;

        eebalance$GridKey key = st.key;
        CraftingRecipe matched = st.matchedRecipe;
        boolean fullScan = st.ranFullScan;
        int sizeAtStart = st.listSizeAtStart;

        st.skipLoop = false;
        st.ranFullScan = false;
        st.fastRecipe = null;
        st.matchedRecipe = null;
        st.key = null;

        if (!fullScan || key == null || recipes == null) return;
        int sizeNow = recipes.size();
        if (sizeNow != sizeAtStart) return;

        CraftingRecipe toStore = matched != null ? matched : eebalance$NO_RECIPE;
        synchronized (eebalance$cache) {
            if (eebalance$cachedRecipeCount == sizeNow) {
                eebalance$cache.put(key, toStore);
            }
        }
    }
}
