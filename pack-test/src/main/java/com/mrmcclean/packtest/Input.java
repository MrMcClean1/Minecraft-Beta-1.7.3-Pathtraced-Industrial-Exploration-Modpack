package com.mrmcclean.packtest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.ScreenScaler;
import net.minecraft.screen.slot.Slot;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Real key presses and clicks, for mods that read the keyboard and mouse themselves (Inventory Tweaks).
 * The test writes what it needs to packtest/request.txt; a driver outside the game (pack-test/drive-input.sh, with
 * xdotool) does it and deletes the file. Without a driver the test reports the step as not run.
 */
final class Input {
    private Input() {}

    private static Path file() { return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("packtest").resolve("request.txt"); }

    static boolean pending() { return Files.exists(file()); }

    static void request(String action) {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), action + "\n");
        } catch (Exception e) {
            PackTest.fail("couldn't ask for input: " + e);
        }
    }

    static void clear() { try { Files.deleteIfExists(file()); } catch (Exception ignored) {} }

    /** Hold a key for a few ticks (xdotool key name, e.g. "z"). */
    static void key(String name) { request("key " + name); }

    /** Middle-click (button 2) over a slot of the open screen, in window pixels from its top left. */
    static void clickSlot(Minecraft mc, Slot slot, int button) {
        HandledScreen screen = (HandledScreen) mc.currentScreen;
        ScreenScaler s = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight);
        int w = intField(screen, "backgroundWidth", 176), h = intField(screen, "backgroundHeight", 166);
        int left = (s.getScaledWidth() - w) / 2, top = (s.getScaledHeight() - h) / 2;
        int px = (left + slot.x + 8) * s.scaleFactor, py = (top + slot.y + 8) * s.scaleFactor;
        request("click " + button + " " + px + " " + py);
    }

    /** Shift held down while the left button clicks a slot of the open screen (screen height h in gui pixels). */
    static void shiftClickSlot(Minecraft mc, Slot slot, int h) {
        ScreenScaler s = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight);
        int left = (s.getScaledWidth() - 176) / 2, top = (s.getScaledHeight() - h) / 2;
        request("shiftclick 1 " + (left + slot.x + 8) * s.scaleFactor + " " + (top + slot.y + 8) * s.scaleFactor);
    }

    /** A key held down while the left button clicks a slot of the open screen (screen height h in gui pixels). */
    static void keyClickSlot(Minecraft mc, String key, Slot slot, int h) {
        ScreenScaler s = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight);
        int left = (s.getScaledWidth() - 176) / 2, top = (s.getScaledHeight() - h) / 2;
        request("keyclick " + key + " 1 " + (left + slot.x + 8) * s.scaleFactor + " " + (top + slot.y + 8) * s.scaleFactor);
    }

    private static int intField(Object o, String name, int fallback) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.getInt(o); } catch (Throwable ignored) {}
        return fallback;
    }
}
