package com.mrmcclean.eebalance;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.util.List;

/**
 * Options > Pack Options > "Mo' Creatures...": toggle individual Mo' Creatures mobs on or off by entity
 * in singleplayer. Changes save to config/mocreatures/MocreaturesCFG.yml and take effect immediately.
 */
public class MoCreaturesMobsScreen extends Screen {
    private final Screen parent;
    private MoCreaturesMobs.Category tab = MoCreaturesMobs.Category.HOSTILE;
    private int page = 0;

    private static final int TAB_BASE = 100;
    private static final int MOB_BASE = 200;
    private static final int ALL_ON = 300, ALL_OFF = 301, PREV = 302, NEXT = 303, DONE = 400;
    private static final int PER_PAGE = 10;

    public MoCreaturesMobsScreen(Screen parent) {
        this.parent = parent;
        MoCreaturesMobs.reload();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        boolean remote = this.minecraft.world != null && this.minecraft.world.isRemote;
        MoCreaturesMobs.Category[] cats = MoCreaturesMobs.Category.values();
        int tabW = 76;
        int tabStartX = this.width / 2 - (cats.length * tabW + (cats.length - 1) * 4) / 2;
        int topY = 34;
        for (int i = 0; i < cats.length; i++) {
            String label = cats[i] == tab ? "[" + cats[i].label + "]" : cats[i].label;
            this.buttons.add(new ButtonWidget(TAB_BASE + i, tabStartX + i * (tabW + 4), topY, tabW, 20, label));
        }

        List<MoCreaturesMobs.MobEntry> list = MoCreaturesMobs.inCategory(tab);
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;

        int start = page * PER_PAGE;
        int end = Math.min(list.size(), start + PER_PAGE);
        int gridY = topY + 26;
        for (int i = start; i < end; i++) {
            int slot = i - start;
            MoCreaturesMobs.MobEntry e = list.get(i);
            int bx = this.width / 2 - 155 + (slot % 2) * 160;
            int by = gridY + (slot / 2) * 22;
            ButtonWidget bw = new ButtonWidget(MOB_BASE + i, bx, by, 150, 20, e.label + ": " + (e.enabled ? "On" : "Off"));
            bw.active = !remote;
            this.buttons.add(bw);
        }

        int ctrlY = gridY + 5 * 22 + 4;
        ButtonWidget allOn = new ButtonWidget(ALL_ON, this.width / 2 - 155, ctrlY, 72, 20, "All On");
        ButtonWidget allOff = new ButtonWidget(ALL_OFF, this.width / 2 - 77, ctrlY, 72, 20, "All Off");
        allOn.active = !remote;
        allOff.active = !remote;
        this.buttons.add(allOn);
        this.buttons.add(allOff);

        if (pages > 1) {
            ButtonWidget prev = new ButtonWidget(PREV, this.width / 2 + 5, ctrlY, 72, 20, "< Prev");
            ButtonWidget next = new ButtonWidget(NEXT, this.width / 2 + 83, ctrlY, 72, 20, "Next >");
            prev.active = page > 0;
            next.active = page < pages - 1;
            this.buttons.add(prev);
            this.buttons.add(next);
        }

        this.buttons.add(new ButtonWidget(DONE, this.width / 2 - 100, Math.min(this.height - 26, ctrlY + 26), 200, 20, "Done"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        if (button.id == DONE) { this.minecraft.setScreen(parent); return; }
        if (button.id >= TAB_BASE && button.id < TAB_BASE + 10) {
            tab = MoCreaturesMobs.Category.values()[button.id - TAB_BASE];
            page = 0;
            init();
            return;
        }
        if (button.id == PREV) { page = Math.max(0, page - 1); init(); return; }
        if (button.id == NEXT) { page++; init(); return; }
        if (button.id == ALL_ON) { MoCreaturesMobs.setCategoryEnabled(tab, true); init(); return; }
        if (button.id == ALL_OFF) { MoCreaturesMobs.setCategoryEnabled(tab, false); init(); return; }
        if (button.id >= MOB_BASE && button.id < ALL_ON) {
            List<MoCreaturesMobs.MobEntry> list = MoCreaturesMobs.inCategory(tab);
            int idx = button.id - MOB_BASE;
            if (idx >= 0 && idx < list.size()) {
                MoCreaturesMobs.MobEntry e = list.get(idx);
                MoCreaturesMobs.setEnabled(e, !e.enabled);
                button.text = e.label + ": " + (e.enabled ? "On" : "Off");
            }
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "Mo' Creatures Spawns (" + tab.label + ")", this.width / 2, 14, 0xFFFFFF);
        boolean remote = this.minecraft.world != null && this.minecraft.world.isRemote;
        String note = remote ? "Multiplayer: the server's MocreaturesCFG.yml controls mob spawns."
                : "Takes effect immediately for new spawns and saves to MocreaturesCFG.yml.";
        this.drawCenteredTextWithShadow(this.textRenderer, note, this.width / 2, this.height - 38, 0xA0A0A0);
        super.render(mouseX, mouseY, delta);
    }
}
