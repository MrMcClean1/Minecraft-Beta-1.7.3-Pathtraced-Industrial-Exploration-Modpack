package com.alexmcclellan.eebalance.server;

import com.alexmcclellan.eebalance.EEBalance;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

/**
 * The server's own settings for the anticheat and factions, read from server.properties. A group that isn't in the
 * file yet is added to the end with its defaults (everything off) and a comment, so the settings can be found.
 */
public final class ServerSettings {
    private ServerSettings() {}

    private static final Path FILE = Path.of("server.properties");
    private static Properties props = new Properties();

    public static void load() {
        Properties p = new Properties();
        try {
            if (Files.exists(FILE)) try (Reader r = Files.newBufferedReader(FILE)) { p.load(r); }
        } catch (Exception e) {
            EEBalance.LOG.warn("server.properties couldn't be read: {}", e.toString());
        }
        props = p;
    }

    /** Appends the lines (key=value, # comments) whose keys aren't in server.properties yet, after the comment. */
    public static void addDefaults(String comment, String... lines) {
        StringBuilder add = new StringBuilder();
        for (String l : lines) {
            int eq = l.indexOf('=');
            if (eq > 0 && !props.containsKey(l.substring(0, eq))) add.append(l).append('\n');
        }
        if (add.isEmpty() || !Files.exists(FILE)) return;
        try {
            Files.writeString(FILE, "\n# " + comment + "\n" + add, StandardOpenOption.APPEND);
            load();
        } catch (Exception e) {
            EEBalance.LOG.warn("Couldn't add the {} settings to server.properties: {}", comment, e.toString());
        }
    }

    public static boolean bool(String key, boolean def) {
        String v = props.getProperty(key);
        return v == null ? def : v.trim().equalsIgnoreCase("true");
    }

    public static int integer(String key, int def) {
        try { return Integer.parseInt(props.getProperty(key, "").trim()); } catch (NumberFormatException e) { return def; }
    }

    public static String string(String key, String def) {
        String v = props.getProperty(key);
        return v == null || v.isBlank() ? def : v.trim();
    }
}
