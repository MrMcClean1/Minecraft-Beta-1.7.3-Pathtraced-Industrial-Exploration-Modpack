package com.mrmcclean.eebalance.server;

import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Optional factions for the pack's server, off unless server.properties says factions=true.
 *
 * Players make a faction, invite others and claim land a chunk (16 x 16 blocks, top to bottom) at a time. In a
 * faction's land, only its members can break, place or use blocks (doors, chests, levers, buckets...), and
 * explosions don't break blocks there. Members of a faction can't hurt each other, nor can allies; anyone else can
 * fight anywhere except in safe zones, which ops claim (spawn, say). Each member adds factions-claims-per-member
 * chunks the faction may claim.
 *
 * /f help lists the commands. Saved in the world folder (factions.txt).
 */
public final class Factions {
    private Factions() {}

    public static boolean enabled;
    private static boolean friendlyFire, protectUse, protectExplosions, homes;
    private static int claimsPerMember;
    private static MinecraftServer server;
    private static Path file;

    private static final String SAFEZONE = "#safezone";

    static final class Faction {
        String name, leader;
        final Set<String> officers = new LinkedHashSet<>(), members = new LinkedHashSet<>(), invites = new HashSet<>(), allies = new HashSet<>(), wars = new HashSet<>();
        Teleports.Spot home;
        String key() { return name.toLowerCase(Locale.ROOT); }
        String rank(String player) { return player.equals(leader) ? "leader" : officers.contains(player) ? "officer" : "member"; }
        boolean manages(String player) { return player.equals(leader) || officers.contains(player); }
    }

    private static final Map<String, Faction> factions = new HashMap<>(); // by lower-case name
    private static final Map<String, String> claims = new HashMap<>();   // "dim:cx:cz" -> faction key or SAFEZONE
    private static final Map<String, String> lastLand = new HashMap<>(); // player -> owner of the chunk they were in
    private static final Set<String> bypass = new HashSet<>();           // ops building anywhere

    public static void load(MinecraftServer s) {
        server = s;
        ServerSettings.addDefaults("Factions (EE Balance): land claims, building protection, PvP rules; /f help in game",
                "factions=false", "factions-claims-per-member=8", "factions-friendly-fire=false",
                "factions-protect-use=true", "factions-protect-from-explosions=true", "factions-homes=true");
        enabled = ServerSettings.bool("factions", false);
        claimsPerMember = Math.max(1, ServerSettings.integer("factions-claims-per-member", 8));
        friendlyFire = ServerSettings.bool("factions-friendly-fire", false);
        protectUse = ServerSettings.bool("factions-protect-use", true);
        protectExplosions = ServerSettings.bool("factions-protect-from-explosions", true);
        homes = ServerSettings.bool("factions-homes", true);
        file = Path.of(ServerSettings.string("level-name", "world"), "factions.txt");
        if (enabled) read();
        Chat.LOG.info("[EE Balance] Factions " + (enabled ? "on: " + factions.size() + " factions, " + claims.size() + " chunks claimed"
                : "off (factions=true in server.properties turns it on)"));
    }

    // ------------------------------------------------------------------ rules

    private static String chunk(int dim, int x, int z) { return dim + ":" + (x >> 4) + ":" + (z >> 4); }
    private static String owner(int dim, int x, int z) { return claims.get(chunk(dim, x, z)); }

    private static Faction factionOf(String player) {
        for (Faction f : factions.values()) if (f.members.contains(player)) return f;
        return null;
    }

    private static String id(ServerPlayerEntity p) { return p.name.toLowerCase(Locale.ROOT); }

    /** Whether the player may break, place or (when use is protected) use the block at x, z. */
    public static boolean mayBuild(ServerPlayerEntity p, int x, int z, boolean use) {
        if (!enabled || (use && !protectUse)) return true;
        String o = owner(p.dimensionId, x, z);
        if (o == null) return true;
        boolean op = server.playerManager.isOperator(p.name);
        if (op && bypass.contains(id(p))) return true;
        if (o.equals(SAFEZONE)) return use; // doors and buttons at spawn work for everyone; building is for ops on /f bypass
        Faction f = factions.get(o);
        if (f == null || f.members.contains(id(p))) return true;
        // End game, faction wars: a faction at war with yours is fair game (either side declaring is enough)
        Faction mine = factionOf(id(p));
        return com.mrmcclean.eebalance.endgame.EndGame.factionWars && mine != null && atWar(mine, f);
    }

    private static boolean atWar(Faction a, Faction b) { return a != b && (a.wars.contains(b.key()) || b.wars.contains(a.key())); }

