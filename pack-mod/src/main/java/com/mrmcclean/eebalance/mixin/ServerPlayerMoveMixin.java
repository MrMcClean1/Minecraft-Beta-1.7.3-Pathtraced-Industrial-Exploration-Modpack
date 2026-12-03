package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes each player's movement packets for ChunkSender (Beta sends a player chunks only then). Server only. */
@Mixin(ServerPlayNetworkHandler.class)
public class ServerPlayerMoveMixin {
    @Shadow private ServerPlayerEntity player;

    @Inject(method = "onPlayerMove", at = @At("HEAD"))
    private void eebalance$moved(CallbackInfo ci) {
        if (player != null) com.mrmcclean.eebalance.server.ChunkSender.moved(player);
    }
}
