package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.FlatAndSkylands;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.ChunkSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flat worlds (single player): ores and the mods' decoration (FlatAndSkylands). */
@Mixin(ChunkCache.class)
public abstract class ChunkCacheFlatMixin {
    @Shadow private ChunkSource generator;
    @Shadow private World world;

    @Inject(method = "decorate", at = @At("HEAD"))
    private void eebalance$flat(ChunkSource source, int x, int z, CallbackInfo ci) {
        if (FlatAndSkylands.active(world)) FlatAndSkylands.decorateFlat(world, generator, ((ChunkCache) (Object) this).getChunk(x, z), x, z);
    }
}