    /** Whether a player may hurt another (both players). */
    public static boolean mayHurt(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        if (!enabled || attacker == victim) return true;
        if (SAFEZONE.equals(owner(victim.dimensionId, (int) Math.floor(victim.x), (int) Math.floor(victim.z)))
                || SAFEZONE.equals(owner(attacker.dimensionId, (int) Math.floor(attacker.x), (int) Math.floor(attacker.z)))) return false;
        Faction a = factionOf(id(attacker)), v = factionOf(id(victim));
        if (a == null || v == null) return true;
        if (a == v) return friendlyFire;
        return !(a.allies.contains(v.key()) && v.allies.contains(a.key()));
    }

    /** Whether an explosion may break the block at x, z. */
    public static boolean explosionMayBreak(int dim, int x, int z) {
        return !enabled || !protectExplosions || owner(dim, x, z) == null;
    }

    /** "~ Faction" when walking into someone's land, "~ Wilderness" walking out. */
    public static void onMove(ServerPlayerEntity p) {
        if (!enabled) return;
        String o = owner(p.dimensionId, (int) Math.floor(p.x), (int) Math.floor(p.z));
        String was = lastLand.put(id(p), o == null ? "" : o);
        if (was == null || was.equals(o == null ? "" : o)) return;
        Chat.send(p, o == null ? "§2~ Wilderness" : o.equals(SAFEZONE) ? "§6~ Safe zone (no fighting)" : "§e~ " + nameOf(o) + relation(p, o));
    }

    private static String nameOf(String key) { Faction f = factions.get(key); return f == null ? key : f.name; }

    private static String relation(ServerPlayerEntity p, String key) {
        Faction mine = factionOf(id(p)), f = factions.get(key);
        if (mine == null || f == null) return "";
        if (mine == f) return " (yours)";
        if (com.mrmcclean.eebalance.endgame.EndGame.factionWars && atWar(mine, f)) return " \u00a7c(at war: you can build and break here)";
        return mine.allies.contains(f.key()) && f.allies.contains(mine.key()) ? " (ally)" : "";
    }

    // ------------------------------------------------------------------ commands

