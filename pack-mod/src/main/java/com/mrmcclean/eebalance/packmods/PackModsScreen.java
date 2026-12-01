package com.mrmcclean.eebalance.packmods;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Options > Pack Options > Pack Mods: a preset (All Mods, Adventure, Science) and each switchable mod on or off.
 * Saved at once in config/packmods.properties; the mods switch the next time the game starts (the launcher's
 * pre-launch step renames their files). On a server, the server's own choice is shown, with a button to match it.
 */
public class PackModsScreen extends Screen {
    private static final int PRESET = 1000, PREV = 1001, NEXT = 1002, DONE = 1003, MATCH = 1004, PER_PAGE = 14;
    private final Screen parent;
    private final PackMods mods;
    private final List<PackMods.Mod> list;
    private int page;

    public PackModsScreen(Screen parent) {
        this.parent = parent;
        this.mods = PackMods.load(configFile());
        this.list = new ArrayList<>(mods.mods.values());
    }

    public static File configFile() { return FabricLoader.getInstance().getConfigDir().resolve("packmods.properties").toFile(); }
    static File modsDir() { return FabricLoader.getInstance().getGameDir().resolve("mods").toFile(); }

    /** Whether the game running now has this mod (a file of it in mods that isn't .disabled). */
    static boolean running(PackMods.Mod m) {
        String[] names = modsDir().list();
        if (names != null) for (String n : names) if (!n.endsWith(".disabled") && PackMods.matches(m, n)) return true;
        return false;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        int top = 40;
        this.buttons.add(new ButtonWidget(PRESET, this.width / 2 - 155, top, 310, 20, "Preset: " + mods.shownPreset()));
        int from = page * PER_PAGE;
        for (int k = 0; k < PER_PAGE && from + k < list.size(); k++)
            this.buttons.add(new ButtonWidget(k, this.width / 2 - 155 + k % 2 * 160, top + 26 + 22 * (k >> 1), 150, 20, text(list.get(from + k))));
        int bottom = top + 26 + 22 * (PER_PAGE / 2) + 4;
        ButtonWidget prev = new ButtonWidget(PREV, this.width / 2 - 155, bottom, 60, 20, "< Back");
        ButtonWidget next = new ButtonWidget(NEXT, this.width / 2 + 95, bottom, 60, 20, "More >");
        prev.active = page > 0;
        next.active = (page + 1) * PER_PAGE < list.size();
        this.buttons.add(prev);
        this.buttons.add(next);
        this.buttons.add(new ButtonWidget(DONE, this.width / 2 - 90, bottom, 180, 20, "Done"));
        if (PackModsClient.serverOff != null) {
            ButtonWidget match = new ButtonWidget(MATCH, this.width / 2 - 100, bottom + 24, 200, 20, "Match this server");
            match.active = !PackModsClient.matches(mods);
            this.buttons.add(match);
        }
    }

    private String text(PackMods.Mod m) {
        boolean on = mods.on(m.id());
        String s = m.name() + ": " + (on ? "On" : "Off");
        if (on != running(m)) s += " *"; // after a restart
        return s;
    }

    @Override
    protected void buttonClicked(ButtonWidget b) {
        if (!b.active) return;
        switch (b.id) {
            case DONE -> { this.minecraft.setScreen(parent); return; }
            case PREV -> page--;
            case NEXT -> page++;
            case PRESET -> {
                List<PackMods.Preset> ps = mods.presets;
                int i = 0;
                for (int k = 0; k < ps.size(); k++) if (ps.get(k).name().equals(mods.preset)) i = k;
                mods.choose(mods.changed.isEmpty() ? ps.get((i + 1) % ps.size()).name() : mods.preset); // first click after changes: back to the preset itself
            }
            case MATCH -> PackModsClient.match(mods);
            default -> {
                int idx = page * PER_PAGE + b.id;
                if (idx < list.size()) mods.set(list.get(idx).id(), !mods.on(list.get(idx).id()));
            }
        }
        try { mods.save(configFile()); } catch (Exception e) { System.err.println("[Pack Mods] couldn't save: " + e); }
        init();
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "Pack Mods", this.width / 2, 12, 0xFFFFFF);
        boolean pending = false;
        for (PackMods.Mod m : list) if (mods.on(m.id()) != running(m)) pending = true;
        this.drawCenteredTextWithShadow(this.textRenderer, pending ? "* Restart the game to switch these." : "Changes apply when the game next starts.",
                this.width / 2, 26, pending ? 0xFFFF55 : 0xA0A0A0);
        int y = 40 + 26 + 22 * (PER_PAGE / 2) + 4 + (PackModsClient.serverOff != null ? 48 : 26);
        this.drawCenteredTextWithShadow(this.textRenderer, "A mod switched off takes its blocks and items out of worlds you open.", this.width / 2, y, 0xFF8080);
        if (PackModsClient.serverOff != null)
            this.drawCenteredTextWithShadow(this.textRenderer, "This server: " + PackModsClient.serverPreset + (PackModsClient.serverOff.isEmpty() ? "" : ", off: " + String.join(", ", PackModsClient.serverOff)),
                    this.width / 2, y + 12, 0xA0A0FF);
        super.render(mouseX, mouseY, delta);
    }
}
