package com.mrmcclean.eebalance.packmods;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

/**
 * Switching the pack's mods on and off, and presets (All Mods, Adventure, Science). No Minecraft classes here: the
 * launcher's pre-launch step and the server's start script run {@link #main} before the game starts, because a mod
 * can only be switched while the game isn't running (its file is in use, and mods load once, at start).
 *
 * The list of switchable mods and the presets: packmods-catalog.txt in this jar. Your choice: config/packmods.properties
 * (preset, and the mods you changed from it). Applying renames a mod's files to .disabled and back; it only ever
 * renames back files it renamed itself (kept in the same file), so copies you disabled yourself stay as they are.
 */
public final class PackMods {
    public record Mod(String id, String name, String group, List<String> files, List<String> needs) {}
    public record Preset(String name, Set<String> groups) {}

    public static final String CUSTOM = "Custom";
    public final Map<String, Mod> mods = new LinkedHashMap<>();
    public final List<Preset> presets = new ArrayList<>();

    /** The chosen preset and the mods switched away from it (id -> on). */
    public String preset = "All Mods";
    public final Map<String, Boolean> changed = new LinkedHashMap<>();
    /** Files this renamed to .disabled (only these are ever renamed back). */
    public final Set<String> disabledByUs = new TreeSet<>();

    public static PackMods load(File config) {
        PackMods p = new PackMods();
        try (InputStream in = PackMods.class.getResourceAsStream("/packmods-catalog.txt")) {
            if (in != null) p.readCatalog(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException ignored) {}
        if (config != null && config.isFile()) {
            Properties pr = new Properties();
            try (Reader r = Files.newBufferedReader(config.toPath(), StandardCharsets.UTF_8)) { pr.load(r); } catch (IOException ignored) {}
            p.preset = pr.getProperty("preset", p.preset).trim();
            for (String id : split(pr.getProperty("on", ""))) if (p.mods.containsKey(id)) p.changed.put(id, true);
            for (String id : split(pr.getProperty("off", ""))) if (p.mods.containsKey(id)) p.changed.put(id, false);
            p.disabledByUs.addAll(split(pr.getProperty("disabledFiles", "")));
            if (p.preset(p.preset) == null && !CUSTOM.equals(p.preset)) p.preset = "All Mods";
        }
        return p;
    }

    void readCatalog(String text) {
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split("\\|", -1);
            for (int i = 0; i < f.length; i++) f[i] = f[i].trim();
            if (f[0].equals("preset") && f.length >= 3) presets.add(new Preset(f[1], new LinkedHashSet<>(split(f[2]))));
            else if (f[0].equals("mod") && f.length >= 5)
                mods.put(f[1], new Mod(f[1], f[2], f[3], split(f[4]), f.length > 5 ? split(f[5]) : List.of()));
        }
    }

    public Preset preset(String name) {
        for (Preset p : presets) if (p.name().equalsIgnoreCase(name)) return p;
        return null;
    }

    /** On in the preset alone (Custom starts from All Mods). */
    public boolean inPreset(Mod m) {
        Preset p = preset(preset);
        return p == null || p.groups().contains(m.group());
    }

    /** On or off, after your changes and what each mod needs (a mod is off when something it needs is off). */
    public boolean on(String id) { return on(id, new TreeSet<>()); }

    private boolean on(String id, Set<String> seen) {
        Mod m = mods.get(id);
        if (m == null) return true;
        if (!seen.add(id)) return true;
        boolean on = changed.getOrDefault(id, inPreset(m));
        for (String n : m.needs()) if (!on(n, seen)) return false;
        return on;
    }

    /** Switches one mod: switching it on also switches on what it needs; off, also what needs it. */
    public void set(String id, boolean on) {
        Mod m = mods.get(id);
        if (m == null) return;
        put(id, on);
        if (on) for (String n : m.needs()) if (!on(n)) set(n, true);
        if (!on) for (Mod o : mods.values()) if (o.needs().contains(id) && on(o.id())) set(o.id(), false);
    }

    private void put(String id, boolean on) {
        if (on == inPreset(mods.get(id))) changed.remove(id); else changed.put(id, on);
    }

    /** Picks a preset, forgetting the changes. */
    public void choose(String presetName) {
        Preset p = preset(presetName);
        if (p == null) return;
        preset = p.name();
        changed.clear();
    }

    /** The name to show: the preset, or Custom once something was changed from it. */
    public String shownPreset() { return changed.isEmpty() ? preset : CUSTOM + " (from " + preset + ")"; }

