package com.mrmcclean.eebalance.mixin;

import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Beta's furnace fuel table (ModLoader's added fuels too): how long a stack burns, 0 if it isn't fuel. */
@Mixin(FurnaceBlockEntity.class)
public interface FurnaceFuelInvoker {
    @Invoker("getFuelTime")
    int eebalance$fuelTime(ItemStack stack);
}