    public static void command(ServerPlayerEntity p, String[] a) {
        String me = id(p);
        boolean op = server.playerManager.isOperator(p.name);
        String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "help";
        String arg = a.length > 2 ? a[2] : null;
        Faction mine = factionOf(me);
        switch (sub) {
            case "create" -> {
                if (mine != null) { err(p, "You're in " + mine.name + " already (/f leave first)"); return; }
                if (arg == null || !arg.matches("[A-Za-z0-9_]{2,16}")) { err(p, "/f create <name>: 2 to 16 letters, digits or _"); return; }
                if (factions.containsKey(arg.toLowerCase(Locale.ROOT))) { err(p, "There's a faction called " + arg + " already"); return; }
                Faction f = new Faction();
                f.name = arg; f.leader = me; f.members.add(me);
                factions.put(f.key(), f);
                ok(p, "Made the faction " + f.name + ". /f claim claims the chunk you stand in, /f invite <player> adds people");
            }
            case "invite", "uninvite" -> {
                if (!manager(p, mine) || arg == null) { if (arg == null) err(p, "/f " + sub + " <player>"); return; }
                String who = arg.toLowerCase(Locale.ROOT);
                if (sub.equals("invite")) {
                    mine.invites.add(who);
                    ok(p, "Invited " + arg + " to " + mine.name);
                    ServerPlayerEntity t = Chat.online(server, who);
                    if (t != null) Chat.send(t, "§e" + p.name + " invited you to the faction " + mine.name + ": /f join " + mine.name);
                } else { mine.invites.remove(who); ok(p, arg + " is no longer invited"); }
            }
            case "join" -> {
                if (mine != null) { err(p, "You're in " + mine.name + " already"); return; }
                Faction f = arg == null ? null : factions.get(arg.toLowerCase(Locale.ROOT));
                if (f == null) { err(p, "/f join <faction>"); return; }
                if (!f.invites.remove(me) && !op) { err(p, f.name + " hasn't invited you"); return; }
                f.members.add(me);
                tell(f, "§a" + p.name + " joined " + f.name);
            }
            case "leave" -> {
                if (mine == null) { err(p, "You're not in a faction"); return; }
                if (mine.leader.equals(me) && mine.members.size() > 1) { err(p, "Make someone else leader first (/f leader <player>), or /f disband"); return; }
                if (mine.members.size() == 1) { disband(mine); ok(p, "You left; " + mine.name + " is gone and its land free"); return; }
                mine.members.remove(me); mine.officers.remove(me);
                tell(mine, "§e" + p.name + " left " + mine.name); ok(p, "You left " + mine.name);
            }
            case "disband" -> {
                Faction f = op && arg != null ? factions.get(arg.toLowerCase(Locale.ROOT)) : mine;
                if (f == null || !(op || f.leader.equals(me))) { err(p, "Only the leader can disband a faction"); return; }
                tell(f, "§c" + f.name + " was disbanded");
                disband(f);
                if (!f.members.contains(me)) ok(p, "Disbanded " + f.name);
            }
            case "kick" -> {
                if (!manager(p, mine) || arg == null) { if (arg == null) err(p, "/f kick <player>"); return; }
                String who = arg.toLowerCase(Locale.ROOT);
                if (!mine.members.contains(who) || who.equals(mine.leader) || (mine.officers.contains(who) && !mine.leader.equals(me))) { err(p, "You can't kick " + arg); return; }
                mine.members.remove(who); mine.officers.remove(who);
                tell(mine, "§e" + arg + " was kicked from " + mine.name);
                ServerPlayerEntity t = Chat.online(server, who);
                if (t != null) Chat.send(t, "§cYou were kicked from " + mine.name);
            }
            case "promote", "demote", "leader" -> {
                if (mine == null || !mine.leader.equals(me)) { err(p, "Only the leader can do that"); return; }
                String who = arg == null ? null : arg.toLowerCase(Locale.ROOT);
                if (who == null || !mine.members.contains(who) || who.equals(me)) { err(p, "/f " + sub + " <member>"); return; }
                if (sub.equals("promote")) mine.officers.add(who);
                else if (sub.equals("demote")) mine.officers.remove(who);
                else { mine.officers.remove(who); mine.officers.add(me); mine.leader = who; }
                tell(mine, "§e" + arg + " is now " + mine.rank(who) + " of " + mine.name);
            }
            case "claim", "unclaim" -> {
                int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
                String c = chunk(p.dimensionId, x, z), o = claims.get(c);
                if (sub.equals("claim")) {
                    if (!manager(p, mine)) return;
                    if (o != null) { err(p, "This chunk is " + (o.equals(mine.key()) ? "yours already" : "claimed by " + (o.equals(SAFEZONE) ? "the safe zone" : nameOf(o)))); return; }
                    int have = count(mine.key()), max = claimsPerMember * mine.members.size();
                    if (have >= max) { err(p, mine.name + " has all the land it can hold (" + max + " chunks: " + claimsPerMember + " a member)"); return; }
                    claims.put(c, mine.key());
                    lastLand.remove(me);
                    ok(p, "Claimed this chunk for " + mine.name + " (" + (have + 1) + " of " + max + ")");
                } else {
                    if (o == null) { err(p, "This chunk isn't claimed"); return; }
                    if (!(op || mine != null && o.equals(mine.key()) && mine.manages(me))) { err(p, "That isn't your land to give up"); return; }
                    claims.remove(c);
                    lastLand.remove(me);
                    ok(p, "This chunk is free land again");
                }
            }
            case "unclaimall" -> {
                if (!manager(p, mine)) return;
                int n = count(mine.key());
                claims.values().removeIf(mine.key()::equals);
                ok(p, "Gave up all " + n + " chunks of " + mine.name);
            }
            case "safezone" -> {
                if (!op) { err(p, "Only ops can make safe zones"); return; }
                String c = chunk(p.dimensionId, (int) Math.floor(p.x), (int) Math.floor(p.z));
                if (SAFEZONE.equals(claims.get(c))) { claims.remove(c); ok(p, "This chunk is no longer a safe zone"); }
                else { claims.put(c, SAFEZONE); ok(p, "This chunk is a safe zone: no fighting, and only ops (with /f bypass) build here"); }
                lastLand.remove(me);
            }
            case "bypass" -> {
                if (!op) { err(p, "Only ops can do that"); return; }
                if (!bypass.remove(me)) bypass.add(me);
                ok(p, "Build anywhere: " + (bypass.contains(me) ? "on" : "off"));
            }
            case "ally", "neutral" -> {
                if (!manager(p, mine)) return;
                Faction other = arg == null ? null : factions.get(arg.toLowerCase(Locale.ROOT));
                if (other == null || other == mine) { err(p, "/f " + sub + " <faction>"); return; }
                if (sub.equals("ally")) {
                    mine.allies.add(other.key());
                    boolean both = other.allies.contains(mine.key());
                    ok(p, both ? mine.name + " and " + other.name + " are allies" : "Asked " + other.name + " to be allies (they /f ally " + mine.name + ")");
                    tell(other, "§e" + mine.name + (both ? " and " + other.name + " are allies now" : " wants to be allies: /f ally " + mine.name));
                } else {
                    mine.allies.remove(other.key());
                    ok(p, mine.name + " and " + other.name + " are no longer allies");
                    tell(other, "§e" + mine.name + " ended the alliance");
                }
            }
            case "war", "peace" -> {
                if (!com.mrmcclean.eebalance.endgame.EndGame.factionWars) { err(p, "Faction wars are off on this server (faction-wars in server.properties)"); return; }
                if (!manager(p, mine)) return;
                Faction other = arg == null ? null : factions.get(arg.toLowerCase(Locale.ROOT));
                if (other == null || other == mine) { err(p, "/f " + sub + " <faction>"); return; }
                if (sub.equals("war")) {
                    mine.wars.add(other.key()); mine.allies.remove(other.key()); other.allies.remove(mine.key());
                    ok(p, mine.name + " is at war with " + other.name + ": each can build and break in the other's land");
                    tell(other, "\u00a7c" + mine.name + " declared war on you: they can build and break in your land, and you in theirs (/f peace " + mine.name + " ends your side)");
                } else {
                    mine.wars.remove(other.key());
                    boolean still = other.wars.contains(mine.key());
                    ok(p, still ? "You offered peace; " + other.name + " is still at war with you (they /f peace " + mine.name + ")" : mine.name + " and " + other.name + " are at peace");
                    tell(other, "\u00a7e" + mine.name + (still ? " offers peace: /f peace " + mine.name : " made peace with you"));
                }
            }
            case "sethome" -> {
                if (!homes) { err(p, "Faction homes are off on this server"); return; }
                if (!manager(p, mine)) return;
                String o = owner(p.dimensionId, (int) Math.floor(p.x), (int) Math.floor(p.z));
                if (!mine.key().equals(o)) { err(p, "Set the home inside your faction's land"); return; }
                mine.home = Teleports.Spot.of(p);
                tell(mine, "§a" + p.name + " set " + mine.name + "'s home");
            }
            case "home" -> {
                if (!homes) { err(p, "Faction homes are off on this server"); return; }
                if (mine == null || mine.home == null) { err(p, mine == null ? "You're not in a faction" : mine.name + " has no home yet (/f sethome)"); return; }
                Essentials.teleportAfterDelay(p, mine.home, mine.name + "'s home");
            }
            case "info", "show" -> {
                Faction f = arg != null ? factions.get(arg.toLowerCase(Locale.ROOT)) : mine;
                if (f == null) { err(p, arg != null ? "No faction called " + arg : "You're not in a faction (/f list, /f info <faction>)"); return; }
                Chat.send(p, "§6" + f.name + "§f: leader " + f.leader + ", " + f.members.size() + " member(s), land "
                        + count(f.key()) + "/" + claimsPerMember * f.members.size() + " chunks" + (f.home != null ? ", has a home" : ""));
                Chat.send(p, " members: " + String.join(", ", f.members.stream().map(m -> m + (f.officers.contains(m) ? "*" : "")).toList()));
                List<String> al = new ArrayList<>();
                for (String k : f.allies) { Faction o = factions.get(k); if (o != null && o.allies.contains(f.key())) al.add(o.name); }
                if (!al.isEmpty()) Chat.send(p, " allies: " + String.join(", ", al));
            }
            case "list" -> {
                if (factions.isEmpty()) { Chat.send(p, "No factions yet: /f create <name>"); return; }
                List<String> names = new ArrayList<>();
                for (Faction f : factions.values()) names.add(f.name + " (" + f.members.size() + ")");
                Chat.send(p, "§6Factions: §f" + String.join(", ", names));
            }
            case "who" -> {
                Faction f = arg == null ? null : factionOf(arg.toLowerCase(Locale.ROOT));
                Chat.send(p, arg == null ? "/f who <player>" : f == null ? arg + " isn't in a faction" : arg + " is " + f.rank(arg.toLowerCase(Locale.ROOT)) + " of " + f.name);
            }
            case "map" -> map(p, mine);
            default -> {
                Chat.send(p, "§6Factions: §f/f create, invite, uninvite, join, leave, kick, disband, info, list, who, map");
                Chat.send(p, " leaders/officers: /f claim, unclaim, unclaimall, ally, neutral, war, peace, sethome; leader: promote, demote, leader");
                Chat.send(p, " /f home" + (op ? "; ops: /f safezone (toggle this chunk), /f bypass, /f disband <faction>" : ""));
            }
        }
        save();
    }

