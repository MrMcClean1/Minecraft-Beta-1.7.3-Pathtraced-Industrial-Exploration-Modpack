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
        this.drawCenteredTextWithShadow(this.textRenderer, "Your goals", this.width / 2, 8, 0xFFFFFF);
        if (this.minecraft.world == null || this.minecraft.player == null) { super.render(mouseX, mouseY, delta); return; }
        if (!EndGame.goals) {
            this.drawCenteredTextWithShadow(this.textRenderer, "Goals are off (Options > Pack Options > End game).", this.width / 2, 40, 0xA0A0A0);
            super.render(mouseX, mouseY, delta);
            return;
        }
        Map<String, Long> mine = Goals.reached(this.minecraft.world, this.minecraft.player.name);
        // three columns, early, mid and late game, in the order to do them; hover a goal for its reward
        int cols = Goals.STAGES.length, colW = Math.min(150, (this.width - 20) / cols), x0 = this.width / 2 - colW * cols / 2;
        int top = 26, step = 10;
        Goals.Goal hover = null;
        java.util.List<Goals.Goal> next = Goals.next(mine, 1);
        for (int c = 0; c < cols; c++) {
            String st = Goals.STAGES[c];
            int have = 0, of = 0;
            for (Goals.Goal g : Goals.ALL) if (g.stage().equals(st)) { of++; if (mine.containsKey(g.id())) have++; }
            int x = x0 + c * colW, y = top;
            this.drawTextWithShadow(this.textRenderer, "\u00a7e" + st + " game \u00a77" + have + "/" + of, x, y, 0xFFFFFF);
            y += step + 3;
            for (Goals.Goal g : Goals.ALL) {
                if (!g.stage().equals(st)) continue;
                boolean done = mine.containsKey(g.id());
                boolean isNext = !next.isEmpty() && next.get(0) == g;
                String t = (done ? "\u00a7a+ " : isNext ? "\u00a7f> " : "\u00a77- ") + g.title();
                while (this.textRenderer.getWidth(t) > colW - 4 && t.length() > 6) t = t.substring(0, t.length() - 1);
                this.drawTextWithShadow(this.textRenderer, t, x, y, 0xFFFFFF);
                if (mouseX >= x && mouseX < x + colW - 4 && mouseY >= y - 1 && mouseY < y + step - 1) hover = g;
                y += step;
            }
        }
        int bottom = this.height - 44;
        String nx = next.isEmpty() ? "\u00a7aEvery goal reached!" : "\u00a77Next: \u00a7f" + next.get(0).title();
        this.drawCenteredTextWithShadow(this.textRenderer, nx, this.width / 2, bottom, 0xFFFFFF);
        super.render(mouseX, mouseY, delta);
        if (hover != null) {
            String tip = hover.title() + (EndGame.goalRewards ? "  \u00a76Reward: " + Goals.rewardText(hover) : "");
            int w = this.textRenderer.getWidth(tip), tx = Math.min(mouseX + 8, this.width - w - 4), ty = mouseY - 12;
            this.fillGradient(tx - 3, ty - 3, tx + w + 3, ty + 11, 0xF0100010, 0xF0100010);
            this.drawTextWithShadow(this.textRenderer, tip, tx, ty, 0xFFFFFF);
        }
    }
}
