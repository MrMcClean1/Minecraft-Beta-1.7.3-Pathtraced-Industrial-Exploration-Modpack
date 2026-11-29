package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.blocks.ChunkLoaders;
import net.minecraft.server.world.chunk.ServerChunkCache;
import net.minecraft.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A server drops a chunk when no player is near it: not one a chunk loader holds. */
@Mixin(ServerChunkCache.class)
public abstract class ChunkLoaderKeepMixin {
    @Shadow private ServerWorld world;

    @Inject(method = "isLoaded", at = @At("HEAD"), cancellable = true)
    private void eebalance$keep(int x, int z, CallbackInfo ci) {
        if (ChunkLoaders.held(world, x, z) || com.mrmcclean.eebalance.blocks.MachineKeep.held(world, x, z)
                || com.mrmcclean.eebalance.bots.BotKeep.held(world, x, z)) ci.cancel();
    }
}
