package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.HeldLight;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Held light (see HeldLight): while a game light check runs, a block near a player holding a torch reads as lit. */
@Mixin(World.class)
public class WorldHeldLightMixin {
    @Inject(method = "getLightLevel(III)I", at = @At("RETURN"), cancellable = true)
    private void eebalance$heldLight(int x, int y, int z, CallbackInfoReturnable<Integer> cir) {
        if (HeldLight.depth <= 0) return;
        int held = HeldLight.at((World) (Object) this, x, y, z);
        if (held > cir.getReturnValueI()) cir.setReturnValue(held);
    }

    @Inject(method = "getBrightness(Lnet/minecraft/world/LightType;III)I", at = @At("RETURN"), cancellable = true)
    private void eebalance$heldBlockLight(LightType type, int x, int y, int z, CallbackInfoReturnable<Integer> cir) {
        if (HeldLight.depth <= 0 || type != LightType.BLOCK) return;
        int held = HeldLight.at((World) (Object) this, x, y, z);
        if (held > cir.getReturnValueI()) cir.setReturnValue(held);
    }
}
