package com.alexmcclellan.eebalance;

import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Held light: a player holding a torch (or glowstone, a jack o'lantern, a lava bucket, a modded light block)
 * lights the blocks around them for the game's own checks, the way the same torch placed at their feet would:
 * monsters can't spawn there, snow and ice melt, crops, saplings and grass grow. Light falls off one level per
 * block (Beta's own rule), measured from the player's head and feet, through walls (so no lighting updates).
 *
 * It only changes what those checks see (WorldHeldLightMixin, inside the scopes the other mixins open);
 * Beta's renderer and the saved light in the chunks are untouched. The path tracer already draws held lights.
 *
 * On by default. Off: a server's server.properties "held-light=false"; single player: heldLight=false in
 * config/eebalance.properties.
 */
public final class HeldLight {
    private HeldLight() {}

    /** Above zero while one of the game's light checks runs (mob spawning, plant and snow ticks). */
    public static int depth;
    public static boolean enabled = true;

    /** The light the held items of the world's players give this block, 0 if none. */
    public static int at(World world, int x, int y, int z) {
        if (!enabled || world == null) return 0;
        try { return held(world, x, y, z); } catch (Throwable t) { return 0; }
    }

    private static int held(World world, int x, int y, int z) {
        int best = 0;
        for (Object o : world.players) {
            if (!(o instanceof PlayerEntity p) || p.dead) continue;
            int lum = luminance(p.getHand());
            if (lum <= best) continue;
            int px = (int) Math.floor(p.x), pz = (int) Math.floor(p.z), feet = (int) Math.floor(p.boundingBox.minY);
            int dy = y < feet ? feet - y : y > feet + 1 ? y - feet - 1 : 0; // the player's two blocks both carry it
            int l = lum - (Math.abs(x - px) + dy + Math.abs(z - pz));
            if (l > best) best = l;
        }
        return best;
    }

    /** How much light an item gives when held: its block's light, or a lava bucket's. */
    public static int luminance(ItemStack s) {
        if (s == null) return 0;
        Item it = s.getItem();
        if (it == null) return 0;
        if (it.id == 327) return 15; // lava bucket
        if (it instanceof BlockItem) {
            // the block it places; StationAPI blocks past 255 keep their light in their default state
            try {
                Block blk = null;
                int bid = ((com.alexmcclellan.eebalance.mixin.BlockItemAccessor) it).eebalance$blockId();
                if (bid > 0 && bid < Block.BLOCKS.length) blk = Block.BLOCKS[bid];
                if (blk != null) {
                    if (bid < Block.BLOCKS_LIGHT_LUMINANCE.length) return Block.BLOCKS_LIGHT_LUMINANCE[bid];
                    Object state = blk.getClass().getMethod("getDefaultState").invoke(blk);
                    Object l = state.getClass().getMethod("getLuminance").invoke(state);
                    if (l instanceof Integer n) return n;
                }
            } catch (Throwable ignored) {}
        }
        return 0;
    }

    /** Reads the setting: server.properties on a server, config/eebalance.properties in single player. */
    public static void load(boolean server, java.nio.file.Path gameDir) {
        try {
            java.nio.file.Path f = server ? java.nio.file.Path.of("server.properties") : gameDir.resolve("config").resolve("eebalance.properties");
            String key = server ? "held-light" : "heldLight";
            java.util.Properties p = new java.util.Properties();
            if (java.nio.file.Files.exists(f)) try (var r = java.nio.file.Files.newBufferedReader(f)) { p.load(r); }
            String v = p.getProperty(key);
            enabled = v == null || !v.trim().equalsIgnoreCase("false");
            if (v == null && server && java.nio.file.Files.exists(f)) // write the default in, so it can be found and changed
                java.nio.file.Files.writeString(f, "\nheld-light=true\n", java.nio.file.StandardOpenOption.APPEND);
            EEBalance.LOG.info("Held light (torches in hand light the area for mob spawning and growth): {}", enabled ? "on" : "off");
        } catch (Throwable t) {
            EEBalance.LOG.warn("Held light setting couldn't be read, leaving it on", t);
        }
    }
}
