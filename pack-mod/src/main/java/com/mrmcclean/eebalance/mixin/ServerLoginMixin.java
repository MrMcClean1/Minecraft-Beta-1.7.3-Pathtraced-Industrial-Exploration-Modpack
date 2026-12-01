package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.server.AntiCheat;
import com.mrmcclean.eebalance.server.Essentials;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerLoginNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Turns away players the anticheat banned for a while, and greets players with the message of the day. */
@Mixin(PlayerManager.class)
public abstract class ServerLoginMixin {
    @Inject(method = "connectPlayer", at = @At("HEAD"), cancellable = true)
    private void eebalance$tempban(ServerLoginNetworkHandler login, String name, CallbackInfoReturnable<ServerPlayerEntity> cir) {
        String refusal = AntiCheat.loginRefusal(name);
        if (refusal != null) {
            login.disconnect(refusal);
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "addPlayer", at = @At("TAIL"))
    private void eebalance$joined(ServerPlayerEntity player, CallbackInfo ci) {
        Essentials.onJoin(player);
        com.mrmcclean.eebalance.bots.Bots.serverJoined(player);
        com.mrmcclean.eebalance.packmods.PackModsServer.onJoin(player);
    }
}
