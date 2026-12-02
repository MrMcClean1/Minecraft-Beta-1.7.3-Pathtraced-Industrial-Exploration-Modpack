package com.mrmcclean.eebalance;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * The text at the top of the screen in play (Options > Pack Options > "Top of screen"): UniTweaks' "Minecraft Beta
 * 1.7.3" in the corner and What Are You Scoring's score in the middle, both, either or neither. Each mod keeps its own
 * setting; this sets theirs (UniTweaks' Show Version Text Ingame, What Are You Scoring's In Game HUD Score Display Mode:
 * Vanilla hides the score). Your screen only: the score is still kept (on a server, by the server).
 * Saved as hudTop in config/eebalance.properties.
 */
public final class HudText {
    private HudText() {}

    public enum Mode {
        BOTH("Version and score", true, true), VERSION("Version only", true, false), SCORE("Score only", false, true), NONE("Nothing", false, false);
        public final String label;
        final boolean version, score;
        Mode(String label, boolean version, boolean score) { this.label = label; this.version = version; this.score = score; }
    }

    public static Mode mode = Mode.BOTH;
    /** What Are You Scoring's own display mode, from its settings, put back when the score is shown again. */
    private static Object scoreShown;

    static void load() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        Properties p = new Properties();
        try { if (Files.exists(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); } } catch (Exception ignored) {}
        try { mode = Mode.valueOf(p.getProperty("hudTop", "both").trim().toUpperCase(java.util.Locale.ROOT)); } catch (Exception e) { mode = Mode.BOTH; }
    }

    static String configLines() {
        return "# Top of the screen in play: both (version and score), version, score or none\n"
                + "hudTop=" + mode.name().toLowerCase(java.util.Locale.ROOT) + "\n";
    }

    public static void cycle() {
        mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
        EEBalance.saveSettings();
        apply();
    }

    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("unitweaks") || FabricLoader.getInstance().isModLoaded("whatareyouscoring");
    }

    /** Sets the two mods' own settings to match (at the title screen and on every change). */
    public static void apply() {
        try {
            Object ui = Class.forName("net.danygames2014.unitweaks.UniTweaks").getField("USER_INTERFACE_CONFIG").get(null);
            Object vt = ui.getClass().getField("versionTextConfig").get(ui);
            vt.getClass().getField("showVersionTextIngame").set(vt, mode.version);
        } catch (ClassNotFoundException notInstalled) {
        } catch (Throwable t) { EEBalance.LOG.warn("Top of screen: UniTweaks' version text: {}", t.toString()); }
        try {
            Object cfg = Class.forName("com.github.telvarost.whatareyouscoring.Config").getField("config").get(null);
            Object render = cfg.getClass().getField("SCORE_RENDERING_CONFIG").get(cfg);
            java.lang.reflect.Field f = render.getClass().getField("IN_GAME_SCORE_DISPLAY_MODE");
            Class<?> e = Class.forName("com.github.telvarost.whatareyouscoring.ScoreDisplayEnum");
            Object vanilla = e.getField("VANILLA").get(null);
            Object now = f.get(render);
            if (scoreShown == null) scoreShown = now != vanilla ? now : e.getField("COMBINED").get(null);
            f.set(render, mode.score ? scoreShown : vanilla);
        } catch (ClassNotFoundException notInstalled) {
        } catch (Throwable t) { EEBalance.LOG.warn("Top of screen: What Are You Scoring's score: {}", t.toString()); }
    }
}
