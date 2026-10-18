package com.mrmcclean.eebalance.endgame;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.option.KeyBinding;
import net.modificationstation.stationapi.api.client.event.keyboard.KeyStateChangedEvent;
import net.modificationstation.stationapi.api.client.event.option.KeyBindingRegisterEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import org.lwjgl.input.Keyboard;

import java.lang.invoke.MethodHandles;

/** The Goals key (K, changeable in Controls): your goals list, or /goals on a server. */
public class GoalsKey {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    public static final KeyBinding KEY = new KeyBinding("Goals", Keyboard.KEY_K);

    @EventListener
    public void register(KeyBindingRegisterEvent event) { event.keyBindings.add(KEY); }

    @EventListener
    public void pressed(KeyStateChangedEvent event) {
        if (event.environment != KeyStateChangedEvent.Environment.IN_GAME) return;
        if (!Keyboard.getEventKeyState() || Keyboard.getEventKey() != KEY.code) return;
        Minecraft mc = (Minecraft) net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
        if (mc == null || mc.world == null || mc.player == null || mc.currentScreen != null) return;
        if (mc.world.isRemote) mc.player.sendChatMessage("/goals");
        else mc.setScreen(new GoalsScreen(null));
    }
}
