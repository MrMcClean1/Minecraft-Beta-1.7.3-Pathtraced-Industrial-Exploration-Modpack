package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Timber;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Controls whether modded leaves (It's Not Copper Tools, Tropicraft palm/fruit leaves) drop leaf blocks without shears.
 * Disabled by default (Timber.nctLeafDrops = false): leaves only drop as blocks when broken with shears, like vanilla.
 */
@Mixin(Block.class)
public abstract class LeafDropsMixin {
    @Shadow
    protected abstract void dropStack(World world, int x, int y, int z, ItemStack stack);

    @Unique
    private static Block eebalance$palmSapling;
    @Unique
    private static boolean eebalance$palmSaplingLookedUp;

    @Inject(method = "dropStack", at = @At("HEAD"), cancellable = true)
    private void eebalance$filterLeafDrops(World world, int x, int y, int z, ItemStack stack, CallbackInfo ci) {
        if (Timber.nctLeafDrops || Timber.shearsBreaking.get() || stack == null) return;
        Block self = (Block) (Object) this;
        if (!Timber.isModdedLeafDropBlock(self)) return;
        Item selfItem = null;
        try { selfItem = self.asItem(); } catch (Throwable ignored) {}
        boolean isSelf = (selfItem != null && stack.getItem() == selfItem) || stack.itemId == self.id;
        if (!isSelf) return;
        ci.cancel();
        // PalmLeavesBlock only rolls saplings in afterBreak, not dropStacks; preserve its 1/20 sapling chance here.
        if (world != null && !world.isRemote && "net.danygames2014.tropicraft.block.PalmLeavesBlock".equals(self.getClass().getName())) {
            Block sap = eebalance$findPalmSapling();
            if (sap != null && world.random.nextInt(20) == 0) {
                dropStack(world, x, y, z, new ItemStack(sap, 1));
            }
        }
    }

    @Unique
    private static Block eebalance$findPalmSapling() {
        if (!eebalance$palmSaplingLookedUp) {
            eebalance$palmSaplingLookedUp = true;
            try {
                eebalance$palmSapling = (Block) Class.forName("net.danygames2014.tropicraft.Tropicraft").getField("palmSapling").get(null);
            } catch (Throwable ignored) {}
        }
        return eebalance$palmSapling;
    }
}
