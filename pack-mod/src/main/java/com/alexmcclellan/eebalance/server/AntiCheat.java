package com.alexmcclellan.eebalance.server;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.play.PlayerMovePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.Box;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * An optional anticheat for the pack's server, off unless server.properties says anticheat=true. It looks for what
 * hacked clients do and the pack's mods can't: moving much faster than walking for seconds on end (not riding,
 * not just hit or teleported), sending movement more often than the game does (a "timer" hack), hitting from
 * further than arm's reach or many times a second, reaching blocks out of range, and breaking blocks faster than the
 * held tool allows.
 *
 * Each check adds points that wear off by themselves; at 10 points the player is kicked. Kicked
 * anticheat-kicks-before-tempban times in a day: banned for anticheat-tempban-minutes. With anticheat-permanent-ban
 * on, banned that often (anticheat-tempbans-before-ban) goes on the server's own ban list. Every flag is in
 * server.log and told to the ops online. Ops aren't checked unless anticheat-check-ops=true.
 *
 * Commands (ops): /anticheat status [player], /anticheat unban player, /anticheat reset player.
 */
public final class AntiCheat {
    private AntiCheat() {}

    public static boolean enabled;
    private static int kicksBeforeTempban, tempbanMinutes, tempbansBeforeBan;
    private static boolean permanentBan, checkOps;
    private static MinecraftServer server;

    private static final float KICK_AT = 10;
    private static final double SPEED_LIMIT = 12; // blocks a second, 3 seconds running (walking is about 4.3)
    private static final int MOVES_PER_10S = 300; // the game sends 20 a second
    private static final double ATTACK_REACH = 5.0, BLOCK_REACH = 6.5;
    private static final int ATTACKS_PER_SECOND = 16;
    private static final double EYE = 1.62; // a server player's y is at its feet

    public static void load(MinecraftServer s) {
        server = s;
        ServerSettings.addDefaults("Anticheat (EE Balance): kick, then a temporary ban; see the pack's server README",
                "anticheat=false", "anticheat-kicks-before-tempban=3", "anticheat-tempban-minutes=60",
                "anticheat-permanent-ban=false", "anticheat-tempbans-before-ban=3", "anticheat-check-ops=false");
        enabled = ServerSettings.bool("anticheat", false);
        kicksBeforeTempban = Math.max(1, ServerSettings.integer("anticheat-kicks-before-tempban", 3));
        tempbanMinutes = Math.max(1, ServerSettings.integer("anticheat-tempban-minutes", 60));
        permanentBan = ServerSettings.bool("anticheat-permanent-ban", false);
        tempbansBeforeBan = Math.max(1, ServerSettings.integer("anticheat-tempbans-before-ban", 3));
        checkOps = ServerSettings.bool("anticheat-check-ops", false);
        loadRecords();
        Chat.LOG.info("[EE Balance] Anticheat " + (enabled ? "on: kick at " + (int) KICK_AT + " points, " + kicksBeforeTempban + " kicks a day = "
                + tempbanMinutes + " min ban" + (permanentBan ? ", " + tempbansBeforeBan + " bans = permanent ban" : "") : "off (anticheat=true in server.properties turns it on)"));
    }

    // ------------------------------------------------------------------ per player

    private static final class Watch {
        final float[] points = new float[Check.values().length];
        double lastX = Double.NaN, lastZ;
        final ArrayDeque<double[]> moves = new ArrayDeque<>(); // {time s, distance}
        int fastSeconds;
        long graceUntil; // ms: no movement checks (teleport, hit, respawn, dimension change)
        long moveWindowStart; int moveCount; boolean windowHadLag;
        final ArrayDeque<Long> attacks = new ArrayDeque<>();
        int digX = Integer.MIN_VALUE, digY, digZ; long digStartTick;
    }

    enum Check { SPEED("moving too fast"), TIMER("sending movement too often"), REACH("hitting from too far"),
        CLICKS("hitting too many times a second"), BLOCK_REACH("reaching blocks out of range"), FAST_BREAK("breaking blocks too fast");
        final String what; Check(String w) { what = w; } }

