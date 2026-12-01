package com.mrmcclean.eebalance.mixin;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/**
 * Pack fix for Foodies: a crop's tick first breaks it if it can't grow there (its farmland trampled to dirt, say),
 * then goes on to read the crop's age from the spot, which is air by then, and the game crashed. Here the tick stops
 * once the crop is gone (all three kinds of Foodies crop have their own tick).
 */
@Pseudo
@Mixin(targets = {"io.github.sayuzaur.foodies.block.crops.BaseCrops", "io.github.sayuzaur.foodies.block.crops.ChiliCrops",
        "io.github.sayuzaur.foodies.block.crops.RegrowingCrops"}, remap = false)
public class FoodiesCropTickMixin {
    @Inject(method = "method_1602", remap = false, require = 0, cancellable = true,
            at = @At(value = "INVOKE", shift = At.Shift.AFTER, remap = false,
                    target = "breakIfCannotGrow(Lnet/minecraft/class_18;III)V"))
    private void eebalance$stopIfBroken(World world, int x, int y, int z, Random random, CallbackInfo ci) {
        if (world.getBlockId(x, y, z) != ((Block) (Object) this).id) ci.cancel();
    }
}
