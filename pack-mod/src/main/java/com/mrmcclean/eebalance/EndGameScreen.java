package com.mrmcclean.eebalance;

import com.mrmcclean.eebalance.endgame.EndGame;
import com.mrmcclean.eebalance.endgame.Goals;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.util.Map;

/**
 * Options > Pack Options > "End game...": boss trophies, goals and Twilight Forest treasure on or off (saved in
 * eebalance.properties, in effect at once), your goals, and this world's amounts. On a server its server.properties
 * decides (an op changes it and types /endgame reload): the buttons show the commands instead.
 */
public class EndGameScreen extends Screen {
    private final Screen parent;
    private static final int TROPHIES = 0, GOALS = 1, TREASURE = 2, LIST = 3, AMOUNTS = 4, REWARDS = 5, GOALSHUD = 6, BOSSBAR = 7, DEATHCHEST = 8, DONE = 200;
    private boolean showGoals;

    public EndGameScreen(Screen parent) { this.parent = parent; }

    private boolean remote() { return this.minecraft.world != null && this.minecraft.world.isRemote; }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        boolean remote = remote();
        for (int i = 0; i <= DEATHCHEST; i++) {
            ButtonWidget b = new ButtonWidget(i, this.width / 2 - 155 + i % 2 * 160, this.height / 6 + 24 * (i >> 1), 150, 20, text(i));
            if (remote && (i < LIST || i == REWARDS || i == DEATHCHEST)) b.active = false;
            if (i == AMOUNTS && this.minecraft.world == null) b.active = false;
            this.buttons.add(b);
        }
        this.buttons.add(new ButtonWidget(DONE, this.width / 2 - 100, this.height / 6 + 168, "Done"));
    }

    private static String onOff(boolean b) { return b ? "On" : "Off"; }

    private String deathChestText() {
        if (!Extras.deathChest || Extras.deathChestKeepPercent <= 0) return "Death chest: Off";
        return "Death chest: " + Extras.deathChestKeepPercent + "%";
    }

    private String text(int id) {
        return switch (id) {
            case TROPHIES -> "Boss trophies: " + onOff(EndGame.bossTrophies);
            case GOALS -> "Goals: " + onOff(EndGame.goals);
            case TREASURE -> "Twilight treasure: " + onOff(EndGame.twilightTreasure);
            case REWARDS -> "Goal rewards: " + onOff(EndGame.goalRewards);
            case GOALSHUD -> "Goal HUD line: " + onOff(EndGame.goalsHud);
            case BOSSBAR -> "Boss HP bar: " + onOff(EndGame.bossBar);
            case DEATHCHEST -> deathChestText();
            case LIST -> remote() ? "Goals (in chat)" : showGoals ? "Hide goals" : "Your goals...";
            default -> remote() ? "World amounts (in chat)" : "This world's amounts...";
        };
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        switch (button.id) {
            case DONE -> { this.minecraft.setScreen(parent); return; }
            case TROPHIES -> EndGame.bossTrophies = !EndGame.bossTrophies;
            case GOALS -> EndGame.goals = !EndGame.goals;
            case TREASURE -> EndGame.twilightTreasure = !EndGame.twilightTreasure;
            case REWARDS -> EndGame.goalRewards = !EndGame.goalRewards;
            case GOALSHUD -> EndGame.goalsHud = !EndGame.goalsHud;
            case BOSSBAR -> EndGame.bossBar = !EndGame.bossBar;
            case DEATHCHEST -> {
                if (!Extras.deathChest || Extras.deathChestKeepPercent <= 0) { Extras.deathChest = true; Extras.deathChestKeepPercent = 100; }
                else if (Extras.deathChestKeepPercent > 50) { Extras.deathChest = true; Extras.deathChestKeepPercent = 50; }
                else if (Extras.deathChestKeepPercent > 25) { Extras.deathChest = true; Extras.deathChestKeepPercent = 25; }
                else { Extras.deathChest = false; Extras.deathChestKeepPercent = 0; }
            }
            case LIST -> {
                if (remote()) { this.minecraft.player.sendChatMessage("/goals"); this.minecraft.setScreen(null); return; }
                this.minecraft.setScreen(new com.mrmcclean.eebalance.endgame.GoalsScreen(this)); return;
            }
            case AMOUNTS -> {
                if (remote()) { this.minecraft.player.sendChatMessage("/worldamounts"); this.minecraft.setScreen(null); return; }
                this.minecraft.setScreen(new WorldAmountsScreen(this, this.minecraft.world));
                return;
            }
            default -> { return; }
        }
        for (Object o : this.buttons) { ButtonWidget b = (ButtonWidget) o; if (b.id <= DEATHCHEST) b.text = text(b.id); }
        EEBalance.saveSettings();
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "End game", this.width / 2, 20, 0xFFFFFF);
        int y = this.height / 6 + 122;
        if (showGoals && this.minecraft.world != null && this.minecraft.player != null) {
            Map<String, Long> mine = Goals.reached(this.minecraft.world, this.minecraft.player.name);
            int i = 0, half = (Goals.ALL.size() + 1) / 2;
            for (Goals.Goal g : Goals.ALL) { // two columns: each goal, green when you have it
                boolean done = mine.containsKey(g.id());
                String t = g.title();
                while (this.textRenderer.getWidth(t) > 145) t = t.substring(0, t.length() - 1);
                this.drawTextWithShadow(this.textRenderer, (done ? "\u00a7a+ " : "\u00a77- ") + t, this.width / 2 - 155 + (i / half) * 160, y + (i % half) * 10, 0xFFFFFF);
                i++;
            }
        } else {
            String[] lines = remote() ? new String[]{"On a server, server.properties decides these", "(an op changes it, then types /endgame reload).", "/goals, /goals top, /endgame status, /f war, /f peace"}
                    : new String[]{"Boss trophies: the Aether's bosses drop them.",
                    "Bronze: quarry, Dark Matter. Silver: nuclear reactor,",
                    "mass fabricator. Gold: quantum suit, Dark Matter armour.",
                    "Goals: a checklist of big steps (rewards optional).",
                    "Twilight treasure: better loot in hollow hills."};
            for (String l : lines) { this.drawCenteredTextWithShadow(this.textRenderer, l, this.width / 2, y, 0xA0A0A0); y += 12; }
        }
        super.render(mouseX, mouseY, delta);
    }
}
