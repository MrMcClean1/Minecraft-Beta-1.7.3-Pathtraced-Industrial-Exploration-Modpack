package com.mrmcclean.eebalance.server;

import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ServerWorld;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Optional everyday server commands, like the Essentials plugin had, off unless server.properties says
 * essentials=true:
 *   /sethome [name], /home [name], /delhome name, /homes     your own places (essentials-max-homes each)
 *   /spawn; /setspawn (ops: also where new and dead players appear)
 *   /warp name, /warps; /setwarp name, /delwarp name (ops)
 *   /tpa player (ask to go to them), /tpahere player (ask them to come), /tpaccept, /tpdeny
 *   /back            where you were before your last teleport or death
 *   /msg player text, /r text   private messages
 *   /motd            the message of the day (essentials-motd, also shown when you join)
 * Teleports wait essentials-teleport-delay seconds and are cancelled if you move or are hurt meanwhile.
 * Homes and warps are saved in the world folder (essentials.txt).
 */
public final class Essentials {
    private Essentials() {}

    public static boolean enabled;
    private static int maxHomes, delaySeconds, tpaSeconds;
    private static String motd;
    private static MinecraftServer server;
    private static Path file;

    private static final Map<String, Map<String, Teleports.Spot>> homes = new HashMap<>(); // player -> name -> spot
    private static final Map<String, Teleports.Spot> warps = new TreeMap<>();
    private static final Map<String, String> lastMessaged = new HashMap<>();

    private record Request(String from, boolean here, long until) {}
    private static final Map<String, Request> requests = new HashMap<>(); // to whom -> request

    private record Pending(ServerPlayerEntity p, Teleports.Spot to, String what, double x, double y, double z, int health, long at) {}
    private static final List<Pending> pending = new ArrayList<>();

    public static void load(MinecraftServer s) {
        server = s;
        ServerSettings.addDefaults("Essentials-style commands (EE Balance): homes, spawn, warps, /tpa, /back, /msg",
                "essentials=false", "essentials-max-homes=3", "essentials-teleport-delay=3", "essentials-tpa-timeout=60",
                "essentials-motd=Welcome to the Beta PT server! /spawn, /sethome, /home, /tpa <player>");
        enabled = ServerSettings.bool("essentials", false);
        maxHomes = Math.max(1, ServerSettings.integer("essentials-max-homes", 3));
        delaySeconds = Math.max(0, ServerSettings.integer("essentials-teleport-delay", 3));
        tpaSeconds = Math.max(10, ServerSettings.integer("essentials-tpa-timeout", 60));
        motd = ServerSettings.string("essentials-motd", "");
        file = Path.of(ServerSettings.string("level-name", "world"), "essentials.txt");
        if (enabled) read();
        Chat.LOG.info("[EE Balance] Essentials commands " + (enabled ? "on: " + warps.size() + " warps, homes for " + homes.size() + " players"
                : "off (essentials=true in server.properties turns them on)"));
    }

    public static void onJoin(ServerPlayerEntity p) {
        if (enabled && !motd.isEmpty()) Chat.send(p, "§e" + motd);
    }

    public static void onDeath(ServerPlayerEntity p) {
        if (enabled) Teleports.back.put(p.name.toLowerCase(Locale.ROOT), Teleports.Spot.of(p));
    }

    /** The commands this handles (so others reach the server as before). */
    public static boolean handles(String cmd) {
        return enabled && switch (cmd) {
            case "sethome", "home", "delhome", "homes", "spawn", "setspawn", "warp", "warps", "setwarp", "delwarp",
                 "tpa", "tpahere", "tpaccept", "tpdeny", "back", "msg", "m", "r", "motd" -> true;
            default -> false;
        };
    }

