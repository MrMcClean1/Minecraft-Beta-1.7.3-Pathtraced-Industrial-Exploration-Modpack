package com.mrmcclean.eebalance;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Per-entity spawn toggles for Mo' Creatures (stapi-mocreatures) in singleplayer and local worlds.
 * Reads and writes config/mocreatures/MocreaturesCFG.yml, updates mod_mocreatures.mocGlass in memory,
 * and blocks disabled entities immediately in World.spawnEntity without requiring a restart.
 */
public final class MoCreaturesMobs {
    private MoCreaturesMobs() {}

    public enum Category {
        HOSTILE("Hostile"),
        HUNTERS("Hunters"),
        ANIMALS("Animals"),
        WATER("Water");

        public final String label;
        Category(String label) { this.label = label; }
    }

    public static final class MobEntry {
        public final String label;
        public final String entitySimpleName;
        public final Category category;
        public final String section;
        public final String yamlKey;
        public final int defaultFreq;
        public boolean enabled;
        public int savedFreq;

        MobEntry(String label, String entitySimpleName, Category category, String section, String yamlKey, int defaultFreq) {
            this.label = label;
            this.entitySimpleName = entitySimpleName;
            this.category = category;
            this.section = section;
            this.yamlKey = yamlKey;
            this.defaultFreq = Math.max(1, defaultFreq);
            this.savedFreq = this.defaultFreq;
            this.enabled = true;
        }
    }

    public static final List<MobEntry> ALL = Collections.unmodifiableList(Arrays.asList(
            // Hostile mobs
            new MobEntry("Werewolf", "EntityWerewolf", Category.HOSTILE, "hostilemobs", "werewolffreq", 6),
            new MobEntry("Ogre", "EntityOgre", Category.HOSTILE, "hostilemobs", "ogrefreq", 6),
            new MobEntry("Fire Ogre", "EntityFireOgre", Category.HOSTILE, "hostilemobs", "fogrefreq", 2),
            new MobEntry("Cave Ogre", "EntityCaveOgre", Category.HOSTILE, "hostilemobs", "cogrefreq", 3),
            new MobEntry("Wraith", "EntityWraith", Category.HOSTILE, "hostilemobs", "wraithfreq", 5),
            new MobEntry("Flame Wraith", "EntityFlameWraith", Category.HOSTILE, "hostilemobs", "fwraithfreq", 2),
            new MobEntry("Wild Wolf", "EntityWWolf", Category.HOSTILE, "hostilemobs", "wwolffreq", 8),
            new MobEntry("Rat", "EntityRat", Category.HOSTILE, "hostilemobs", "ratfreq", 8),
            new MobEntry("Hell Rat", "EntityHellRat", Category.HOSTILE, "hostilemobs", "hellratfreq", 8),
            new MobEntry("Mummy", "EntityMummy", Category.HOSTILE, "hostilemobs", "mummyfreq", 4),
            new MobEntry("Scorpion", "EntityScorpion", Category.HOSTILE, "hostilemobs", "scorpionfreq", 4),

            // Hunter creatures
            new MobEntry("Big Cat / Lion", "EntityBigCat", Category.HUNTERS, "huntercreatures", "lionfreq", 3),
            new MobEntry("Bear", "EntityBear", Category.HUNTERS, "huntercreatures", "bearfreq", 2),
            new MobEntry("Polar Bear", "EntityPolarBear", Category.HUNTERS, "huntercreatures", "pbearfreq", 3),
            new MobEntry("Boar", "EntityBoar", Category.HUNTERS, "huntercreatures", "boarfreq", 3),
            new MobEntry("Fox", "EntityFox", Category.HUNTERS, "huntercreatures", "foxfreq", 4),
            new MobEntry("Crocodile", "EntityCrocodile", Category.HUNTERS, "huntercreatures", "crocodilefreq", 8),
            new MobEntry("Hippo", "EntityHippo", Category.HUNTERS, "huntercreatures", "hippofreq", 3),

            // Passive animals
            new MobEntry("Horse", "EntityHorse", Category.ANIMALS, "animals", "horsefreq", 5),
            new MobEntry("Bird", "EntityBird", Category.ANIMALS, "animals", "birdfreq", 5),
            new MobEntry("Bunny", "EntityBunny", Category.ANIMALS, "animals", "bunnyfreq", 5),
            new MobEntry("Duck", "EntityDuck", Category.ANIMALS, "animals", "duckfreq", 5),
            new MobEntry("Deer", "EntityDeer", Category.ANIMALS, "animals", "deerfreq", 6),
            new MobEntry("Kitty", "EntityKitty", Category.ANIMALS, "animals", "kittyfreq", 4),
            new MobEntry("Mouse", "EntityMouse", Category.ANIMALS, "animals", "micefreq", 5),
            new MobEntry("Elephant", "EntityElephant", Category.ANIMALS, "animals", "elephantfreq", 3),
            new MobEntry("Zebra", "EntityZebra", Category.ANIMALS, "animals", "zebrafreq", 5),
            new MobEntry("Giraffe", "EntityGiraffe", Category.ANIMALS, "animals", "giraffefreq", 3),
            new MobEntry("Camel", "EntityCamel", Category.ANIMALS, "animals", "camelfreq", 1),
            new MobEntry("Turtle", "EntityTurtle", Category.ANIMALS, "animals", "turtlefreq", 1),
            new MobEntry("Collie", "EntityCollie", Category.ANIMALS, "animals", "colliefreq", 1),

            // Water mobs
            new MobEntry("Shark", "EntityShark", Category.WATER, "watermobs", "sharkfreq", 2),
            new MobEntry("Dolphin", "EntityDolphin", Category.WATER, "watermobs", "dolphinfreq", 2),
            new MobEntry("Fish", "EntityFishy", Category.WATER, "watermobs", "fishfreq", 10),
            new MobEntry("Ray", "EntityRay", Category.WATER, "watermobs", "rayfreq", 1)
    ));

