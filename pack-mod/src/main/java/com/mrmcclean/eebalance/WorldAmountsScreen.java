package com.mrmcclean.eebalance;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Create New World > "World amounts...": how much of each the new world gets (WorldGenAmounts). Each button steps
 * through None, 25%, 50%, 75%, 100%, 150%, 200% and 300%. Done goes back with your world name and seed kept.
 */
public class WorldAmountsScreen extends Screen {
    private final Screen parent;
    private final float[] values;

    public WorldAmountsScreen(Screen parent) {
        this.parent = parent;
        if (WorldGenAmounts.pending == null) WorldGenAmounts.pending = WorldGenAmounts.defaults.clone();
        this.values = WorldGenAmounts.pending;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        for (int i = 0; i < 5; i++)
            this.buttons.add(new ButtonWidget(i, this.width / 2 - 155 + i % 2 * 160, this.height / 6 + 24 * (i >> 1), 150, 20, text(i)));
        this.buttons.add(new ButtonWidget(10, this.width / 2 + 5, this.height / 6 + 48, 150, 20, "Reset to 100%"));
        this.buttons.add(new ButtonWidget(200, this.width / 2 - 100, this.height / 6 + 168, "Done"));
    }

    private String text(int i) { return WorldGenAmounts.NAMES[i] + ": " + WorldGenAmounts.percent(values[i]); }

    @Override
    @SuppressWarnings("unchecked")
    protected void buttonClicked(ButtonWidget button) {
        if (button.id == 200) { this.minecraft.setScreen(parent); return; }
        if (button.id == 10) {
            java.util.Arrays.fill(values, 1f);
            for (Object o : this.buttons) { ButtonWidget b = (ButtonWidget) o; if (b.id < 5) b.text = text(b.id); }
            return;
        }
        if (button.id < 0 || button.id >= 5) return;
        float[] s = WorldGenAmounts.STEPS;
        int k = 0;
        while (k < s.length && s[k] <= values[button.id] + 1e-4f) k++;
        values[button.id] = k >= s.length ? s[0] : s[k];
        button.text = text(button.id);
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "World amounts", this.width / 2, 20, 0xFFFFFF);
        this.drawCenteredTextWithShadow(this.textRenderer, "For this new world only. Ores and other blocks include the mods' that use Beta's generator.", this.width / 2, this.height / 6 + 80, 0xA0A0A0);
        this.drawCenteredTextWithShadow(this.textRenderer, "Structures: dungeons and lakes. Mobs: how many may be around at once.", this.width / 2, this.height / 6 + 92, 0xA0A0A0);
        super.render(mouseX, mouseY, delta);
    }
}
