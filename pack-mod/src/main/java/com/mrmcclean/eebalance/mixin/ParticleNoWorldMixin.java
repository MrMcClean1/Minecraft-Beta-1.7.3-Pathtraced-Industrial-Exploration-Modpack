package com.mrmcclean.eebalance.mixin;

import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pack fix: while the client has no world (changing dimension on a server, leaving one), the particles left over still
 * updated, and the Aether's patch on every entity reads the world to see if it's a client one: the game crashed
 * (a player changing dimension on the server, in the multiplayer test). They wait until there's a world again.
 */
@Mixin(ParticleManager.class)
public class ParticleNoWorldMixin {
    @Inject(method = "removeDeadParticles", at = @At("HEAD"), cancellable = true)
    private void eebalance$noWorld(CallbackInfo ci) {
        Object g = net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
        if (g instanceof net.minecraft.client.Minecraft mc && mc.world == null) ci.cancel();
    }
}
