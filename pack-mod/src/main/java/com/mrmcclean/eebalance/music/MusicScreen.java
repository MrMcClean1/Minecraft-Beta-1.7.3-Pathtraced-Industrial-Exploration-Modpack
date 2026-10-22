package com.mrmcclean.eebalance.music;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.sound.Sound;

import java.util.List;

/** The music player screen (J): the songs, two columns per page, and play / pause / skip / stop. */
public class MusicScreen extends Screen {
    private static final int PER_PAGE = 12, PAUSE = 1000, SKIP = 1001, STOP = 1002, PREV = 1003, NEXT = 1004, BACK = 1005, DONE = 1006;
    private final Screen parent;
    private List<Sound> songs;
    private int page;

    public MusicScreen(Screen parent) { this.parent = parent; }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        songs = MusicPlayer.songs();
        int pages = Math.max(1, (songs.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        this.buttons.clear();
        int top = 36;
        for (int i = 0; i < PER_PAGE; i++) {
            int k = page * PER_PAGE + i;
            if (k >= songs.size()) break;
            String t = MusicPlayer.title(songs.get(k));
            if (t.length() > 24) t = t.substring(0, 23) + "...";
            this.buttons.add(new ButtonWidget(k, this.width / 2 - 155 + i % 2 * 160, top + i / 2 * 22, 150, 20, t));
        }
        int y = this.height - 52;
        this.buttons.add(new ButtonWidget(PAUSE, this.width / 2 - 155, y, 74, 20, MusicPlayer.paused ? "Resume" : "Pause"));
        this.buttons.add(new ButtonWidget(SKIP, this.width / 2 - 77, y, 74, 20, "Skip"));
        this.buttons.add(new ButtonWidget(STOP, this.width / 2 + 3, y, 74, 20, "Stop"));
        this.buttons.add(new ButtonWidget(BACK, this.width / 2 + 81, y, 74, 20, MusicPlayer.backToBack ? "Back to back" : "Usual gaps"));
        ButtonWidget prev = new ButtonWidget(PREV, this.width / 2 - 155, this.height - 28, 50, 20, "<");
        ButtonWidget next = new ButtonWidget(NEXT, this.width / 2 + 105, this.height - 28, 50, 20, ">");
        prev.active = page > 0;
        next.active = page < pages - 1;
        this.buttons.add(prev);
        this.buttons.add(next);
        this.buttons.add(new ButtonWidget(DONE, this.width / 2 - 100, this.height - 28, 200, 20, "Done"));
    }

    @Override
    protected void buttonClicked(ButtonWidget b) {
        if (!b.active) return;
        if (b.id < 1000 && b.id < songs.size()) MusicPlayer.play(songs.get(b.id));
        else if (b.id == PAUSE) MusicPlayer.pauseOrResume();
        else if (b.id == SKIP) MusicPlayer.skip();
        else if (b.id == STOP) MusicPlayer.stop();
        else if (b.id == BACK) MusicPlayer.backToBack = !MusicPlayer.backToBack;
        else if (b.id == PREV) page--;
        else if (b.id == NEXT) page++;
        else if (b.id == DONE) { this.minecraft.setScreen(parent); return; }
        init();
    }

    @Override
    protected void keyPressed(char character, int key) {
        if (key == MusicKey.KEY.code) { this.minecraft.setScreen(parent); return; }
        super.keyPressed(character, key);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        this.renderBackground();
        this.drawCenteredTextWithShadow(this.textRenderer, "Music", this.width / 2, 8, 0xFFFFFF);
        String now = MusicPlayer.nowPlaying == null ? (this.minecraft.options.musicVolume <= 0 ? "Music volume is off (Options)" : "Nothing playing")
                : (MusicPlayer.paused ? "Paused: " : "Playing: ") + MusicPlayer.title(MusicPlayer.nowPlaying);
        this.drawCenteredTextWithShadow(this.textRenderer, now, this.width / 2, 20, MusicPlayer.nowPlaying == null ? 0xA0A0A0 : 0x80FF80);
        int pages = Math.max(1, (songs.size() + PER_PAGE - 1) / PER_PAGE);
        this.drawCenteredTextWithShadow(this.textRenderer, "Page " + (page + 1) + " of " + pages + " (" + songs.size() + " songs)", this.width / 2, this.height - 64, 0xA0A0A0);
        super.render(mouseX, mouseY, delta);
    }
}
