package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Timber;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Timber on a server: a player broke a block; if it was a tree's log, the rest of the tree comes down. */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class TimberServerMixin {
    @Shadow private ServerWorld world;
    @Shadow public PlayerEntity player;
    @Unique private int eebalance$id, eebalance$meta;

    @Inject(method = "tryBreakBlock", at = @At("HEAD"))
    private void eebalance$before(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        eebalance$id = world.getBlockId(x, y, z);
        eebalance$meta = world.getBlockMeta(x, y, z);
        Timber.shearsBreaking.set(Timber.holdingShears(player));
    }

    @Inject(method = "tryBreakBlock", at = @At("RETURN"))
    private void eebalance$after(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        Timber.shearsBreaking.set(Boolean.FALSE);
        if (cir.getReturnValueZ()) Timber.afterBreak(world, player, x, y, z, eebalance$id, eebalance$meta);
    }
}
