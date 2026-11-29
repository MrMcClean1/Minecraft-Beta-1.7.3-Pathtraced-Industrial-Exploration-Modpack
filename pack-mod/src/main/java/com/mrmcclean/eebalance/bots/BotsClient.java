package com.mrmcclean.eebalance.bots;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.List;

/** Client-only bits: chat lines on screen, the game's item names, remote bot sync cache, and bot markers on Rei's Minimap. */
public final class BotsClient {
    private BotsClient() {}

    /** Snapshot of a bot synced from a multiplayer server (covers bots even beyond 160-block entity tracking range). */
    public record RemoteBot(String name, String archetype, String status, int x, int y, int z, int health) {}

    private static volatile List<RemoteBot> remote = java.util.Collections.emptyList();
    private static volatile boolean hasRemoteSync;
    private static int clientTicks;

    static Minecraft mc() { return (Minecraft) net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance(); }

    static void show(String msg) {
        VoiceChat.shown(msg);
        Minecraft mc = mc();
        if (mc != null && mc.inGameHud != null) mc.inGameHud.addChatMessage(msg);
    }

    static String name(int id) {
        String k = id < 256 ? net.minecraft.block.Block.BLOCKS[id].getTranslationKey() : net.minecraft.item.Item.ITEMS[id].getTranslationKey();
        String n = TranslationStorage.getInstance().get(k + ".name");
        return n == null || n.endsWith(".name") ? null : n;
    }

    /** Called on client when the server sends a bot position sync packet. */
    public static void updateRemote(int[] ints, String[] strings) {
        List<RemoteBot> list = new java.util.ArrayList<>();
        if (ints != null && strings != null) {
            int n = Math.min(ints.length / 4, strings.length / 3);
            for (int i = 0; i < n; i++) {
                String name = strings[i * 3] == null ? "Bot" : strings[i * 3];
                String arch = strings[i * 3 + 1] == null ? "" : strings[i * 3 + 1];
                String st = strings[i * 3 + 2] == null ? "" : strings[i * 3 + 2];
                list.add(new RemoteBot(name, arch, st, ints[i * 4], ints[i * 4 + 1], ints[i * 4 + 2], ints[i * 4 + 3]));
            }
        }
        remote = java.util.Collections.unmodifiableList(list);
        hasRemoteSync = true;
    }

    /** Returns merged multiplayer bot info: live tracked BotEntity coords when nearby, plus server-synced data for all bots. */
    public static List<RemoteBot> remoteBots(World w) {
        java.util.Map<String, BotEntity> live = new java.util.HashMap<>();
        if (w != null) for (BotEntity b : Bots.bots(w)) live.put(b.botName().toLowerCase(java.util.Locale.ROOT), b);
        List<RemoteBot> out = new java.util.ArrayList<>();
        java.util.Set<String> used = new java.util.HashSet<>();
        for (RemoteBot r : remote) {
            String key = r.name.toLowerCase(java.util.Locale.ROOT);
            used.add(key);
            BotEntity b = live.get(key);
            if (b != null) {
                out.add(new RemoteBot(r.name, r.archetype, r.status, (int) Math.floor(b.x), (int) Math.floor(b.y), (int) Math.floor(b.z), r.health >= 0 ? r.health : Math.max(0, b.health)));
            } else {
                out.add(r);
            }
        }
        for (BotEntity b : live.values()) {
            String key = b.botName().toLowerCase(java.util.Locale.ROOT);
            if (used.add(key)) {
                out.add(new RemoteBot(b.botName(), Personality.forName(b.botName()).archetype.label, "", (int) Math.floor(b.x), (int) Math.floor(b.y), (int) Math.floor(b.z), Math.max(0, b.health)));
            }
        }
        return out;
    }

    /** Client tick hook (BotTestTickMixin): keeps Rei's Minimap waypoints updated even when bots are out of tracking range. */
    public static void tick(Minecraft mc) {
        if (mc == null || mc.world == null) {
            if (lastWorld != null || hasRemoteSync) {
                lastWorld = null;
                remote = java.util.Collections.emptyList();
                hasRemoteSync = false;
                seen.clear();
                dismissed.clear();
            }
            return;
        }
        if (++clientTicks % 20 == 0) {
            try { markers(mc.world); } catch (Throwable ignored) {}
        }
    }

