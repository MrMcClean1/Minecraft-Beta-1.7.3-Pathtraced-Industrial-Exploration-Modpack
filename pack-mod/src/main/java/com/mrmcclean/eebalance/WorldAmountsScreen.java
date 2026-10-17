package com.mrmcclean.eebalance;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.world.World;

/**
 * World amounts (WorldGenAmounts): from Create New World, for the world you're about to make; from Pack Options in a
 * single player world, this world's own, for chunks made from now on. Each button steps through None, 25%, 50%, 75%,
 * 100%, 150%, 200% and 300%; Preset picks normal, plenty, scarce or hardcore at once. Done goes back (with your new
 * world's name and seed kept).
 */
public class WorldAmountsScreen extends Screen {
    private final Screen parent;
    private final float[] values;
    private final World world; // null: a world not made yet

    public WorldAmountsScreen(Screen parent) {
        this.parent = parent;
        this.world = null;
        if (WorldGenAmounts.pending == null) WorldGenAmounts.pending = WorldGenAmounts.defaults.clone();
        this.values = WorldGenAmounts.pending;
    }

    /** This (single player) world's amounts. */
    public WorldAmountsScreen(Screen parent, World world) {
        this.parent = parent;
        this.world = world;
        this.values = WorldGenAmounts.of(world);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        for (int i = 0; i < 5; i++)
            this.buttons.add(new ButtonWidget(i, this.width / 2 - 155 + i % 2 * 160, this.height / 6 + 24 * (i >> 1), 150, 20, text(i)));
        this.buttons.add(new ButtonWidget(11, this.width / 2 + 5, this.height / 6 + 48, 150, 20, presetText()));
        this.buttons.add(new ButtonWidget(200, this.width / 2 - 100, this.height / 6 + 168, "Done"));
    }

    private String text(int i) { return WorldGenAmounts.NAMES[i] + ": " + WorldGenAmounts.percent(values[i]); }

    private String presetText() {
        int p = WorldGenAmounts.presetOf(values);
        return "Preset: " + (p < 0 ? "Custom" : Character.toUpperCase(WorldGenAmounts.PRESETS[p].charAt(0)) + WorldGenAmounts.PRESETS[p].substring(1));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.id == 200) { this.minecraft.setScreen(parent); return; }
        if (button.id == 11) {
            int p = (WorldGenAmounts.presetOf(values) + 1) % WorldGenAmounts.PRESETS.length;
            System.arraycopy(WorldGenAmounts.preset(WorldGenAmounts.PRESETS[p]), 0, values, 0, values.length);
        } else if (button.id >= 0 && button.id < 5) {
            float[] s = WorldGenAmounts.STEPS;
            int k = 0;
            while (k < s.length && s[k] <= values[button.id] + 1e-4f) k++;
            values[button.id] = k >= s.length ? s[0] : s[k];
        } else return;
        for (Object o : this.buttons) {
            ButtonWidget b = (ButtonWidget) o;
            if (b.id < 5) b.text = text(b.id);
            else if (b.id == 11) b.text = presetText();
        }
        if (world != null) WorldGenAmounts.save(world);
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, world == null ? "World amounts" : "This world's amounts", this.width / 2, 20, 0xFFFFFF);
        this.drawCenteredTextWithShadow(this.textRenderer, world == null ? "For this new world, the mods' generation too."
                : "For chunks made from now on.", this.width / 2, this.height / 6 + 80, 0xA0A0A0);
        this.drawCenteredTextWithShadow(this.textRenderer, "Structures: dungeons, lakes, the mods' ruins.", this.width / 2, this.height / 6 + 92, 0xA0A0A0);
        this.drawCenteredTextWithShadow(this.textRenderer, "Hardcore: half the ores and loot, more mobs.", this.width / 2, this.height / 6 + 104, 0xA0A0A0);
        super.render(mouseX, mouseY, delta);
    }
}
