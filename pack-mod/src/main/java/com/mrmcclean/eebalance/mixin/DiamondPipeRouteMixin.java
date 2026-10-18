package com.mrmcclean.eebalance.mixin;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.danygames2014.buildcraft.block.entity.pipe.DiamondPipeBlockEntity;
import net.minecraft.item.ItemStack;
import net.modificationstation.stationapi.api.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pack fix for BuildCraft's diamond pipe (StationAPI port 1.7.0). Its port sends an item out of every side that has
 * no filter set AND out of the sides whose filter matches, so a filter on one side never kept anything off the
 * others. Real BuildCraft only uses the unfiltered sides when no filter matches the item: matching sides win.
 * Does nothing when BuildCraft isn't installed.
 */
@Pseudo
@Mixin(value = DiamondPipeBlockEntity.class, remap = false)
public abstract class DiamondPipeRouteMixin {
    private static Object[] sides(Object self) throws Exception {
        Class<?> e = Class.forName("net.danygames2014.buildcraft.block.entity.pipe.DiamondPipeBlockEntity$FilterDirection", true, self.getClass().getClassLoader());
        return e.getEnumConstants();
    }

    @Inject(method = "calculateItemRoute", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void eebalance$matchingSidesWin(ItemStack stack, CallbackInfoReturnable<ObjectArrayList<Direction>> cir) {
        try {
            DiamondPipeBlockEntity self = (DiamondPipeBlockEntity) (Object) this;
            ObjectArrayList<Direction> out = new ObjectArrayList<>();
            ObjectArrayList<Direction> open = new ObjectArrayList<>();
            for (Object fd : sides(self)) {
                Class<?> c = fd.getClass();
                int start = c.getField("startIndex").getInt(fd), end = c.getField("endIndex").getInt(fd);
                Direction side = (Direction) c.getField("side").get(fd);
                boolean any = false, hit = false;
                for (int i = start; i < end; i++) {
                    ItemStack f = self.filterInventory[i];
                    if (f == null) continue;
                    any = true;
                    if (f.itemId == stack.itemId && (!self.filterMeta || f.getDamage() == stack.getDamage())) hit = true;
                }
                if (!any) open.add(side);
                else if (hit) out.add(side);
            }
            // tag matching (the port's "Tags" toggle) is left to the original answer: keep any side it matched
            ObjectArrayList<Direction> orig = cir.getReturnValue();
            if (self.filterTags && orig != null) for (Direction d : orig) if (!open.contains(d) && !out.contains(d)) out.add(d);
            cir.setReturnValue(out.isEmpty() ? open : out);
        } catch (Throwable ignored) {}
    }
}
