package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.blocks.ChunkLoaders;
import net.minecraft.server.world.chunk.ServerChunkCache;
import net.minecraft.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A server drops a chunk when no player is near it (isLoaded queues it): not one a chunk loader, machine or bot
 * holds. And outside the Overworld the spawn area goes too (Beta never drops a chunk near any dimension's spawn: see
 * SpawnAreas).
 */
@Mixin(ServerChunkCache.class)
public abstract class ChunkLoaderKeepMixin {
    @Shadow private ServerWorld world;
    @Shadow private java.util.Set chunksToUnload;

    @SuppressWarnings("unchecked")
    @Inject(method = "isLoaded", at = @At("HEAD"), cancellable = true)
    private void eebalance$keep(int x, int z, CallbackInfo ci) {
        if (ChunkLoaders.held(world, x, z) || com.mrmcclean.eebalance.blocks.MachineKeep.held(world, x, z)
                || com.mrmcclean.eebalance.bots.BotKeep.held(world, x, z)) { ci.cancel(); return; }
        int dim;
        try { dim = world.dimension.id; } catch (Throwable t) { dim = 0; }
        if (dim != 0 && !com.mrmcclean.eebalance.blocks.SpawnAreas.keepOthers) {
            chunksToUnload.add(Integer.valueOf(net.minecraft.util.math.ChunkPos.hashCode(x, z))); // as Beta does outside a spawn area
            ci.cancel();
        }
    }
}
