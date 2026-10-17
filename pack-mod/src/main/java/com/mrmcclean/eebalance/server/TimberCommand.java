package com.mrmcclean.eebalance.server;

import com.mrmcclean.eebalance.Timber;
import net.minecraft.entity.player.ServerPlayerEntity;

import java.util.Locale;

/** /timber, /timber always, /timber sneak: a player's own Timber mode on this server (kept apart from Timber: server-only types). */
public final class TimberCommand {
    private TimberCommand() {}

    public static void command(ServerPlayerEntity player, String[] a) {
        if (a.length >= 2) {
            String arg = a[1].toLowerCase(Locale.ROOT);
            Timber.Mode m = arg.startsWith("sneak") ? Timber.Mode.SNEAKING : arg.startsWith("always") || arg.equals("all") ? Timber.Mode.ALWAYS : null;
            if (m == null) { Chat.send(player, "§eUse /timber always or /timber sneak"); return; }
            Timber.setPlayerMode(player.name, m);
        }
        Timber.Mode now = Timber.modeFor(player);
        Chat.send(player, !Timber.enabled ? "§eTimber is off on this server"
                : "§eTimber: " + (now == Timber.Mode.SNEAKING ? "only while you sneak" : "always")
                + (Timber.vanilla ? "" : " (vanilla trees off)") + (Timber.modded ? ", modded trees too" : ""));
    }
}
