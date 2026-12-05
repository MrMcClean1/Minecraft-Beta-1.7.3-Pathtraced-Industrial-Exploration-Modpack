package com.mrmcclean.eebalance;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Options > "Pack Options...": Timber on or off, always or only while sneaking, vanilla and modded trees on
 * their own, whether it needs an axe, shift-clicking into modded chests, and how loud mobs are. Saved in config/eebalance.properties.
 * On a server, the server's settings decide (server.properties), so those buttons stay greyed out (mob volume stays yours).
 */
public class PackOptionsScreen extends Screen {
    private final Screen parent;
    private static final int TIMBER = 0, MODE = 1, VANILLA = 2, MODDED = 3, AXE = 4, SHIFT = 5, VOLUME = 6, ENDGAME = 7, CAVERNS = 8, MOCREATURES = 9, PACKMODS = 10, HUD = 11, NCT_LEAVES = 12, DONE = 200;

    public PackOptionsScreen(Screen parent) { this.parent = parent; }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        boolean remote = this.minecraft.world != null && this.minecraft.world.isRemote;
        int last = MoCreaturesMobs.installed() ? MOCREATURES : CAVERNS;
        int top = Math.min(this.height / 6, Math.max(24, this.height - 216));
        for (int i = 0; i <= last; i++) {
            ButtonWidget b = new ButtonWidget(i, this.width / 2 - 155 + i % 2 * 160, top + 24 * (i >> 1), 150, 20, text(i));
            if (remote && i != VOLUME && i != MODE && i != ENDGAME && i != MODDED) { b.active = false; } // the server decides these; your Timber mode and mob volume are yours
            this.buttons.add(b);
        }
        int slot = last + 1;
        ButtonWidget leafBtn = new ButtonWidget(NCT_LEAVES, this.width / 2 - 155 + slot % 2 * 160, top + 24 * (slot >> 1), 150, 20, text(NCT_LEAVES));
        if (remote) leafBtn.active = false;
        this.buttons.add(leafBtn);
        slot++;
        this.buttons.add(new ButtonWidget(PACKMODS, this.width / 2 - 155 + slot % 2 * 160, top + 24 * (slot >> 1), 150, 20, "Pack Mods..."));
        slot++;
        if (HudText.installed()) {
            this.buttons.add(new ButtonWidget(HUD, this.width / 2 - 155 + slot % 2 * 160, top + 24 * (slot >> 1), 150, 20, "Top of screen: " + HudText.mode.label));
            slot++;
        }
        int doneY = Math.max(top + 168, top + 24 * ((slot + 1) >> 1) + 4);
        this.buttons.add(new ButtonWidget(DONE, this.width / 2 - 100, Math.min(this.height - 26, doneY), "Done"));
    }

    private static String onOff(boolean b) { return b ? "On" : "Off"; }

    private static String text(int id) {
        return switch (id) {
            case TIMBER -> "Timber: " + onOff(Timber.enabled);
            case MODE -> "Timber: " + (Timber.mode == Timber.Mode.ALWAYS ? "Always" : "Only sneaking");
            case VANILLA -> "Vanilla trees: " + onOff(Timber.vanilla);
            case MODDED -> "Modded trees...";
            case AXE -> "Needs an axe: " + (Timber.needsAxe ? "Yes" : "No");
            case SHIFT -> "Shift-click chests: " + onOff(Timber.shiftClickChests);
            case ENDGAME -> "End game...";
            case CAVERNS -> "Large caverns: " + onOff(LargeCaverns.enabled);
            case MOCREATURES -> "Mo' Creatures...";
            case NCT_LEAVES -> "Copper leaf drops: " + onOff(Timber.nctLeafDrops);
            default -> "Mob volume: " + (Timber.mobVolume <= 0f ? "Off" : Math.round(Timber.mobVolume * 100) + "%");
        };
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        if (button.id == DONE) { this.minecraft.setScreen(parent); return; }
        if (button.id == ENDGAME) { this.minecraft.setScreen(new EndGameScreen(this)); return; }
        if (button.id == MODDED) { this.minecraft.setScreen(new ModdedTreesScreen(this)); return; }
        if (button.id == MOCREATURES) { this.minecraft.setScreen(new MoCreaturesMobsScreen(this)); return; }
        if (button.id == HUD) { HudText.cycle(); button.text = "Top of screen: " + HudText.mode.label; return; }
        if (button.id == PACKMODS) { this.minecraft.setScreen(new com.mrmcclean.eebalance.packmods.PackModsScreen(this)); return; }
        switch (button.id) {
            case TIMBER -> Timber.enabled = !Timber.enabled;
            case MODE -> Timber.mode = Timber.mode == Timber.Mode.ALWAYS ? Timber.Mode.SNEAKING : Timber.Mode.ALWAYS;
            case VANILLA -> Timber.vanilla = !Timber.vanilla;
            case MODDED -> Timber.modded = !Timber.modded;
            case AXE -> Timber.needsAxe = !Timber.needsAxe;
            case SHIFT -> Timber.shiftClickChests = !Timber.shiftClickChests;
            case NCT_LEAVES -> Timber.nctLeafDrops = !Timber.nctLeafDrops;
            case VOLUME -> Timber.mobVolume = Timber.mobVolume <= 0f ? 1f : Math.max(0f, Math.round(Timber.mobVolume * 4 - 1) / 4f); // 100, 75, 50, 25, off
            case CAVERNS -> { LargeCaverns.enabled = !LargeCaverns.enabled; button.text = text(button.id); LargeCaverns.changed(); return; }
            default -> { return; }
        }
        button.text = text(button.id);
        Timber.changed();
        // on a server, your Timber mode is kept by the server (its /timber command)
        if (button.id == MODE && this.minecraft.world != null && this.minecraft.world.isRemote && this.minecraft.player != null)
            this.minecraft.player.sendChatMessage("/timber " + (Timber.mode == Timber.Mode.SNEAKING ? "sneak" : "always"));
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "Pack Options", this.width / 2, 20, 0xFFFFFF);
        boolean remote = this.minecraft.world != null && this.minecraft.world.isRemote;
        String note = remote ? "On a server, the server decides most of these."
                : "Large caverns applies to newly generated chunks.";
        this.drawCenteredTextWithShadow(this.textRenderer, note, this.width / 2, this.height / 6 + 150, 0xA0A0A0);
        super.render(mouseX, mouseY, delta);
    }
}
