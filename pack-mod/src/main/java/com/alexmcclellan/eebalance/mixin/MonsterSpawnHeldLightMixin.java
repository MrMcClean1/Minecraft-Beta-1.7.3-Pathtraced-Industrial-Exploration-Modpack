package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.HeldLight;
import net.minecraft.entity.mob.MonsterEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Held light counts when a monster checks it may spawn (natural spawning and spawners), like a placed torch's light. */
@Mixin(MonsterEntity.class)
public class MonsterSpawnHeldLightMixin {
    @Inject(method = "canSpawn", at = @At("HEAD"))
    private void eebalance$heldLightOn(CallbackInfoReturnable<Boolean> cir) { HeldLight.depth++; }

    @Inject(method = "canSpawn", at = @At("RETURN"))
    private void eebalance$heldLightOff(CallbackInfoReturnable<Boolean> cir) { HeldLight.depth--; }
}
