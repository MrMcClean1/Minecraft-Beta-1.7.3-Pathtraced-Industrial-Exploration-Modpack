package com.mrmcclean.eebalance.packmods;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * The server's Pack Mods choice (config/packmods.properties next to the server, applied by start.sh before it starts),
 * told to each player who joins so their Pack Mods screen can match it.
 */
public final class PackModsServer {
    private PackModsServer() {}

    private static PackMods mods;

    public static void onJoin(ServerPlayerEntity p) {
        if (p == null || p.networkHandler == null) return;
        if (mods == null) mods = PackMods.load(FabricLoader.getInstance().getConfigDir().resolve("packmods.properties").toFile());
        p.networkHandler.sendMessage(PackModsClient.MARK + "begin " + mods.shownPreset());
        List<String> line = new ArrayList<>();
        int len = 0;
        for (String id : mods.offIds()) { // chat lines stay under Beta's 119 characters
            if (len + id.length() > 80) { p.networkHandler.sendMessage(PackModsClient.MARK + "off " + String.join(",", line)); line.clear(); len = 0; }
            line.add(id);
            len += id.length() + 1;
        }
        if (!line.isEmpty()) p.networkHandler.sendMessage(PackModsClient.MARK + "off " + String.join(",", line));
        p.networkHandler.sendMessage(PackModsClient.MARK + "end");
    }
}