    private static final Map<String, MobEntry> BY_CLASS = new HashMap<>();
    private static final Map<String, MobEntry> BY_KEY = new HashMap<>();
    private static volatile boolean loaded;
    private static volatile boolean piranhaEnabled = true;
    public static volatile boolean tropicraftMobsEnabled = true;

    static {
        for (MobEntry e : ALL) {
            BY_CLASS.put("net.kozibrodka.mocreatures.entity." + e.entitySimpleName, e);
            BY_KEY.put(e.yamlKey, e);
        }
    }

    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("mocreatures") || Files.exists(configFile());
    }

    public static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("mocreatures").resolve("MocreaturesCFG.yml");
    }

    public static List<MobEntry> inCategory(Category cat) {
        ensureLoaded();
        List<MobEntry> out = new ArrayList<>();
        for (MobEntry e : ALL) if (e.category == cat) out.add(e);
        return out;
    }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        reload();
    }

    public static synchronized void reload() {
        Path f = configFile();
        if (Files.isRegularFile(f)) {
            try {
                for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                    String t = line.trim();
                    if (t.isEmpty() || t.startsWith("#")) continue;
                    int colon = t.indexOf(':');
                    if (colon <= 0) continue;
                    String key = t.substring(0, colon).trim();
                    if ("spawnpiranha".equals(key)) {
                        piranhaEnabled = t.substring(colon + 1).trim().equalsIgnoreCase("true");
                        continue;
                    }
                    MobEntry e = BY_KEY.get(key);
                    if (e == null) continue;
                    try {
                        int val = Integer.parseInt(t.substring(colon + 1).trim());
                        e.enabled = val > 0;
                        if (val > 0) e.savedFreq = val;
                    } catch (NumberFormatException ignored) {}
                }
            } catch (IOException ignored) {}
        }
        loadTropicraftSetting();
        syncLiveConfig();
    }

    private static void loadTropicraftSetting() {
        boolean isServer = FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER;
        Path propFile = isServer
                ? Path.of("server.properties")
                : FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
        Properties p = new Properties();
        try {
            if (Files.isRegularFile(propFile)) {
                try (var r = Files.newBufferedReader(propFile, StandardCharsets.UTF_8)) { p.load(r); }
            }
        } catch (IOException ignored) {}
        String val = p.getProperty(isServer ? "tropicraft-mobs" : "tropicraftMobs");
        tropicraftMobsEnabled = val == null || val.trim().equalsIgnoreCase("true");
    }

    public static synchronized void setEnabled(MobEntry e, boolean on) {
        ensureLoaded();
        e.enabled = on;
        if (on && e.savedFreq <= 0) e.savedFreq = e.defaultFreq;
        syncLiveConfig();
        saveFile();
    }

    public static synchronized void setCategoryEnabled(Category cat, boolean on) {
        ensureLoaded();
        for (MobEntry e : ALL) {
            if (e.category == cat) {
                e.enabled = on;
                if (on && e.savedFreq <= 0) e.savedFreq = e.defaultFreq;
            }
        }
        syncLiveConfig();
        saveFile();
    }

    /** Fast spawn gate called on singleplayer / server worlds so changes take effect immediately. */
    public static boolean isBlocked(Entity entity) {
        if (entity == null) return false;
        String cls = entity.getClass().getName();
        if (cls.startsWith("net.kozibrodka.mocreatures.entity.")) {
            ensureLoaded();
            if (cls.endsWith(".EntityPiranha") && !piranhaEnabled) return true;
            MobEntry e = BY_CLASS.get(cls);
            return e != null && !e.enabled;
        }
        if (cls.startsWith("net.danygames2014.tropicraft.entity.") && entity instanceof net.minecraft.entity.LivingEntity) {
            ensureLoaded();
            return !tropicraftMobsEnabled;
        }
        return false;
    }

    private static void syncLiveConfig() {
        try {
            Class<?> mod = Class.forName("net.kozibrodka.mocreatures.events.mod_mocreatures");
            Object glass = mod.getField("mocGlass").get(null);
            if (glass == null) return;
            for (MobEntry e : ALL) {
                try {
                    Object sec = glass.getClass().getField(e.section).get(glass);
                    if (sec == null) continue;
                    Field f = sec.getClass().getField(e.yamlKey);
                    f.set(sec, Integer.valueOf(e.enabled ? Math.max(1, e.savedFreq) : 0));
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private static void saveFile() {
        Path f = configFile();
        if (!Files.isRegularFile(f)) return;
        try {
            List<String> lines = Files.readAllLines(f, StandardCharsets.UTF_8);
            List<String> out = new ArrayList<>(lines.size());
            for (String line : lines) {
                String trimmed = line.trim();
                int colon = trimmed.indexOf(':');
                if (!trimmed.startsWith("#") && colon > 0) {
                    String key = trimmed.substring(0, colon).trim();
                    MobEntry e = BY_KEY.get(key);
                    if (e != null) {
                        int indentEnd = 0;
                        while (indentEnd < line.length() && line.charAt(indentEnd) == ' ') indentEnd++;
                        String indent = line.substring(0, indentEnd);
                        int freq = e.enabled ? Math.max(1, e.savedFreq) : 0;
                        out.add(indent + key + ": " + freq);
                        continue;
                    }
                }
                out.add(line);
            }
            Files.write(f, out, StandardCharsets.UTF_8);
        } catch (IOException ignored) {}
    }
}
