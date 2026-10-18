package com.mrmcclean.eebalance;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.lwjgl.input.Mouse;

import java.io.*;
import java.util.*;

/**
 * Lets you move Inventory Tweaks' sort buttons (the ones beside chests and the inventory): hold the right mouse
 * button on one of them and drag. The whole group moves together and the spot is remembered for that kind of
 * screen (chest, iron chest, inventory...) in config/betapt-sort-buttons.properties. Right-click one with Shift
 * held to put the group back. Called every frame by HandledScreenButtonsMixin.
 */
public final class InvTweaksButtons {
    private InvTweaksButtons() {}

    private static final Map<String, int[]> offsets = new HashMap<>();
    private static boolean loaded;
    private static final Map<Screen, Map<ButtonWidget, int[]>> homes = new WeakHashMap<>();
    private static ButtonWidget grabbed;
    private static int lastX, lastY;
    private static boolean wasDown;

    private static File file() { return new File("config/betapt-sort-buttons.properties"); }

    private static void load() {
        loaded = true;
        try (InputStream in = new FileInputStream(file())) {
            Properties p = new Properties();
            p.load(in);
            for (String k : p.stringPropertyNames()) {
                String[] v = p.getProperty(k).split(",");
                offsets.put(k, new int[]{Integer.parseInt(v[0].trim()), Integer.parseInt(v[1].trim())});
            }
        } catch (Throwable ignored) {}
    }

    private static void save() {
        try {
            Properties p = new Properties();
            for (Map.Entry<String, int[]> e : offsets.entrySet()) if (e.getValue()[0] != 0 || e.getValue()[1] != 0) p.setProperty(e.getKey(), e.getValue()[0] + "," + e.getValue()[1]);
            file().getParentFile().mkdirs();
            try (OutputStream out = new FileOutputStream(file())) { p.store(out, "Inventory Tweaks sort button offsets by screen (drag with the right mouse button)"); }
        } catch (Throwable ignored) {}
    }

    private static boolean isSortButton(Object o) {
        return o.getClass().getName().startsWith("net.invtweaks.gui.") || o.getClass().getName().contains("GuiSortingButton");
    }

    public static void frame(Screen screen, List<?> buttons, int mouseX, int mouseY) {
        try {
            if (!loaded) load();
            String key = screen.getClass().getSimpleName();
            int[] off = offsets.computeIfAbsent(key, k -> new int[2]);
            Map<ButtonWidget, int[]> h = homes.computeIfAbsent(screen, s -> new IdentityHashMap<>());
            List<ButtonWidget> mine = new ArrayList<>();
            for (Object o : buttons) if (o instanceof ButtonWidget b && isSortButton(b)) {
                mine.add(b);
                h.computeIfAbsent(b, k -> new int[]{b.x - off[0], b.y - off[1]});
            }
            if (mine.isEmpty()) return;
            boolean down = Mouse.isButtonDown(1);
            if (down && !wasDown) {
                grabbed = null;
                for (ButtonWidget b : mine) if (mouseX >= b.x && mouseY >= b.y && mouseX < b.x + 12 && mouseY < b.y + 12) grabbed = b;
                if (grabbed != null && (org.lwjgl.input.Keyboard.isKeyDown(42) || org.lwjgl.input.Keyboard.isKeyDown(54))) { off[0] = 0; off[1] = 0; grabbed = null; save(); }
                lastX = mouseX;
                lastY = mouseY;
            } else if (down && grabbed != null) {
                off[0] += mouseX - lastX;
                off[1] += mouseY - lastY;
                lastX = mouseX;
                lastY = mouseY;
            } else if (!down && wasDown && grabbed != null) {
                grabbed = null;
                save();
            }
            wasDown = down;
            for (ButtonWidget b : mine) { int[] home = h.get(b); b.x = home[0] + off[0]; b.y = home[1] + off[1]; }
        } catch (Throwable t) {
            EEBalance.LOG.debug("Sort button drag skipped: {}", t.toString());
        }
    }
}
