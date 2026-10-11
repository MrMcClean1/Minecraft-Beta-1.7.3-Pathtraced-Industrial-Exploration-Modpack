package com.alexmcclellan.eebalance.mixin;

import net.minecraft.server.world.chunk.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A dimension's loaded chunks (/pt tps). Server only. */
@Mixin(ServerChunkCache.class)
public interface ServerChunkCacheAccessor {
    @Accessor("chunks")
    java.util.List<?> eebalance$chunks();
}
