package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Watchdog;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server watchdog's heartbeat, and the lighting budget (Watchdog). Server only. */
@Mixin(MinecraftServer.class)
public abstract class ServerTickMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void eebalance$tick(CallbackInfo ci) {
        Watchdog.tick((MinecraftServer) (Object) this);
        com.mrmcclean.eebalance.server.ServerFeatures.tick((MinecraftServer) (Object) this);
        com.mrmcclean.eebalance.server.GenBench.tick((MinecraftServer) (Object) this); // a genbench file: time new land
        com.mrmcclean.eebalance.server.EntityAudit.tick((MinecraftServer) (Object) this); // an entityaudit file: check every mod entity for multiplayer
        com.mrmcclean.eebalance.server.ChunkSender.tick((MinecraftServer) (Object) this); // chunks for players stuck after a far move
        com.mrmcclean.eebalance.smp.TwilightForestServer.serverTick((MinecraftServer) (Object) this);
        com.mrmcclean.eebalance.smp.ClassicGuiServer.serverTick((MinecraftServer) (Object) this);
        com.mrmcclean.eebalance.smp.ClassicServerTickBridge.serverTick((MinecraftServer) (Object) this);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void eebalance$tickEnd(CallbackInfo ci) {
        Watchdog.tickEnd();
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/ServerWorld;doLightingUpdates()Z"))
    private boolean eebalance$lighting(ServerWorld world) {
        return Watchdog.lighting(world);
    }

    @Redirect(method = "run", at = @At(value = "INVOKE", target = "Ljava/util/logging/Logger;log(Ljava/util/logging/Level;Ljava/lang/String;Ljava/lang/Throwable;)V"))
    private void eebalance$onServerCrash(java.util.logging.Logger logger, java.util.logging.Level level, String msg, Throwable t) {
        logger.log(level, msg, t);
        Watchdog.serverCrashed((MinecraftServer) (Object) this, t);
    }
}
