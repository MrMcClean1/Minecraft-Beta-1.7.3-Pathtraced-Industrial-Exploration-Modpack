package com.mrmcclean.eebalance.smp;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.modificationstation.stationapi.api.event.registry.MessageListenerRegistryEvent;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.util.Identifier;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player keyboard state bridge for classic ModLoader/Forge mods (IC2 Jetpack / Quantum Suit
 * jump & boost keys, Equivalent Exchange charge/release/mode keys).
 *
 * Transcompiled server mods rewrite `org.lwjgl.input.Keyboard.isKeyDown(int)` to
 * {@link #isKeyDown(int)}. Whenever the server ticks a player, {@link #withPlayer(String, Runnable)}
 * sets the thread-local active player so {@link #isKeyDown(int)} reads that player's synced keys.
 */
public final class ClassicInputBridge {
    public static final Identifier KEY_STATE_PACKET = Identifier.of("eebalance:classic_key");

    private static final Map<String, Set<Integer>> PRESSED_BY_PLAYER = new ConcurrentHashMap<>();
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
        String name = CURRENT_PLAYER.get();
        if (name == null) return false;
        Set<Integer> keys = PRESSED_BY_PLAYER.get(name);
        return keys != null && keys.contains(lwjglKeyCode);
    }

    public static boolean isKeyDownFor(String playerName, int lwjglKeyCode) {
        if (playerName == null) return false;
        Set<Integer> keys = PRESSED_BY_PLAYER.get(playerName);
        return keys != null && keys.contains(lwjglKeyCode);
    }

    public static void clearPlayer(String playerName) {
        if (playerName != null) PRESSED_BY_PLAYER.remove(playerName);
    }

    @EventListener
    public void registerMessages(MessageListenerRegistryEvent event) {
        Registry.register(event.registry, KEY_STATE_PACKET, ClassicInputBridge::onKeyPacket);
    }

    private static void onKeyPacket(PlayerEntity player, MessagePacket pkt) {
        if (!(player instanceof ServerPlayerEntity sp) || pkt == null || pkt.ints == null || pkt.ints.length < 2) {
            return;
        }
        int keyCode = pkt.ints[0];
        boolean down = pkt.ints[1] != 0;
        Set<Integer> set = PRESSED_BY_PLAYER.computeIfAbsent(sp.name, k -> Collections.newSetFromMap(new ConcurrentHashMap<>()));
        if (down) set.add(keyCode);
        else set.remove(keyCode);
    }
}
