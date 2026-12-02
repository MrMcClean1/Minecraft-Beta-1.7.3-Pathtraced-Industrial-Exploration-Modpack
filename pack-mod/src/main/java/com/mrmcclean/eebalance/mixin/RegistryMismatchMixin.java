package com.mrmcclean.eebalance.mixin;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.world.ClientWorld;
import net.modificationstation.stationapi.impl.client.network.ClientRegistryNetworkHandler;
import net.modificationstation.stationapi.impl.network.packet.s2c.play.RemapClientRegistryS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Joining a server whose blocks and items the client can't match (StationAPI's registry check) crashed the game. The
 * pack's usual cause: It's Not Copper Tools on the client (single player only: it changes how Beta's fluids, buckets
 * and recipes register, so the server's list has entries this client hasn't). Now the client leaves the server and
 * says so, and what to switch off in Pack Mods.
 */
@Mixin(value = ClientRegistryNetworkHandler.class, remap = false)
public class RegistryMismatchMixin {
    private static boolean eebalance$inside;

    @Inject(method = "onRemapClientRegistry", at = @At("HEAD"), cancellable = true, remap = false)
    private void eebalance$noCrash(RemapClientRegistryS2CPacket packet, CallbackInfo ci) {
        if (eebalance$inside) return; // the real handling, called from below
        eebalance$inside = true;
        try {
            ((ClientRegistryNetworkHandler) (Object) this).onRemapClientRegistry(packet);
        } catch (RuntimeException e) {
            Minecraft mc = (Minecraft) FabricLoader.getInstance().getGameInstance();
            boolean nct = FabricLoader.getInstance().isModLoaded("notcoppertools");
            String why = nct ? "This server doesn't have It's Not Copper Tools (single player only). Options > Pack Options > Pack Mods: switch it off, restart, then join."
                    : "This server's blocks and items don't match yours. Options > Pack Options > Pack Mods: match the server's mods, restart, then join.";
            org.apache.logging.log4j.LogManager.getLogger("EE Balance").warn("Left the server: its blocks and items don't match ({})", e.toString());
            try { if (mc.world instanceof ClientWorld cw) cw.disconnect(); } catch (Throwable ignored) {}
            mc.setWorld(null);
            mc.setScreen(new DisconnectedScreen("disconnect.lost", "disconnect.genericReason", why));
        } finally {
            eebalance$inside = false;
        }
        ci.cancel();
    }
}
