package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.ConveyorUv;
import net.minecraft.block.Block;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Apron's ModLoader hands a classic mod's own block models to the mod: see {@link ConveyorUv}. */
@Pseudo
@Mixin(targets = "modloader.ModLoader", remap = false)
public class ConveyorRenderMixin {
    @Inject(method = "RenderWorldBlock", at = @At("HEAD"), remap = false, require = 0)
    private static void eebalance$begin(net.minecraft.client.render.block.BlockRenderManager renderer, BlockView world, int x, int y, int z, Block block, int model, CallbackInfoReturnable<Boolean> cir) {
        ConveyorUv.begin(block, world, x, y, z);
    }

    @Inject(method = "RenderWorldBlock", at = @At("RETURN"), remap = false, require = 0)
    private static void eebalance$end(net.minecraft.client.render.block.BlockRenderManager renderer, BlockView world, int x, int y, int z, Block block, int model, CallbackInfoReturnable<Boolean> cir) {
        ConveyorUv.end();
    }
}