    private static final Map<String, Watch> watches = new HashMap<>();
    private static long ticks;

    private static Watch watch(ServerPlayerEntity p) { return watches.computeIfAbsent(p.name.toLowerCase(Locale.ROOT), k -> new Watch()); }

    private static boolean checked(ServerPlayerEntity p) {
        return enabled && p != null && (checkOps || !server.playerManager.isOperator(p.name));
    }

    /** Every server tick: points wear off (half a point a second per check), and the movement window notes lag. */
    public static void tick(boolean slowTick) {
        if (!enabled) return;
        ticks++;
        for (Watch w : watches.values()) {
            if (slowTick) w.windowHadLag = true;
            for (int i = 0; i < w.points.length; i++) w.points[i] = Math.max(0, w.points[i] - 0.025f);
        }
    }

    /** A teleport, respawn or hit moves the player in ways the client doesn't choose: movement isn't checked for 3 s. */
    public static void grace(ServerPlayerEntity p) {
        if (!enabled || p == null) return;
        Watch w = watch(p);
        w.graceUntil = System.currentTimeMillis() + 3000;
        w.lastX = Double.NaN;
        w.moves.clear();
        w.fastSeconds = 0;
    }

    public static void onMove(ServerPlayerEntity p, PlayerMovePacket packet) {
        if (!checked(p)) return;
        Watch w = watch(p);
        long now = System.currentTimeMillis();
        // timer: movement packets counted over 10 s of wall clock (a window with a slow server tick doesn't count,
        // as the packets that waited on it arrive together)
        if (w.moveWindowStart == 0) w.moveWindowStart = now;
        w.moveCount++;
        if (now - w.moveWindowStart >= 10_000) {
            if (w.moveCount > MOVES_PER_10S && !w.windowHadLag) flag(p, Check.TIMER, 5, w.moveCount + " in 10 s");
            w.moveWindowStart = now; w.moveCount = 0; w.windowHadLag = false;
        }
        if (!packet.changePosition) return;
        if (now < w.graceUntil || p.vehicle != null || p.isSleeping() || p.hurtTime > 0 || p.health <= 0) { w.lastX = Double.NaN; w.moves.clear(); return; }
        if (!Double.isNaN(w.lastX)) {
            double d = Math.hypot(packet.x - w.lastX, packet.z - w.lastZ);
            if (d < 50) w.moves.add(new double[]{now / 1000.0, d});
        }
        w.lastX = packet.x; w.lastZ = packet.z;
        while (!w.moves.isEmpty() && w.moves.peekFirst()[0] < now / 1000.0 - 1) w.moves.pollFirst();
        double sum = 0;
        for (double[] m : w.moves) sum += m[1];
        if (w.moves.size() >= 15 && sum > SPEED_LIMIT) {
            if (++w.fastSeconds >= 60) { flag(p, Check.SPEED, 4, String.format(Locale.ROOT, "%.1f blocks a second", sum)); w.fastSeconds = 0; }
        } else w.fastSeconds = Math.max(0, w.fastSeconds - 1);
    }

    /** A left click on an entity. */
    public static void onAttack(ServerPlayerEntity p, Entity target) {
        if (!checked(p) || target == null) return;
        Watch w = watch(p);
        long now = System.currentTimeMillis();
        w.attacks.add(now);
        while (!w.attacks.isEmpty() && w.attacks.peekFirst() < now - 1000) w.attacks.pollFirst();
        if (w.attacks.size() > ATTACKS_PER_SECOND) { flag(p, Check.CLICKS, 3, w.attacks.size() + " hits in a second"); w.attacks.clear(); }
        double d = distanceToBox(p.x, p.y + EYE, p.z, target.boundingBox);
        if (d > ATTACK_REACH) flag(p, Check.REACH, 2, String.format(Locale.ROOT, "%.1f blocks", d));
    }

