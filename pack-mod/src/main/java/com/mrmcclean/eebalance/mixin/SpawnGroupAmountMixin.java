package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.entity.SpawnGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** World amounts: how many mobs of a kind may be around (Beta: 70 monsters, 15 animals, 5 squid) scales. */
@Mixin(SpawnGroup.class)
public abstract class SpawnGroupAmountMixin {
    @Inject(method = "getCapacity", at = @At("RETURN"), cancellable = true)
    private void eebalance$cap(CallbackInfoReturnable<Integer> cir) {
        float m = WorldGenAmounts.mobs;
        if (m != 1f) cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValueI() * m)));
    }
}
