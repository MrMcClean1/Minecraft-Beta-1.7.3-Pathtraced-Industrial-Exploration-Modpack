package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.WorldGenAmounts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** World amounts, Better World Options' infinite Indev: which world a chunk is for (InfiniteIndevFeatures has no world). */
@Pseudo
@Mixin(targets = "com.itselix99.betterworldoptions.world.worldtypes.indev223.Indev223ChunkGenerator")
public abstract class BwoIndevChunkMixin {
    @Inject(method = "method_1806", at = @At("HEAD"), remap = false, require = 0)
    private void eebalance$chunk(int x, int z, CallbackInfoReturnable<Object> cir) { WorldGenAmounts.generating.set(WorldGenAmounts.worldOf(this)); }

    @Inject(method = "method_1798", at = @At("HEAD"), remap = false, require = 0)
    private void eebalance$terrain(int x, int z, byte[] blocks, net.minecraft.world.biome.Biome[] biomes, double[] temps, CallbackInfo ci) {
        WorldGenAmounts.generating.set(WorldGenAmounts.worldOf(this));
    }
}
