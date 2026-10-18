package com.mrmcclean.eebalance.endgame;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.util.Map;

/**
 * The goals checklist (the Goals key, K, or Pack Options > End game > Your goals): each goal, green with a tick when
 * you've reached it, and what it gives. On a server the server keeps the list: the key asks it with /goals instead.
 */
public class GoalsScreen extends Screen {
    private final Screen parent;

    public GoalsScreen(Screen parent) { this.parent = parent; }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        this.buttons.add(new ButtonWidget(0, this.width / 2 - 100, this.height - 28, "Done"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) { if (button.id == 0) this.minecraft.setScreen(parent); }

    @Override
    protected void keyPressed(char character, int key) {
        if (key == GoalsKey.KEY.code) { this.minecraft.setScreen(parent); return; }
        super.keyPressed(character, key);
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "Your goals", this.width / 2, 12, 0xFFFFFF);
        if (this.minecraft.world == null || this.minecraft.player == null) { super.render(mouseX, mouseY, delta); return; }
        if (!EndGame.goals) {
            this.drawCenteredTextWithShadow(this.textRenderer, "Goals are off (Options > Pack Options > End game).", this.width / 2, 40, 0xA0A0A0);
            super.render(mouseX, mouseY, delta);
            return;
        }
        Map<String, Long> mine = Goals.reached(this.minecraft.world, this.minecraft.player.name);
        int y = 30, done = 0;
        int step = Math.max(9, Math.min(14, (this.height - 70) / Math.max(1, Goals.ALL.size())));
        for (Goals.Goal g : Goals.ALL) {
            boolean have = mine.containsKey(g.id());
            if (have) done++;
            String left = (have ? "§a✔ " : "§7- ") + g.title();
            String right = EndGame.goalRewards ? Goals.rewardText(g) : "";
            int x0 = this.width / 2 - 170;
            this.drawTextWithShadow(this.textRenderer, left, x0, y, 0xFFFFFF);
            if (!right.isEmpty()) {
                while (this.textRenderer.getWidth(right) > 140 && right.length() > 4) right = right.substring(0, right.length() - 2);
                this.drawTextWithShadow(this.textRenderer, "§8" + right, this.width / 2 + 200 - this.textRenderer.getWidth(right) - 30, y, 0xFFFFFF);
            }
            y += step;
        }
        this.drawCenteredTextWithShadow(this.textRenderer, done + " of " + Goals.ALL.size() + " reached", this.width / 2, y + 4, 0xFFFF80);
        super.render(mouseX, mouseY, delta);
    }
}