    /** Digging: start (action 0) and finish (2). */
    public static void onDig(ServerPlayerEntity p, PlayerActionC2SPacket a) {
        if (!checked(p) || (a.action != 0 && a.action != 2)) return;
        Watch w = watch(p);
        double d = Math.sqrt(sq(p.x - a.x - 0.5) + sq(p.y + EYE - a.y - 0.5) + sq(p.z - a.z - 0.5));
        if (d > BLOCK_REACH) { flag(p, Check.BLOCK_REACH, 2, String.format(Locale.ROOT, "%.1f blocks", d)); return; }
        if (a.action == 0) { w.digX = a.x; w.digY = a.y; w.digZ = a.z; w.digStartTick = ticks; return; }
        if (w.digX != a.x || w.digY != a.y || w.digZ != a.z) return;
        int id = p.world.getBlockId(a.x, a.y, a.z);
        Block b = id > 0 && id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
        if (b == null) return;
        float perTick = b.getHardness(p);
        if (perTick <= 0 || perTick >= 0.2f) return; // unbreakable, or 5 ticks or fewer: too quick to judge
        long expected = (long) Math.ceil(1 / perTick), took = ticks - w.digStartTick;
        if (took < expected * 0.6 - 2) flag(p, Check.FAST_BREAK, 3, took + " ticks for a " + expected + "-tick block");
        w.digX = Integer.MIN_VALUE;
    }

    public static void onPlaceOrUse(ServerPlayerEntity p, int x, int y, int z) {
        if (!checked(p) || x == -1 && y == 255 && z == -1) return; // -1/255/-1: using the held item, not a block
        double d = Math.sqrt(sq(p.x - x - 0.5) + sq(p.y + EYE - y - 0.5) + sq(p.z - z - 0.5));
        if (d > BLOCK_REACH + 1) flag(p, Check.BLOCK_REACH, 2, String.format(Locale.ROOT, "%.1f blocks", d));
    }

    private static double sq(double v) { return v * v; }

