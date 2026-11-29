package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.blocks.ChunkLoaders;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** The chunk loaders' chunks join the chunks near players that get random ticks (crops, saplings, grass, fire). */
@Mixin(World.class)
public abstract class ChunkLoaderActiveMixin {
    @Shadow private Set activeChunks;

    @Inject(method = "manageChunkUpdatesAndEvents", at = @At(value = "FIELD", target = "Lnet/minecraft/world/World;ambientSoundCounter:I", ordinal = 0))
    private void eebalance$loaderChunks(CallbackInfo ci) {
        ChunkLoaders.addActive((World) (Object) this, activeChunks);
        com.mrmcclean.eebalance.bots.BotKeep.addActive((World) (Object) this, activeChunks);
    }
}
