package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.LargeCaverns;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.gen.carver.Carver;
import net.minecraft.world.gen.carver.CaveCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Runs LargeCaverns right after Beta's Overworld CaveCarver finishes carving a chunk.
 * Filtering on CaveCarver keeps NetherCaveCarver and Better World Options' RavineWorldCarver untouched.
 */
@Mixin(Carver.class)
public abstract class LargeCavernsMixin {
    @Inject(method = "carve(Lnet/minecraft/world/chunk/ChunkSource;Lnet/minecraft/world/World;II[B)V", at = @At("TAIL"))
    private void eebalance$largeCaverns(ChunkSource source, World world, int chunkX, int chunkZ, byte[] blocks, CallbackInfo ci) {
        if ((Object) this instanceof CaveCarver) {
            LargeCaverns.carve(world, chunkX, chunkZ, blocks);
        }
    }
}