    public static void command(ServerPlayerEntity p, String cmd, String[] a) {
        String me = p.name.toLowerCase(Locale.ROOT);
        boolean op = server.playerManager.isOperator(p.name);
        String arg = a.length > 1 ? a[1] : null;
        switch (cmd) {
            case "sethome" -> {
                String name = arg == null ? "home" : arg.toLowerCase(Locale.ROOT);
                Map<String, Teleports.Spot> mine = homes.computeIfAbsent(me, k -> new TreeMap<>());
                if (!mine.containsKey(name) && mine.size() >= maxHomes) { err(p, "You have " + maxHomes + " homes already (/delhome <name>)"); return; }
                mine.put(name, Teleports.Spot.of(p));
                ok(p, "Home " + name + " set here");
            }
            case "home" -> {
                Map<String, Teleports.Spot> mine = homes.get(me);
                String name = arg == null ? (mine != null && mine.size() == 1 ? mine.keySet().iterator().next() : "home") : arg.toLowerCase(Locale.ROOT);
                Teleports.Spot s = mine == null ? null : mine.get(name);
                if (s == null) { err(p, mine == null || mine.isEmpty() ? "No homes yet: /sethome" : "No home " + name + " (/homes)"); return; }
                teleportAfterDelay(p, s, "home " + name);
            }
            case "delhome" -> {
                Map<String, Teleports.Spot> mine = homes.get(me);
                if (arg == null || mine == null || mine.remove(arg.toLowerCase(Locale.ROOT)) == null) { err(p, "/delhome <name> (/homes lists them)"); return; }
                ok(p, "Home " + arg + " deleted");
            }
            case "homes" -> {
                Map<String, Teleports.Spot> mine = homes.get(me);
                if (mine == null || mine.isEmpty()) { Chat.send(p, "No homes yet: /sethome [name]"); return; }
                List<String> l = new ArrayList<>();
                mine.forEach((k, v) -> l.add(k + " (" + v.describe() + ")"));
                Chat.send(p, "§6Homes (" + mine.size() + "/" + maxHomes + "): §f" + String.join(", ", l));
            }
            case "spawn" -> {
                ServerWorld w = server.getWorld(0);
                Teleports.Spot s = warps.get("#spawn");
                if (s == null) {
                    int x = w.getProperties().getSpawnX(), z = w.getProperties().getSpawnZ();
                    s = new Teleports.Spot(0, x + 0.5, w.getTopSolidBlockY(x, z) + 0.01, z + 0.5, p.yaw, p.pitch);
                }
                teleportAfterDelay(p, s, "spawn");
            }
            case "setspawn" -> {
                if (!op) { err(p, "Only ops can set the spawn"); return; }
                if (p.dimensionId != 0) { err(p, "The spawn has to be in the overworld"); return; }
                ServerWorld w = server.getWorld(0);
                w.getProperties().setSpawn((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z));
                warps.put("#spawn", Teleports.Spot.of(p));
                ok(p, "Spawn set here (new players and the dead appear here too)");
            }
            case "warp" -> {
                if (arg == null) { warps(p); return; }
                Teleports.Spot s = warps.get(arg.toLowerCase(Locale.ROOT));
                if (s == null || arg.startsWith("#")) { err(p, "No warp " + arg + " (/warps)"); return; }
                teleportAfterDelay(p, s, "warp " + arg);
            }
            case "warps" -> warps(p);
            case "setwarp", "delwarp" -> {
                if (!op) { err(p, "Only ops can do that"); return; }
                if (arg == null || !arg.matches("[A-Za-z0-9_-]{1,16}")) { err(p, "/" + cmd + " <name>"); return; }
                String name = arg.toLowerCase(Locale.ROOT);
                if (cmd.equals("setwarp")) { warps.put(name, Teleports.Spot.of(p)); ok(p, "Warp " + name + " set here"); }
                else ok(p, warps.remove(name) != null ? "Warp " + name + " deleted" : "No warp " + name);
            }
            case "tpa", "tpahere" -> {
                ServerPlayerEntity t = arg == null ? null : Chat.online(server, arg);
                if (t == null || t == p) { err(p, "/" + cmd + " <player online>"); return; }
                requests.put(t.name.toLowerCase(Locale.ROOT), new Request(me, cmd.equals("tpahere"), System.currentTimeMillis() + tpaSeconds * 1000L));
                ok(p, "Asked " + t.name + (cmd.equals("tpahere") ? " to come to you" : " if you can go to them"));
                Chat.send(t, "§e" + p.name + (cmd.equals("tpahere") ? " asks you to come to them" : " wants to come to you")
                        + ": /tpaccept or /tpdeny (" + tpaSeconds + " s)");
            }
            case "tpaccept", "tpdeny" -> {
                Request r = requests.remove(me);
                ServerPlayerEntity from = r == null || r.until() < System.currentTimeMillis() ? null : Chat.online(server, r.from());
                if (from == null) { err(p, "No request waiting"); return; }
                if (cmd.equals("tpdeny")) { ok(p, "Said no to " + from.name); err(from, p.name + " said no"); return; }
                ok(from, p.name + " said yes");
                if (r.here()) teleportAfterDelay(p, Teleports.Spot.of(from), from.name);
                else teleportAfterDelay(from, Teleports.Spot.of(p), p.name);
            }
            case "back" -> {
                Teleports.Spot s = Teleports.back.get(me);
                if (s == null) { err(p, "Nowhere to go back to"); return; }
                teleportAfterDelay(p, s, "where you were");
            }
            case "msg", "m", "r" -> {
                String to = cmd.equals("r") ? lastMessaged.get(me) : arg;
                int from = cmd.equals("r") ? 1 : 2;
                ServerPlayerEntity t = to == null ? null : Chat.online(server, to);
                if (t == null || a.length <= from) { err(p, cmd.equals("r") ? "/r <message> (to whoever messaged you last)" : "/msg <player online> <message>"); return; }
                String text = String.join(" ", java.util.Arrays.copyOfRange(a, from, a.length));
                Chat.send(t, "§7[" + p.name + " -> you] §f" + text);
                Chat.send(p, "§7[you -> " + t.name + "] §f" + text);
                lastMessaged.put(t.name.toLowerCase(Locale.ROOT), me);
                lastMessaged.put(me, t.name.toLowerCase(Locale.ROOT));
            }
            case "motd" -> Chat.send(p, "§e" + (motd.isEmpty() ? "No message of the day" : motd));
            default -> {}
        }
        save();
    }

