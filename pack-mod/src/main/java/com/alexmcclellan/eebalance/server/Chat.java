package com.alexmcclellan.eebalance.server;

import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;

import java.util.logging.Logger;

/** Chat for the server features: Beta drops a client sent a chat line over 119 characters, so long ones are split. */
public final class Chat {
    private Chat() {}

    public static final Logger LOG = Logger.getLogger("Minecraft");
    private static final int MAX = 100;

    public static void send(ServerPlayerEntity p, String msg) {
        if (p == null || p.networkHandler == null) return;
        String colour = "";
        for (String line : msg.split("\n")) {
            while (!line.isEmpty()) {
                int cut = Math.min(MAX, line.length());
                if (cut < line.length()) { int sp = line.lastIndexOf(' ', cut); if (sp > 20) cut = sp; }
                if (cut > 0 && line.charAt(cut - 1) == '§') cut--; // never split a colour code
                String part = line.substring(0, cut);
                p.networkHandler.sendMessage(colour + part);
                int c = part.lastIndexOf('§');
                if (c >= 0 && c + 1 < part.length()) colour = part.substring(c, c + 2);
                line = line.substring(cut).stripLeading();
            }
        }
    }

    /** To every op online (and the server log). */
    public static void ops(MinecraftServer server, String msg) {
        LOG.info(msg.replaceAll("§.", ""));
        for (Object o : server.playerManager.players)
            if (o instanceof ServerPlayerEntity p && server.playerManager.isOperator(p.name)) send(p, msg);
    }

    public static ServerPlayerEntity online(MinecraftServer server, String name) {
        for (Object o : server.playerManager.players)
            if (o instanceof ServerPlayerEntity p && p.name.equalsIgnoreCase(name)) return p;
        return null;
    }
}
