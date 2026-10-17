package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.FlatAndSkylands;
import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skylands (Better World Options): Beta's ores in the islands once a chunk is decorated (FlatAndSkylands). */
@Pseudo
@Mixin(targets = "com.itselix99.betterworldoptions.world.worldtypes.SkylandsChunkGenerator")
public abstract class BwoSkylandsMixin {
    @Inject(method = "method_1803", at = @At("TAIL"), remap = false, require = 0)
    private void eebalance$ores(net.minecraft.world.chunk.ChunkSource source, int x, int z, CallbackInfo ci) {
        World w = WorldGenAmounts.worldOf(this);
        if ("Skylands".equals(FlatAndSkylands.type(w))) { FlatAndSkylands.betaOres(w, x, z); FlatAndSkylands.rubberTrees(w, x, z); }
    }
}
