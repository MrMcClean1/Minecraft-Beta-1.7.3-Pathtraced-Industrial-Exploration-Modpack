package com.mrmcclean.eebalance.smp;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.client.Minecraft;
import net.modificationstation.stationapi.api.client.event.keyboard.KeyStateChangedEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.network.packet.PacketHelper;
import org.lwjgl.input.Keyboard;

import java.lang.invoke.MethodHandles;

/**
 * Client-side input synchronizer for classic mods (IC2 Jetpack/Quantum Suit, Equivalent Exchange tools).
 * Listens to StationAPI KeyStateChangedEvent and sends lightweight edge-triggered `eebalance:classic_key`
 * packets to the server whenever watched action keys change state in multiplayer.
 */
@Environment(EnvType.CLIENT)
public final class ClassicInputClient {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    // Space(57), LShift(42), LCtrl(29), M(50), V(47), R(19), C(46), G(34)
    private static boolean isWatched(int keyCode) {
        return keyCode == Keyboard.KEY_SPACE
            || keyCode == Keyboard.KEY_LSHIFT
            || keyCode == Keyboard.KEY_LCONTROL
            || keyCode == Keyboard.KEY_M
            || keyCode == Keyboard.KEY_V
            || keyCode == Keyboard.KEY_R
            || keyCode == Keyboard.KEY_C
            || keyCode == Keyboard.KEY_G;
    }

    @SuppressWarnings("deprecation")
    @EventListener
    public void onKeyState(KeyStateChangedEvent event) {
        if (event.environment != KeyStateChangedEvent.Environment.IN_GAME) return;
        int code = Keyboard.getEventKey();
        if (!isWatched(code)) return;
        Minecraft mc = (Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc == null || mc.world == null || !mc.world.isRemote || mc.player == null) return;
        boolean down = Keyboard.getEventKeyState();
        try {
            MessagePacket pkt = new MessagePacket(ClassicInputBridge.KEY_STATE_PACKET);
            pkt.ints = new int[]{ code, down ? 1 : 0 };
            PacketHelper.send(pkt);
        } catch (Throwable ignored) {}
    }
}