    private static Object rei;
    private static Method getWaypoints;
    private static java.lang.reflect.Constructor<?> waypoint;
    private static java.lang.reflect.Field fName, fX, fY, fZ;
    private static boolean noRei;
    private static World lastWorld;
    private static boolean wasShown = true;
    private static final java.util.Set<String> seen = new java.util.HashSet<>();
    private static final java.util.Set<String> dismissed = new java.util.HashSet<>();

    /** "[Bot] Name" waypoints on Rei's Minimap, updated in place so Disable/Remove/color edits in Rei's menu stick. */
    static void markers(World w) {
        if (noRei || w == null) return;
        try {
            if (rei == null) {
                Class<?> c = Class.forName("reifnsk.minimap.main.ReiMinimap");
                rei = c.getField("instance").get(null);
                getWaypoints = c.getMethod("getWaypoints");
                Class<?> wp = Class.forName("reifnsk.minimap.main.waypoint.Waypoint");
                waypoint = wp.getConstructor(String.class, int.class, int.class, int.class, boolean.class, float.class, float.class, float.class);
                fName = wp.getField("name"); fX = wp.getField("x"); fY = wp.getField("y"); fZ = wp.getField("z");
            }
            @SuppressWarnings("unchecked") List<Object> l = (List<Object>) getWaypoints.invoke(rei);
            if (l == null) return;
            if (w != lastWorld) {
                lastWorld = w;
                seen.clear();
                dismissed.clear();
                if (!w.isRemote) { remote = java.util.Collections.emptyList(); hasRemoteSync = false; }
            }
            if (!BotConfig.showOnMap) {
                wasShown = false; seen.clear(); dismissed.clear();
                for (Iterator<Object> it = l.iterator(); it.hasNext(); ) {
                    if (String.valueOf(fName.get(it.next())).startsWith("[Bot] ")) it.remove();
                }
                return;
            }
            if (!wasShown) { wasShown = true; seen.clear(); dismissed.clear(); }

            java.util.Map<String, Object> existing = new java.util.HashMap<>();
            for (Iterator<Object> it = l.iterator(); it.hasNext(); ) {
                Object o = it.next();
                String n = String.valueOf(fName.get(o));
                if (!n.startsWith("[Bot] ")) continue;
                if (existing.containsKey(n)) it.remove(); // drop any duplicate
                else existing.put(n, o);
            }
            // Any marker we added before that is no longer in Rei's list was removed by the player: keep it gone.
            for (String s : seen) if (!existing.containsKey(s)) dismissed.add(s);

            java.util.Map<String, int[]> desired = new java.util.LinkedHashMap<>();
            if (w.isRemote) {
                for (RemoteBot r : remoteBots(w)) {
                    desired.put("[Bot] " + r.name, new int[]{r.x, r.y, r.z});
                }
            } else {
                for (BotEntity b : Bots.bots(w)) {
                    desired.put("[Bot] " + b.botName(), new int[]{(int) Math.floor(b.x), (int) Math.floor(b.y), (int) Math.floor(b.z)});
                }
            }

            for (java.util.Map.Entry<String, int[]> e : desired.entrySet()) {
                String label = e.getKey();
                int[] pos = e.getValue();
                Object cur = existing.get(label);
                if (cur != null) {
                    // Update position in place, preserving the player's enable/disable toggle and color.
                    fX.setInt(cur, pos[0]); fY.setInt(cur, pos[1]); fZ.setInt(cur, pos[2]);
                    seen.add(label);
                } else if (!dismissed.contains(label)) {
                    l.add(waypoint.newInstance(label, pos[0], pos[1], pos[2], true, 0.3F, 0.9F, 1.0F));
                    seen.add(label);
                }
            }
            // Remove stale waypoints for dismissed bots once we have an authoritative list (SP or synced MP)
            if (!w.isRemote || hasRemoteSync) {
                for (Iterator<Object> it = l.iterator(); it.hasNext(); ) {
                    String n = String.valueOf(fName.get(it.next()));
                    if (n.startsWith("[Bot] ") && !desired.containsKey(n)) {
                        it.remove();
                        seen.remove(n);
                    }
                }
            }
        } catch (ClassNotFoundException e) { noRei = true; }
        catch (Throwable ignored) {}
    }
}
