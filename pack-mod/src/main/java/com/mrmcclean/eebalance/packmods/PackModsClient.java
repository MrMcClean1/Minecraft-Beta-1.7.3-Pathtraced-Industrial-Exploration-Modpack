package com.mrmcclean.eebalance.packmods;

import java.util.Set;
import java.util.TreeSet;

/**
 * The server's Pack Mods choice, sent as hidden chat lines when you join ("§8§0pm begin <preset>", "§8§0pm off
 * <ids>", "§8§0pm end"; Beta has no other way to send a modded client something without a mod on both ends' network).
 * The Pack Mods screen shows it and offers to match it.
 */
public final class PackModsClient {
    private PackModsClient() {}

    public static final String MARK = "§8§0pm ";
    /** The server's switched-off mods, or null (single player, or a server without Pack Mods). */
    public static volatile Set<String> serverOff;
    public static volatile String serverPreset = "";
    private static Set<String> building;

    /** A chat line from the server: true if it was Pack Mods' (then it isn't shown). */
    public static boolean fromServer(String line) {
        if (line == null || !line.startsWith(MARK)) return false;
        String s = line.substring(MARK.length()).trim();
        if (s.startsWith("begin")) { building = new TreeSet<>(); serverPreset = s.substring(5).trim(); }
        else if (s.startsWith("off") && building != null) building.addAll(PackMods.split(s.substring(3)));
        else if (s.startsWith("end") && building != null) {
            serverOff = building;
            building = null;
            PackMods mine = PackMods.load(PackModsScreen.configFile());
            if (!matches(mine)) tell("§eThis server has these mods switched off: " + String.join(", ", serverOff)
                    + ". Options > Pack Options > Pack Mods > Match this server, then restart.");
        }
        return true;
    }

    /** Whether your choice has every mod the server switched off switched off too. */
    public static boolean matches(PackMods mine) {
        if (serverOff == null) return true;
        for (String id : serverOff) if (mine.on(id)) return false;
        return true;
    }

    /** Switches off what the server has off (the rest stays as you chose). */
    public static void match(PackMods mine) {
        if (serverOff == null) return;
        for (String id : serverOff) mine.set(id, false);
    }

    private static void tell(String msg) {
        Object g = net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
        if (g instanceof net.minecraft.client.Minecraft mc && mc.inGameHud != null) mc.inGameHud.addChatMessage(msg);
    }
}