    private static boolean manager(ServerPlayerEntity p, Faction f) {
        if (f == null) { err(p, "You're not in a faction (/f create <name>)"); return false; }
        if (!f.manages(id(p))) { err(p, "Only the leader and officers of " + f.name + " can do that"); return false; }
        return true;
    }

    private static int count(String key) { int n = 0; for (String v : claims.values()) if (v.equals(key)) n++; return n; }

    private static void disband(Faction f) {
        factions.remove(f.key());
        claims.values().removeIf(f.key()::equals);
        for (Faction o : factions.values()) o.allies.remove(f.key());
    }

    private static void tell(Faction f, String msg) {
        for (String m : f.members) { ServerPlayerEntity t = Chat.online(server, m); if (t != null) Chat.send(t, msg); }
    }

    private static void ok(ServerPlayerEntity p, String msg) { Chat.send(p, "§a" + msg); }
    private static void err(ServerPlayerEntity p, String msg) { Chat.send(p, "§c" + msg); }

    /** 9 rows of 17 chunks around you: + you, # yours, a ally, s safe zone, letters other factions, - wilderness. */
    private static void map(ServerPlayerEntity p, Faction mine) {
        int cx = (int) Math.floor(p.x) >> 4, cz = (int) Math.floor(p.z) >> 4;
        Map<String, Character> letters = new HashMap<>();
        Chat.send(p, "§6Map (north up): §e+§f you, §a#§f yours, §ba§f ally, §6s§f safe zone, §7-§f wild");
        for (int dz = -4; dz <= 4; dz++) {
            StringBuilder row = new StringBuilder();
            for (int dx = -8; dx <= 8; dx++) {
                String o = claims.get(p.dimensionId + ":" + (cx + dx) + ":" + (cz + dz));
                if (dx == 0 && dz == 0) row.append("§e+");
                else if (o == null) row.append("§7-");
                else if (o.equals(SAFEZONE)) row.append("§6s");
                else if (mine != null && o.equals(mine.key())) row.append("§a#");
                else if (mine != null && mine.allies.contains(o) && factions.containsKey(o) && factions.get(o).allies.contains(mine.key())) row.append("§ba");
                else row.append("§c").append(letters.computeIfAbsent(o, k -> (char) ('A' + letters.size() % 26)));
            }
            Chat.send(p, row.toString());
        }
        if (!letters.isEmpty()) {
            List<String> key = new ArrayList<>();
            letters.forEach((k, v) -> key.add(v + " " + nameOf(k)));
            Chat.send(p, "§c" + String.join(", ", key));
        }
    }

