package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.FlatAndSkylands;
import net.minecraft.server.world.chunk.ServerChunkCache;
import net.minecraft.world.ServerWorld;
import net.minecraft.world.chunk.ChunkSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flat worlds (a server): ores and the mods' decoration (FlatAndSkylands). */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheFlatMixin {
    @Shadow private ChunkSource generator;
    @Shadow private ServerWorld world;

    @Inject(method = "decorate", at = @At("HEAD"))
    private void eebalance$flat(ChunkSource source, int x, int z, CallbackInfo ci) {
        if (FlatAndSkylands.active(world)) FlatAndSkylands.decorateFlat(world, generator, ((ServerChunkCache) (Object) this).getChunk(x, z), x, z);
    }
}
