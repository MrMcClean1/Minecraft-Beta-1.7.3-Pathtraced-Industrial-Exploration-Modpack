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

    public static Mode mode = Mode.VERSION;
    /** What Are You Scoring's own display mode, from its settings, put back when the score is shown again. */
    private static Object scoreShown;
    private static boolean reflectInit;
    private static java.lang.reflect.Field uniTweaksUiField;
    private static java.lang.reflect.Field uniTweaksVersionTextField;
    private static java.lang.reflect.Field uniTweaksShowField;
    private static java.lang.reflect.Field waysConfigField;
    private static java.lang.reflect.Field waysRenderField;
    private static java.lang.reflect.Field waysModeField;
    private static Object waysVanilla;
    private static Object waysCombined;

    static void load() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        Properties p = new Properties();
        try { if (Files.exists(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); } } catch (Exception ignored) {}
        try { mode = Mode.valueOf(p.getProperty("hudTop", "version").trim().toUpperCase(java.util.Locale.ROOT)); } catch (Exception e) { mode = Mode.VERSION; }
    }

    static String configLines() {
        return "# Top of the screen in play: version (default), both (version and score), score or none\n"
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

    private static void initReflection() {
        if (reflectInit) return;
        reflectInit = true;
        try {
            Class<?> ut = Class.forName("net.danygames2014.unitweaks.UniTweaks");
            uniTweaksUiField = ut.getField("USER_INTERFACE_CONFIG");
            Object ui = uniTweaksUiField.get(null);
            if (ui != null) {
                uniTweaksVersionTextField = ui.getClass().getField("versionTextConfig");
                Object vt = uniTweaksVersionTextField.get(ui);
                if (vt != null) uniTweaksShowField = vt.getClass().getField("showVersionTextIngame");
            }
        } catch (ClassNotFoundException notInstalled) {
        } catch (Throwable t) { EEBalance.LOG.warn("Top of screen: UniTweaks' version text: {}", t.toString()); }
        try {
            Class<?> cfgClass = Class.forName("com.github.telvarost.whatareyouscoring.Config");
            waysConfigField = cfgClass.getField("config");
            Object cfg = waysConfigField.get(null);
            if (cfg != null) {
                waysRenderField = cfg.getClass().getField("SCORE_RENDERING_CONFIG");
                Object render = waysRenderField.get(cfg);
                if (render != null) waysModeField = render.getClass().getField("IN_GAME_SCORE_DISPLAY_MODE");
            }
            Class<?> e = Class.forName("com.github.telvarost.whatareyouscoring.ScoreDisplayEnum");
            waysVanilla = e.getField("VANILLA").get(null);
            waysCombined = e.getField("COMBINED").get(null);
        } catch (ClassNotFoundException notInstalled) {
        } catch (Throwable t) { EEBalance.LOG.warn("Top of screen: What Are You Scoring's score: {}", t.toString()); }
    }

    /** Sets the two mods' own settings to match (at the title screen, on every change, and whenever GCAPI3 syncs). */
    public static void apply() {
        enforce();
    }

    /**
     * Lightweight per-frame guard called before HUD rendering. GlassConfigAPI server config sync can overwrite
     * What Are You Scoring's in-memory display mode on server join; this re-applies the player's saved HudText.mode.
     */
    public static void enforce() {
        initReflection();
        if (uniTweaksShowField != null && uniTweaksUiField != null && uniTweaksVersionTextField != null) {
            try {
                Object ui = uniTweaksUiField.get(null);
                Object vt = ui != null ? uniTweaksVersionTextField.get(ui) : null;
                if (vt != null) {
                    Object cur = uniTweaksShowField.get(vt);
                    if (!Boolean.valueOf(mode.version).equals(cur)) {
                        uniTweaksShowField.set(vt, mode.version);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (waysModeField != null && waysConfigField != null && waysRenderField != null && waysVanilla != null) {
            try {
                Object cfg = waysConfigField.get(null);
                Object render = cfg != null ? waysRenderField.get(cfg) : null;
                if (render != null) {
                    Object now = waysModeField.get(render);
                    if (scoreShown == null) scoreShown = (now != null && now != waysVanilla) ? now : waysCombined;
                    Object desired = mode.score ? scoreShown : waysVanilla;
                    if (now != desired) {
                        waysModeField.set(render, desired);
                    }
                }
            } catch (Throwable ignored) {}
        }
    }
}
