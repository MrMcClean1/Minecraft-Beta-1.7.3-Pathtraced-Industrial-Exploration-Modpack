package com.mrmcclean.eebalance.mixin;

import net.minecraft.world.World;
import net.minecraft.world.storage.WorldStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A world's save storage (World.getWorldStorage is the server's only): where WorldGenAmounts keeps a world's amounts. */
@Mixin(World.class)
public interface WorldStorageAccessor {
    @Accessor("storage")
    WorldStorage eebalance$storage();
}
