package com.mrmcclean.packtest;

import com.mrmcclean.eebalance.packmods.PackMods;
import com.mrmcclean.eebalance.packmods.PackModsClient;
import com.mrmcclean.eebalance.packmods.PackModsScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/**
 * Pack Mods (EE Balance): the list and presets, what switching does to what a mod needs, the renaming in a mods
 * folder (a copy in a scratch folder, never the game's own), the screen, and the server's choice arriving by chat.
 */
final class PackModsTest {
    private PackModsTest() {}

    static void run(Minecraft mc) {
        PackMods p = PackMods.load(null);
        check(p.mods.size() >= 30 && p.presets.size() == 3, "the list has " + p.mods.size() + " switchable mods and " + p.presets.size() + " presets");

        // every listed mod is a file in this pack's mods folder (a typo there would leave a mod unswitchable)
        String[] files = FabricLoader.getInstance().getGameDir().resolve("mods").toFile().list();
        List<String> none = new ArrayList<>();
        for (PackMods.Mod m : p.mods.values()) {
            boolean found = false;
            for (String f : files) if (PackMods.matches(m, f)) found = true;
            if (!found) none.add(m.id());
        }
        check(none.isEmpty(), "every listed mod has its file in mods" + (none.isEmpty() ? "" : " (none for: " + none + ")"));

        p.choose("All Mods");
        Set<String> optOff = Set.of("hardcore", "winpriority", "releasetweaks");
        check(p.offIds().equals(optOff), "All Mods: everything on except optional mods (off: " + p.offIds() + ")");
        p.choose("Adventure");
        Set<String> adv = p.offIds();
        check(adv.contains("ic2") && adv.contains("buildcraft") && adv.contains("ee") && adv.contains("hardcore")
                        && !adv.contains("aether") && !adv.contains("tropicraft") && !adv.contains("battletower") && !adv.contains("twilightforest") && !adv.contains("ironchests"),
                "Adventure: machines off, dimensions and storage on (off: " + adv + ")");
        p.choose("Science");
        Set<String> sci = p.offIds();
        check(sci.contains("twilightforest") && sci.contains("mocreatures") && sci.contains("hardcore")
                        && !sci.contains("aether") && !sci.contains("tropicraft") && !sci.contains("battletower") && !sci.contains("ic2") && !sci.contains("buildcraft") && !sci.contains("mineshaft"),
                "Science: Aether/Tropicraft/Battle Towers + machines on, Twilight/Mo' Creatures off (off: " + sci + ")");
        p.choose("All Mods");
        p.set("aether", false);
        check(!p.on("aetherex") && p.shownPreset().startsWith("Custom"), "switching Aether off also switches Aether Expansion off (" + p.shownPreset() + ")");
        p.choose("All Mods");
        p.set("hardcore", true);
        check(p.on("hardcore") && p.shownPreset().startsWith("Custom"), "switching optional Hardcore Mode on works (" + p.shownPreset() + ")");
        p.choose("All Mods");
        p.set("buildcraft", false);
        check(!p.on("logisticspipes"), "switching BuildCraft off switches Logistics Pipes off (it needs it)");
        p.set("ic2", false);
        check(!p.on("advancedmachines") && !p.on("minefactory") && !p.on("forcefield"), "switching IndustrialCraft off switches off what needs it");

        // renaming, in a scratch folder
        try {
            File dir = Files.createTempDirectory("packmods").toFile();
            for (String n : new String[]{"IndustrialCraft²_v1.00_b173.zip", "aether-1.6.0.jar", "aether-1.5.0.jar.disabled", "Buildcraft-1.7.0.jar", "hardcore-1.0.1-babric.jar.disabled", "StationAPI-2.0.0-alpha.6.4.jar"})
                Files.writeString(new File(dir, n).toPath(), "x");
            File cfg = new File(dir, "packmods.properties");
            PackMods a = PackMods.load(cfg);
            a.choose("Adventure");
            List<String> done = a.apply(dir);
            a.save(cfg);
            note("Adventure applied: " + done);
            check(new File(dir, "IndustrialCraft²_v1.00_b173.zip.disabled").isFile() && new File(dir, "Buildcraft-1.7.0.jar.disabled").isFile()
                    && new File(dir, "aether-1.6.0.jar").isFile() && new File(dir, "hardcore-1.0.1-babric.jar.disabled").isFile()
                    && new File(dir, "StationAPI-2.0.0-alpha.6.4.jar").isFile(), "Adventure renames IndustrialCraft and BuildCraft to .disabled, leaves Aether, StationAPI, and optional Hardcore off");
            PackMods b = PackMods.load(cfg);
            check(b.preset.equals("Adventure") && b.disabledByUs.size() == 2, "the choice and the files it switched off are saved (" + b.disabledByUs + ")");
            b.choose("All Mods");
            done = b.apply(dir);
            note("All Mods applied: " + done);
            check(new File(dir, "IndustrialCraft²_v1.00_b173.zip").isFile() && new File(dir, "Buildcraft-1.7.0.jar").isFile() && b.disabledByUs.isEmpty(),
                    "All Mods switches them back on");
            check(new File(dir, "aether-1.5.0.jar.disabled").isFile() && !new File(dir, "aether-1.5.0.jar").exists(), "a copy you switched off yourself stays off");
            b.set("hardcore", true);
            b.apply(dir);
            check(new File(dir, "hardcore-1.0.1-babric.jar").isFile() && !new File(dir, "hardcore-1.0.1-babric.jar.disabled").exists(), "enabling optional Hardcore Mode activates hardcore jar");
            b.set("hardcore", false);
            b.apply(dir);
            check(new File(dir, "hardcore-1.0.1-babric.jar.disabled").isFile(), "disabling Hardcore Mode puts it back to .disabled");
            for (File f : dir.listFiles()) f.delete();
            dir.delete();
        } catch (Exception e) { check(false, "renaming test: " + e); }

        // the screen: opens from Pack Options, a click switches a mod and saves; your own file is put back after
        File cfg = PackModsScreen.configFile();
        byte[] before;
        try { before = cfg.isFile() ? Files.readAllBytes(cfg.toPath()) : null; } catch (Exception e) { before = null; }
        final byte[] keep = before;
        add(m -> {
            m.setScreen(new com.mrmcclean.eebalance.PackOptionsScreen(null));
            Object packModsButton = null;
            for (Object o : buttons(m)) if (o instanceof net.minecraft.client.gui.widget.ButtonWidget b && "Pack Mods...".equals(b.text)) packModsButton = b;
            if (!check(packModsButton != null, "Pack Options has a Pack Mods... button")) return;
            click(m, (net.minecraft.client.gui.widget.ButtonWidget) packModsButton);
            check(m.currentScreen instanceof PackModsScreen, "it opens the Pack Mods screen");
            NewMods.saveFrame(m, "packmods-screen");
        });
        add(m -> {
            if (!(m.currentScreen instanceof PackModsScreen)) return;
            net.minecraft.client.gui.widget.ButtonWidget first = null;
            for (Object o : buttons(m)) if (o instanceof net.minecraft.client.gui.widget.ButtonWidget b && b.id == 0) first = b;
            String was = first == null ? "?" : first.text;
            if (first != null) click(m, first);
            String now = "?";
            for (Object o : buttons(m)) if (o instanceof net.minecraft.client.gui.widget.ButtonWidget b && b.id == 0) now = b.text;
            PackMods saved = PackMods.load(cfg);
            check(!was.equals(now) && now.endsWith("*") && !saved.changed.isEmpty(), "a click switches a mod (\"" + was + "\" to \"" + now + "\", saved, marked for a restart)");
            NewMods.saveFrame(m, "packmods-switched");
            try { if (keep == null) Files.deleteIfExists(cfg.toPath()); else Files.write(cfg.toPath(), keep); } catch (Exception e) { note("couldn't put back packmods.properties: " + e); }
            m.setScreen(null);
        });

        // Pack Options' "Top of screen": UniTweaks' version text and What Are You Scoring's score, each on or off
        add(m -> {
            com.mrmcclean.eebalance.HudText.Mode was = com.mrmcclean.eebalance.HudText.mode;
            java.util.List<String> bad = new ArrayList<>();
            for (com.mrmcclean.eebalance.HudText.Mode mode : com.mrmcclean.eebalance.HudText.Mode.values()) {
                com.mrmcclean.eebalance.HudText.mode = mode;
                com.mrmcclean.eebalance.HudText.apply();
                try {
                    Object ui = Class.forName("net.danygames2014.unitweaks.UniTweaks").getField("USER_INTERFACE_CONFIG").get(null);
                    Object vt = ui.getClass().getField("versionTextConfig").get(ui);
                    boolean version = (Boolean) vt.getClass().getField("showVersionTextIngame").get(vt);
                    Object ways = Class.forName("com.github.telvarost.whatareyouscoring.Config").getField("config").get(null);
                    Object render = ways.getClass().getField("SCORE_RENDERING_CONFIG").get(ways);
                    boolean score = !((Enum<?>) render.getClass().getField("IN_GAME_SCORE_DISPLAY_MODE").get(render)).name().equals("VANILLA"); // its toString is "Vanilla"
                    boolean wantV = mode == com.mrmcclean.eebalance.HudText.Mode.BOTH || mode == com.mrmcclean.eebalance.HudText.Mode.VERSION;
                    boolean wantS = mode == com.mrmcclean.eebalance.HudText.Mode.BOTH || mode == com.mrmcclean.eebalance.HudText.Mode.SCORE;
                    if (version != wantV || score != wantS) bad.add(mode.label + ": version " + version + ", score " + score);
                } catch (Throwable t) { bad.add(mode.label + ": " + t); }
            }
            check(bad.isEmpty(), "Top of screen sets UniTweaks' version text and What Are You Scoring's score for all four choices" + (bad.isEmpty() ? "" : " " + bad));
            com.mrmcclean.eebalance.HudText.mode = com.mrmcclean.eebalance.HudText.Mode.NONE;
            com.mrmcclean.eebalance.HudText.apply();
            m.setScreen(null);
            final com.mrmcclean.eebalance.HudText.Mode back = was;
            add(h -> { h.setScreen(null); waitTicks(10); });
            add(h -> { NewMods.saveFrame(h, "hud-nothing"); com.mrmcclean.eebalance.HudText.mode = com.mrmcclean.eebalance.HudText.Mode.BOTH; com.mrmcclean.eebalance.HudText.apply(); waitTicks(10); });
            add(h -> { NewMods.saveFrame(h, "hud-both"); com.mrmcclean.eebalance.HudText.mode = back; com.mrmcclean.eebalance.HudText.apply(); });
        });

        // the server's choice, as it arrives in chat
        add(m -> {
            boolean hidden = PackModsClient.fromServer(PackModsClient.MARK + "begin Adventure")
                    & PackModsClient.fromServer(PackModsClient.MARK + "off buildcraft,ee,ic2")
                    & PackModsClient.fromServer(PackModsClient.MARK + "end");
            check(hidden && PackModsClient.serverOff != null && PackModsClient.serverOff.size() == 3 && "Adventure".equals(PackModsClient.serverPreset),
                    "the server's choice arrives by hidden chat lines (" + PackModsClient.serverOff + ")");
            PackMods mine = PackMods.load(null);
            boolean before2 = PackModsClient.matches(mine);
            PackModsClient.match(mine);
            check(!before2 && PackModsClient.matches(mine) && !mine.on("buildcraft") && mine.on("aether"), "Match this server switches off what the server has off, and nothing else");
            check(!PackModsClient.fromServer("<Steve> pm begin"), "ordinary chat isn't taken for it");
            PackModsClient.serverOff = null;
        });
    }

    /** The screen's buttons (found by type: the game's own names are different at run time). */
    private static List<Object> buttons(Minecraft m) {
        try {
            for (Class<?> c = m.currentScreen.getClass(); c != null; c = c.getSuperclass())
                for (var f : c.getDeclaredFields()) if (List.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    if (f.get(m.currentScreen) instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof net.minecraft.client.gui.widget.ButtonWidget) return new ArrayList<>(l);
                }
        } catch (Throwable t) { note("buttons: " + t); }
        return List.of();
    }

    /** Presses a button the way a click does (the screen's button handler). */
    private static void click(Minecraft m, net.minecraft.client.gui.widget.ButtonWidget b) {
        try {
            for (Class<?> c = m.currentScreen.getClass(); c != null; c = c.getSuperclass())
                for (var meth : c.getDeclaredMethods())
                    if (meth.getParameterCount() == 1 && meth.getParameterTypes()[0] == net.minecraft.client.gui.widget.ButtonWidget.class && meth.getReturnType() == void.class) {
                        meth.setAccessible(true);
                        meth.invoke(m.currentScreen, b);
                        return;
                    }
            note("click: no button handler");
        } catch (Throwable t) { note("click: " + t); }
    }
}
