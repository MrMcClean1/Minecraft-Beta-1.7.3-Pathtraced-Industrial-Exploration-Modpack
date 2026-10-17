package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.world.NaturalSpawner;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** World amounts: mob spawning uses the spawning world's mob amount (SpawnGroupAmountMixin); none: no spawning at all. */
@Mixin(NaturalSpawner.class)
public abstract class SpawnerAmountMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private static void eebalance$world(World world, boolean animals, boolean monsters, CallbackInfoReturnable<Integer> cir) {
        WorldGenAmounts.mobs = WorldGenAmounts.of(world)[WorldGenAmounts.MOBS];
        if (WorldGenAmounts.mobs <= 0f) cir.setReturnValue(0);
    }
}