    private static double distanceToBox(double x, double y, double z, Box b) {
        double dx = Math.max(Math.max(b.minX - x, 0), x - b.maxX);
        double dy = Math.max(Math.max(b.minY - y, 0), y - b.maxY);
        double dz = Math.max(Math.max(b.minZ - z, 0), z - b.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static void flag(ServerPlayerEntity p, Check c, float points, String detail) {
        Watch w = watch(p);
        w.points[c.ordinal()] += points;
        Chat.ops(server, "§c[Anticheat] §f" + p.name + ": " + c.what + " (" + detail + "), "
                + String.format(Locale.ROOT, "%.0f", w.points[c.ordinal()]) + "/" + (int) KICK_AT);
        if (w.points[c.ordinal()] >= KICK_AT) punish(p, c);
    }

    // ------------------------------------------------------------------ kicks and bans

    private static final class Record { final List<Long> kicks = new ArrayList<>(); int tempbans; long bannedUntil; }
    private static final Map<String, Record> records = new HashMap<>();
    private static final Path RECORDS = Path.of("anticheat-records.txt");

    private static void punish(ServerPlayerEntity p, Check c) {
        String key = p.name.toLowerCase(Locale.ROOT);
        Record r = records.computeIfAbsent(key, k -> new Record());
        long now = System.currentTimeMillis();
        r.kicks.removeIf(t -> t < now - 86_400_000L);
        r.kicks.add(now);
        watches.remove(key);
        String why = "Kicked by the anticheat: " + c.what;
        if (r.kicks.size() >= kicksBeforeTempban) {
            r.kicks.clear();
            r.tempbans++;
            if (permanentBan && r.tempbans >= tempbansBeforeBan) {
                server.playerManager.banPlayer(p.name);
                why = "Banned by the anticheat: " + c.what;
                Chat.ops(server, "§c[Anticheat] §f" + p.name + " is banned (the server's ban list; /pardon " + p.name + " lifts it)");
            } else {
                r.bannedUntil = now + tempbanMinutes * 60_000L;
                why = "Banned for " + tempbanMinutes + " minutes by the anticheat: " + c.what;
                Chat.ops(server, "§c[Anticheat] §f" + p.name + " is banned for " + tempbanMinutes + " minutes (/anticheat unban " + p.name + ")");
            }
        } else Chat.ops(server, "§c[Anticheat] §f" + p.name + " kicked (" + r.kicks.size() + " of " + kicksBeforeTempban + " today before a ban)");
        saveRecords();
        p.networkHandler.disconnect(why);
    }

    /** At login: the message to turn a temporarily banned player away with, or null. */
    public static String loginRefusal(String name) {
        if (!enabled || name == null) return null;
        Record r = records.get(name.toLowerCase(Locale.ROOT));
        long left = r == null ? 0 : r.bannedUntil - System.currentTimeMillis();
        return left > 0 ? "Banned by the anticheat for " + (left / 60_000 + 1) + " more minute(s)" : null;
    }

    public static void command(ServerPlayerEntity p, String[] a) {
        if (!server.playerManager.isOperator(p.name)) { Chat.send(p, "§cOnly ops can use /anticheat"); return; }
        String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "status";
        String who = a.length > 2 ? a[2].toLowerCase(Locale.ROOT) : null;
        switch (sub) {
            case "unban", "reset" -> {
                if (who == null) { Chat.send(p, "/anticheat " + sub + " <player>"); return; }
                Record r = records.get(who);
                if (r != null) { r.bannedUntil = 0; if (sub.equals("reset")) records.remove(who); saveRecords(); }
                watches.remove(who);
                Chat.send(p, "§a[Anticheat] " + who + (sub.equals("reset") ? ": record cleared" : ": unbanned"));
            }
            default -> {
                Chat.send(p, "§e[Anticheat] " + (enabled ? "on" : "off (anticheat=true in server.properties, then restart)"));
                for (Map.Entry<String, Record> e : records.entrySet()) {
                    if (who != null && !e.getKey().equals(who)) continue;
                    Record r = e.getValue();
                    long left = r.bannedUntil - System.currentTimeMillis();
                    Chat.send(p, " " + e.getKey() + ": " + r.kicks.size() + " kick(s) today, " + r.tempbans + " ban(s)" + (left > 0 ? ", banned " + (left / 60_000 + 1) + " min more" : ""));
                }
                for (Map.Entry<String, Watch> e : watches.entrySet()) {
                    if (who != null && !e.getKey().equals(who)) continue;
                    StringBuilder b = new StringBuilder(" " + e.getKey() + " now:");
                    float[] pts = e.getValue().points;
                    for (Check c : Check.values()) if (pts[c.ordinal()] >= 1) b.append(' ').append(c.name().toLowerCase(Locale.ROOT)).append(' ').append((int) pts[c.ordinal()]);
                    Chat.send(p, b.toString());
                }
            }
        }
    }

    private static void loadRecords() {
        records.clear();
        try {
            if (!Files.exists(RECORDS)) return;
            for (String line : Files.readAllLines(RECORDS)) {
                String[] f = line.split("\t");
                if (f.length < 4 || line.startsWith("#")) continue;
                Record r = new Record();
                for (String k : f[1].split(",")) if (!k.isBlank()) r.kicks.add(Long.parseLong(k));
                r.tempbans = Integer.parseInt(f[2]);
                r.bannedUntil = Long.parseLong(f[3]);
                records.put(f[0], r);
            }
        } catch (Exception e) {
            Chat.LOG.warning("[EE Balance] anticheat-records.txt couldn't be read: " + e);
        }
    }

    private static void saveRecords() {
        StringBuilder b = new StringBuilder("# player\tkick times (ms)\ttemporary bans\tbanned until (ms)\n");
        for (Map.Entry<String, Record> e : records.entrySet()) {
            Record r = e.getValue();
            b.append(e.getKey()).append('\t').append(String.join(",", r.kicks.stream().map(String::valueOf).toList()))
                    .append('\t').append(r.tempbans).append('\t').append(r.bannedUntil).append('\n');
        }
        try { Files.writeString(RECORDS, b); } catch (Exception e) { Chat.LOG.warning("[EE Balance] anticheat-records.txt couldn't be saved: " + e); }
    }
}
