package com.mrmcclean.eebalance;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Options > Pack Options > "Modded trees...": Timber for modded trees at all, then each kind on its own (keep the
 * Twilight Forest's big trees standing while rubber trees still fall, say). On a server the server decides.
 */
public class ModdedTreesScreen extends Screen {
    private final Screen parent;
    private static final int ALL = 0, DONE = 200;

    public ModdedTreesScreen(Screen parent) { this.parent = parent; }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        boolean remote = this.minecraft.world != null && this.minecraft.world.isRemote;
        int top = Math.min(this.height / 6, Math.max(24, this.height - 216));
        ButtonWidget all = new ButtonWidget(ALL, this.width / 2 - 100, top, 200, 20, text(ALL));
        all.active = !remote;
        this.buttons.add(all);
        Timber.Kind[] kinds = Timber.Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            ButtonWidget b = new ButtonWidget(1 + i, this.width / 2 - 100, top + 28 + 24 * i, 200, 20, text(1 + i));
            b.active = !remote && (Timber.modded || kinds[i] == Timber.Kind.TWILIGHT || kinds[i] == Timber.Kind.TROPICRAFT);
            this.buttons.add(b);
        }
        int doneY = Math.min(this.height - 24, top + 28 + 24 * kinds.length + 28);
        this.buttons.add(new ButtonWidget(DONE, this.width / 2 - 100, doneY, "Done"));
    }

    private static String text(int id) {
        if (id == ALL) return "Modded trees: " + (Timber.modded ? "On" : "Off");
        Timber.Kind k = Timber.Kind.values()[id - 1];
        return k.label + ": " + (k.on ? "On" : "Off");
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        if (button.id == DONE) { this.minecraft.setScreen(parent); return; }
        if (button.id == ALL) Timber.modded = !Timber.modded;
        else { Timber.Kind k = Timber.Kind.values()[button.id - 1]; k.on = !k.on; }
        Timber.changed();
        init(); // the kinds grey out with modded trees off
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "Timber: modded trees", this.width / 2, 20, 0xFFFFFF);
        int top = Math.min(this.height / 6, Math.max(24, this.height - 216));
        int noteY = top + 28 + 24 * Timber.Kind.values().length + 4;
        this.drawCenteredTextWithShadow(this.textRenderer, "Twilight Forest & Tropicraft palm trees can be switched on their own.", this.width / 2, noteY + 12, 0xA0A0A0);
        boolean remote = this.minecraft.world != null && this.minecraft.world.isRemote;
        this.drawCenteredTextWithShadow(this.textRenderer, remote ? "On a server, the server decides these." : "Off: that kind of tree comes down a log at a time.",
                this.width / 2, noteY, 0xA0A0A0);
        super.render(mouseX, mouseY, delta);
    }
}