    // ------------------------------------------------------------------ saving

    private static void read() {
        factions.clear(); claims.clear();
        try {
            if (!Files.exists(file)) return;
            for (String line : Files.readAllLines(file)) {
                String[] f = line.split("\t", -1);
                if (f[0].equals("F") && f.length >= 8) {
                    Faction x = new Faction();
                    x.name = f[1]; x.leader = f[2];
                    split(f[3], x.officers); split(f[4], x.members); split(f[5], x.allies); split(f[7], x.invites);
                    if (!f[6].isEmpty()) x.home = Teleports.Spot.load(f[6]);
                    factions.put(x.key(), x);
                } else if (f[0].equals("C") && f.length >= 3) claims.put(f[1], f[2]);
                else if (f[0].equals("W") && f.length >= 3 && factions.containsKey(f[1])) factions.get(f[1]).wars.add(f[2]);
            }
        } catch (Exception e) {
            Chat.LOG.warning("[EE Balance] " + file + " couldn't be read: " + e);
        }
    }

    private static void split(String s, Set<String> into) { for (String v : s.split(",")) if (!v.isBlank()) into.add(v); }

    private static void save() {
        StringBuilder b = new StringBuilder("# F name leader officers members allies home invites / C dimension:chunkX:chunkZ owner\n");
        for (Faction f : factions.values())
            b.append("F\t").append(f.name).append('\t').append(f.leader).append('\t').append(String.join(",", f.officers)).append('\t')
                    .append(String.join(",", f.members)).append('\t').append(String.join(",", f.allies)).append('\t')
                    .append(f.home == null ? "" : f.home.save()).append('\t').append(String.join(",", f.invites)).append('\n');
        for (Faction f : factions.values()) for (String w : f.wars) b.append("W\t").append(f.key()).append('\t').append(w).append('\n');
        for (Map.Entry<String, String> c : claims.entrySet()) b.append("C\t").append(c.getKey()).append('\t').append(c.getValue()).append('\n');
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, b);
        } catch (Exception e) {
            Chat.LOG.warning("[EE Balance] " + file + " couldn't be saved: " + e);
        }
    }
}
