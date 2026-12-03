package com.mrmcclean.eebalance.mixin;

import net.modificationstation.stationapi.api.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pack fix for multiplayer: two Aether mobs tell players to show them with a client handler under a name their mod
 * didn't register, which crashed every player near one ("Got mob handler id aether:MiniCloud, but found no
 * registered entity handler"). The mini cloud says aether:MiniCloud (registered as aether:Minicloud); Aether
 * Expansion's orange moa says aether:OrangeMoa (registered as aetherex:OrangeMoa). Each now names its own handler.
 * The pack test's handlers part checks every entity's handler.
 */
@Pseudo
@Mixin(targets = {"com.matthewperiut.aether.entity.special.EntityMiniCloud", "io.github.kaosreven.aetherex.entity.EntityOrangeMoa"}, remap = false)
public class AetherHandlerIdMixin {
    @Inject(method = "getHandlerIdentifier", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void eebalance$registeredId(CallbackInfoReturnable<Identifier> cir) {
        cir.setReturnValue(Identifier.of(getClass().getName().endsWith("EntityOrangeMoa") ? "aetherex:OrangeMoa" : "aether:Minicloud"));
    }
}
