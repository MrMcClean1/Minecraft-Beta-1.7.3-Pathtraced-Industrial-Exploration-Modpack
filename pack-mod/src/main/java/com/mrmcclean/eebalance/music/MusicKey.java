package com.mrmcclean.eebalance.music;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.option.KeyBinding;
import net.modificationstation.stationapi.api.client.event.keyboard.KeyStateChangedEvent;
import net.modificationstation.stationapi.api.client.event.option.KeyBindingRegisterEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import org.lwjgl.input.Keyboard;

import java.lang.invoke.MethodHandles;

/** The Music key (J, changeable in Controls): the music player. */
public class MusicKey {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    public static final KeyBinding KEY = new KeyBinding("Music player", Keyboard.KEY_M); // M for music (J is the Horse Fuel / Dolphin Jump key)

    @EventListener
    public void register(KeyBindingRegisterEvent event) { event.keyBindings.add(KEY); }

    @EventListener
    public void pressed(KeyStateChangedEvent event) {
        if (event.environment != KeyStateChangedEvent.Environment.IN_GAME) return;
        if (!Keyboard.getEventKeyState() || Keyboard.getEventKey() != KEY.code) return;
        Minecraft mc = MusicPlayer.mc();
        if (mc == null || mc.world == null || mc.currentScreen != null) return;
        mc.setScreen(new MusicScreen(null));
    }
}
