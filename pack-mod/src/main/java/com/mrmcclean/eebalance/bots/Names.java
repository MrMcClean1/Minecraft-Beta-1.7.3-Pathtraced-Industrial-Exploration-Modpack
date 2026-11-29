package com.mrmcclean.eebalance.bots;

import net.minecraft.block.Block;
import net.minecraft.item.Item;

import java.util.Locale;

/** Names for blocks and items, and the two block facts the bots need. Beta reads the game's own keys and names. */
public final class Names {
    private Names() {}

    /** Yaw counted as from Alpha on (0 faces +z); Classic 0.30's own Names has 180. */
    static final double YAW_OFFSET = 0;

    /** A block's or item's translation key, lowercase, without tile./item. and .name. */
    static String key(int id) {
        String k = null;
        if (id > 0 && id < Block.BLOCKS.length && Block.BLOCKS[id] != null) k = Block.BLOCKS[id].getTranslationKey();
        else if (id >= 256 && id < Item.ITEMS.length && Item.ITEMS[id] != null) k = Item.ITEMS[id].getTranslationKey();
        if (k == null) return "";
        k = k.replaceFirst("^(tile|item)\\.", "").replace(".name", "");
        return k.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
    }

    /** World events the pack's clients turn into a bot's block sounds (BotSoundsMixin), so a server's bots are heard too. */
    public static final int PLACED = 2100, DIGGING = 2101;

    /** A bot put a block down: its sound, as a player's (sounds in classicbots.properties). */
    public static void placed(net.minecraft.world.World w, int x, int y, int z, int id) {
        if (BotConfig.sounds && w != null && !w.isRemote && id > 0) w.worldEvent(PLACED, x, y, z, id);
    }

    /** A bot hitting a block it's breaking: the tap a player's digging makes. */
    public static void digging(net.minecraft.world.World w, int x, int y, int z, int id) {
        if (BotConfig.sounds && w != null && !w.isRemote && id > 0) w.worldEvent(DIGGING, x, y, z, id);
    }

    static void breakEffect(net.minecraft.world.World w, int x, int y, int z, int id, int meta) {
        try { w.worldEvent(2001, x, y, z, com.mrmcclean.eebalance.BreakEffect.data(id, meta)); }
        catch (Throwable ignored) {}
    }

    static void tell(net.minecraft.entity.player.PlayerEntity p, String msg) {
        if (p == null || msg == null) return;
        for (String part : splitChat(msg)) p.sendMessage(part);
    }

    /** Beta 1.7.3 disconnects multiplayer clients if a ChatMessagePacket exceeds 119 chars; split long lines safely. */
    public static java.util.List<String> splitChat(String msg) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (msg == null) return out;
        String colour = "";
        for (String line : msg.split("\n")) {
            if (line.isEmpty()) continue;
            while (!line.isEmpty()) {
                int cut = Math.min(100, line.length());
                if (cut < line.length()) {
                    int sp = line.lastIndexOf(' ', cut);
                    if (sp > 20) cut = sp;
                }
                if (cut > 0 && line.charAt(cut - 1) == '§') cut--;
                String part = line.substring(0, cut);
                out.add(colour + part);
                int c = part.lastIndexOf('§');
                if (c >= 0 && c + 1 < part.length()) colour = part.substring(c, c + 2);
                line = line.substring(cut).stripLeading();
            }
        }
        return out;
    }

    public static float eye(net.minecraft.entity.Entity e) { return e.getEyeHeight(); }

    public static net.minecraft.world.World world(net.minecraft.entity.Entity e) { return e.world; }

    /** What players call it: the game's own name on a client, a tidied key on a server. */
    static String name(int id) {
        if (Bots.client()) try { String n = BotsClient.name(id); if (n != null && !n.isEmpty()) return n.toLowerCase(Locale.ROOT); } catch (Throwable ignored) {}
        return key(id);
    }
}