    private static void warps(ServerPlayerEntity p) {
        List<String> l = new ArrayList<>();
        for (String k : warps.keySet()) if (!k.startsWith("#")) l.add(k);
        Chat.send(p, l.isEmpty() ? "No warps yet" + (server.playerManager.isOperator(p.name) ? " (/setwarp <name>)" : "") : "§6Warps: §f" + String.join(", ", l));
    }

    /** Teleports after the delay unless the player moves or is hurt first. Also used by /f home. */
    public static void teleportAfterDelay(ServerPlayerEntity p, Teleports.Spot to, String what) {
        pending.removeIf(x -> x.p() == p);
        if (delaySeconds == 0) { go(p, to, what); return; }
        pending.add(new Pending(p, to, what, p.x, p.y, p.z, p.health, System.currentTimeMillis() + delaySeconds * 1000L));
        Chat.send(p, "§7Going to " + what + " in " + delaySeconds + " s; don't move");
    }

    private static void go(ServerPlayerEntity p, Teleports.Spot to, String what) {
        boolean done = Teleports.to(p, to);
        Chat.LOG.info("[EE Balance] teleport " + p.name + " to " + what + ": " + (done ? "done" : "failed"));
        if (done) ok(p, "Went to " + what);
        else err(p, "Couldn't get to " + what + " (" + Teleports.dimName(to.dim()) + ")");
    }

    /** Every server tick: delayed teleports. */
    public static void tick() {
        if (pending.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending t = it.next();
            ServerPlayerEntity p = t.p();
            if (p.health <= 0 || p.networkHandler == null || p.networkHandler.disconnected) { Chat.LOG.info("[EE Balance] teleport dropped: health=" + p.health + " handler=" + p.networkHandler + " disconnected=" + (p.networkHandler != null && p.networkHandler.disconnected)); it.remove(); continue; }
            // walking away cancels it; falling or bobbing in water doesn't (a player who just joined is often still landing)
            double moved = Math.abs(p.x - t.x()) + Math.abs(p.z - t.z());
            if (moved > 0.6 || p.health < t.health()) {
                it.remove();
                Chat.LOG.info("[EE Balance] teleport cancelled for " + p.name + ": moved " + moved + ", health " + p.health + " vs " + t.health());
                err(p, "Teleport cancelled: you moved or were hurt");
                continue;
            }
            if (now >= t.at()) { it.remove(); go(p, t.to(), t.what()); }
        }
    }

    private static void ok(ServerPlayerEntity p, String msg) { Chat.send(p, "§a" + msg); }
    private static void err(ServerPlayerEntity p, String msg) { Chat.send(p, "§c" + msg); }

    // ------------------------------------------------------------------ saving

    private static void read() {
        homes.clear(); warps.clear();
        try {
            if (!Files.exists(file)) return;
            for (String line : Files.readAllLines(file)) {
                String[] f = line.split("\t");
                if (f[0].equals("H") && f.length == 4) homes.computeIfAbsent(f[1], k -> new TreeMap<>()).put(f[2], Teleports.Spot.load(f[3]));
                else if (f[0].equals("W") && f.length == 3) warps.put(f[1], Teleports.Spot.load(f[2]));
            }
        } catch (Exception e) {
            Chat.LOG.warning("[EE Balance] " + file + " couldn't be read: " + e);
        }
    }

    private static void save() {
        StringBuilder b = new StringBuilder("# H player home spot / W warp spot (#spawn: the spawn); spot: dimension,x,y,z,yaw,pitch\n");
        homes.forEach((pl, m) -> m.forEach((k, v) -> b.append("H\t").append(pl).append('\t').append(k).append('\t').append(v.save()).append('\n')));
        warps.forEach((k, v) -> b.append("W\t").append(k).append('\t').append(v.save()).append('\n'));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, b);
        } catch (Exception e) {
            Chat.LOG.warning("[EE Balance] " + file + " couldn't be saved: " + e);
        }
    }
}
