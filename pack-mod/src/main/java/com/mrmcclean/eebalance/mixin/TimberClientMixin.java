package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Timber;
import net.minecraft.client.InteractionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SingleplayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Timber in single player: you broke a block; if it was a tree's log, the rest of the tree comes down. */
@Mixin(SingleplayerInteractionManager.class)
public abstract class TimberClientMixin extends InteractionManager {
    @Unique private int eebalance$id, eebalance$meta;

    private TimberClientMixin(Minecraft minecraft) { super(minecraft); }

    @Inject(method = "breakBlock", at = @At("HEAD"))
    private void eebalance$before(int x, int y, int z, int direction, CallbackInfoReturnable<Boolean> cir) {
        eebalance$id = this.minecraft.world.getBlockId(x, y, z);
        eebalance$meta = this.minecraft.world.getBlockMeta(x, y, z);
        Timber.shearsBreaking.set(Timber.holdingShears(this.minecraft.player));
    }

    @Inject(method = "breakBlock", at = @At("RETURN"))
    private void eebalance$after(int x, int y, int z, int direction, CallbackInfoReturnable<Boolean> cir) {
        Timber.shearsBreaking.set(Boolean.FALSE);
        if (cir.getReturnValueZ()) Timber.afterBreak(this.minecraft.world, this.minecraft.player, x, y, z, eebalance$id, eebalance$meta);
    }
}