    public Set<String> offIds() {
        Set<String> s = new TreeSet<>();
        for (Mod m : mods.values()) if (!on(m.id())) s.add(m.id());
        return s;
    }

    public void save(File config) throws IOException {
        List<String> on = new ArrayList<>(), off = new ArrayList<>();
        for (Map.Entry<String, Boolean> e : changed.entrySet()) (e.getValue() ? on : off).add(e.getKey());
        StringBuilder b = new StringBuilder();
        b.append("# Beta PT Modpack: which of the pack's mods are on (Options > Pack Options > Pack Mods, or edit this file).\n");
        b.append("# Applied the next time the game (or server) starts. Presets: ");
        for (int i = 0; i < presets.size(); i++) b.append(i > 0 ? ", " : "").append(presets.get(i).name());
        b.append(".\n# on/off: mods switched away from the preset, by id: ");
        b.append(String.join(", ", mods.keySet())).append("\n");
        b.append("preset=").append(preset).append('\n');
        b.append("on=").append(String.join(",", on)).append('\n');
        b.append("off=").append(String.join(",", off)).append('\n');
        b.append("# files the pack switched off itself (it only switches these back on)\n");
        b.append("disabledFiles=").append(String.join(",", disabledByUs)).append('\n');
        File dir = config.getParentFile();
        if (dir != null) dir.mkdirs();
        try (Writer w = Files.newBufferedWriter(config.toPath(), StandardCharsets.UTF_8)) { w.write(b.toString()); }
    }

    /** Does the renaming in a mods folder. Returns a line per file changed. */
    public List<String> apply(File modsDir) {
        List<String> done = new ArrayList<>();
        String[] names = modsDir.list();
        if (names == null) return done;
        Arrays.sort(names);
        for (Mod m : mods.values()) {
            boolean on = on(m.id());
            boolean hasEnabled = false;
            for (String n : names) if (matches(m, n) && !n.endsWith(".disabled")) { hasEnabled = true; break; }
            for (String n : names) {
                if (!matches(m, n)) continue;
                boolean disabled = n.endsWith(".disabled");
                String base = disabled ? n.substring(0, n.length() - ".disabled".length()) : n;
                if (!on && !disabled) {
                    if (new File(modsDir, n).renameTo(new File(modsDir, n + ".disabled"))) { disabledByUs.add(base); done.add("off: " + n); }
                    else done.add("couldn't switch off " + n + " (in use?)");
                } else if (on && disabled && (disabledByUs.contains(base) || (!hasEnabled && "optional".equals(m.group())))) {
                    if (new File(modsDir, base).exists()) { disabledByUs.remove(base); continue; } // there's a working copy already
                    if (new File(modsDir, n).renameTo(new File(modsDir, base))) { disabledByUs.remove(base); hasEnabled = true; done.add("on: " + base); }
                    else done.add("couldn't switch on " + base);
                }
            }
        }
        return done;
    }

    /** Whether a file in the mods folder is one of this mod's (a .jar or .zip, on or .disabled). */
    public static boolean matches(Mod m, String file) {
        String f = file.endsWith(".disabled") ? file.substring(0, file.length() - 9) : file;
        if (!f.endsWith(".jar") && !f.endsWith(".zip")) return false;
        for (String prefix : m.files()) if (f.startsWith(prefix)) return true;
        return false;
    }

    /** Whether a mod's file is switched off by the pack (the pre-launch download skips those). */
    public boolean switchedOff(String fileName) {
        for (Mod m : mods.values()) if (!on(m.id()) && matches(m, fileName)) return true;
        return false;
    }

    static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        for (String x : s.split(",")) if (!x.isBlank()) out.add(x.trim());
        return out;
    }

    /**
     * Before the game starts: java -cp "mods/*" com.mrmcclean.eebalance.packmods.PackMods <mods folder> <config file>
     * (the launcher's pre-launch step runs it through get-classic-mods.jar; the server's start.sh directly).
     */
    public static void main(String[] args) throws IOException {
        File modsDir = new File(args.length > 0 ? args[0] : "mods");
        File config = new File(args.length > 1 ? args[1] : "config/packmods.properties");
        PackMods p = load(config);
        List<String> done = p.apply(modsDir);
        for (String d : done) System.out.println("[Pack Mods] " + d);
        System.out.println("[Pack Mods] " + p.shownPreset() + ": " + (p.mods.size() - p.offIds().size()) + " of " + p.mods.size() + " switchable mods on"
                + (p.offIds().isEmpty() ? "" : " (off: " + String.join(", ", p.offIds()) + ")"));
        p.save(config); // also writes a first file to edit, with the ids listed
    }
}
