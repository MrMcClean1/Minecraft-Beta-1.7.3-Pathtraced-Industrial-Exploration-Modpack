package com.mrmcclean.eebalance.smp;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.entity.player.PlayerEntity;
import net.modificationstation.stationapi.api.event.registry.MessageListenerRegistryEvent;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.util.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player keyboard state bridge for classic ModLoader/Forge mods (IC2 Jetpack / Quantum Suit
 * jump & boost keys, Equivalent Exchange charge/release/mode keys).
 *
 * Uses a single primitive 64-bit bitmask per player for LWJGL keycodes 0..63 (covering Space,
 * LShift, LCtrl, M, V, R, C, G), giving single-cycle zero-boxing key checks.
 */
public final class ClassicInputBridge {
    public static final Identifier KEY_STATE_PACKET = Identifier.of("eebalance:classic_key");

    private static final Map<String, Long> MASK_BY_PLAYER = new ConcurrentHashMap<>();
    private static final ThreadLocal<String> CURRENT_PLAYER = new ThreadLocal<>();

    public static void setCurrentPlayer(String playerName) {
        if (playerName == null) CURRENT_PLAYER.remove();
        else CURRENT_PLAYER.set(playerName);
    }

    public static void withPlayer(String playerName, Runnable action) {
        String prev = CURRENT_PLAYER.get();
        try {
            setCurrentPlayer(playerName);
            action.run();
        } finally {
            setCurrentPlayer(prev);
        }
    }

    /** Called by transcompiled server mods in place of org.lwjgl.input.Keyboard.isKeyDown(int). */
    public static boolean isKeyDown(int lwjglKeyCode) {
        if (lwjglKeyCode < 0 || lwjglKeyCode >= 64) return false;
        String name = CURRENT_PLAYER.get();
        if (name == null) return false;
        Long mask = MASK_BY_PLAYER.get(name);
        return mask != null && (mask & (1L << lwjglKeyCode)) != 0L;
    }

    public static boolean isKeyDownFor(String playerName, int lwjglKeyCode) {
        if (playerName == null || lwjglKeyCode < 0 || lwjglKeyCode >= 64) return false;
        Long mask = MASK_BY_PLAYER.get(playerName);
        return mask != null && (mask & (1L << lwjglKeyCode)) != 0L;
    }

    public static void clearPlayer(String playerName) {
        if (playerName != null) MASK_BY_PLAYER.remove(playerName);
    }

    @EventListener
    public void registerMessages(MessageListenerRegistryEvent event) {
        Registry.register(event.registry, KEY_STATE_PACKET, ClassicInputBridge::onKeyPacket);
    }

    private static void onKeyPacket(PlayerEntity player, MessagePacket pkt) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) return;
        if (player == null || player.name == null || pkt == null || pkt.ints == null || pkt.ints.length < 2) {
            return;
        }
        int keyCode = pkt.ints[0];
        if (keyCode < 0 || keyCode >= 64) return;
        long bit = 1L << keyCode;
        boolean down = pkt.ints[1] != 0;
        MASK_BY_PLAYER.compute(player.name, (k, prev) -> {
            long m = prev == null ? 0L : prev;
            return down ? (m | bit) : (m & ~bit);
        });
    }
}
