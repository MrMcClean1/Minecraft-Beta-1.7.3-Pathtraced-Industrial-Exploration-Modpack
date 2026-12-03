package com.mrmcclean.eebalance;

import java.lang.reflect.Field;
import java.util.List;

/** Small fixes for the pack's classic ModLoader mods, done by reflection (they're loaded after the pack's mixins). */
public final class PackModFixes {
    /** It's Not Copper Tools' block registration may run (blocks.PackBlocks.notCopperToolsLast). */
    public static boolean nctBlocksNow;

    /** While on, the world queues no relighting (mixin.NoRelightMixin; set by NctLeavesQueueMixin). */
    public static boolean noRelight;

    private static net.minecraft.item.Item[] nctDiscs;

    /**
     * It's Not Copper Tools adds music discs to dungeon chests by patching Beta's dungeon code at the same spot Apron
     * patches, which crashed the game, so the pack's copy of it leaves that patch out (notcoppertools-*-betapt.jar)
     * and the discs are put in here instead: a dungeon chest's music disc becomes any of the discs, Beta's two and
     * It's Not Copper Tools' ten, as its own patch did.
     */
    public static void nctDungeonDiscs(net.minecraft.world.World world, java.util.Random random, int x, int y, int z) {
        if (nctDiscs == null) {
            java.util.List<net.minecraft.item.Item> l = new java.util.ArrayList<>();
            try {
                for (java.lang.reflect.Field f : Class.forName("io.github.GlacialSkyfarer.notcoppertools.item.Items").getFields())
                    if (f.getName().startsWith("MUSIC_DISC_") && f.get(null) instanceof net.minecraft.item.Item i) l.add(i);
            } catch (Throwable notInstalled) {}
            if (!l.isEmpty()) { l.add(net.minecraft.item.Item.RECORD_THIRTEEN); l.add(net.minecraft.item.Item.RECORD_CAT); }
            nctDiscs = l.toArray(new net.minecraft.item.Item[0]);
        }
        if (nctDiscs.length == 0) return;
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = 0; dy <= 1; dy++) {
            if (!(world.getBlockEntity(x + dx, y + dy, z + dz) instanceof net.minecraft.block.entity.ChestBlockEntity chest)) continue;
            for (int i = 0; i < chest.size(); i++) {
                net.minecraft.item.ItemStack s = chest.getStack(i);
                if (s != null && (s.itemId == net.minecraft.item.Item.RECORD_THIRTEEN.id || s.itemId == net.minecraft.item.Item.RECORD_CAT.id))
                    chest.setStack(i, new net.minecraft.item.ItemStack(nctDiscs[random.nextInt(nctDiscs.length)]));
            }
        }
    }

    private PackModFixes() {}

    /** A classic mod's class: Apron's remapper moves classes out of the default package into net.minecraft. */
    private static Class<?> find(String name) {
        for (String n : new String[] {"net.minecraft." + name, name})
            try {
                return Class.forName(n, false, PackModFixes.class.getClassLoader());
            } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Block Helper checks for a newer version and says so in chat at every world join. The pack pins its mods, so that
     * line can never be acted on: the check's result is never shown (Block Helper's "updatecheck" setting, kept off).
     * Run when the title screen opens, after Block Helper has read its settings.
     */
    public static void quietBlockHelper() {
        Class<?> bh = find("mod_BlockHelper");
        if (bh == null) return;
        try {
            Object updater = bh.getField("UPDATER").get(null);
            if (updater != null) updater.getClass().getField("notify").setBoolean(updater, false);
        } catch (Throwable t) {
            EEBalance.LOG.warn("Block Helper's update message: {}", t.toString());
        }
    }

    private static boolean mineFactoryDone;

    /**
     * MineFactory Reloaded's moving conveyor and harvester faces. The pack ships AnimateBlockFaces=false: then the mod
     * adds still pictures for those faces, which is what gives them a real sprite under StationAPI (with true it adds
     * only animations, whose placeholder texture numbers landed on the grass block's top). Here its animations are
     * added on top of the still pictures, once, just before Apron hands animations to StationAPI's atlas
     * (ApronAnimationSpriteMixin then finds the sprite each one belongs to).
     */
    public static void mineFactoryAnimations() {
        if (mineFactoryDone) return;
        mineFactoryDone = true;
        Class<?> mf = find("mod_MineFactory");
        Class<?> ml;
        try { ml = Class.forName("modloader.ModLoader", false, PackModFixes.class.getClassLoader()); } catch (Throwable t) { ml = null; }
        if (mf == null || ml == null) return;
        try {
            Field animate = mf.getField("AnimateBlockFaces");
            if (animate.getBoolean(null)) { EEBalance.LOG.info("MineFactory animates its own faces"); return; }
            Object mod = null;
            for (Object m : (List<?>) ml.getMethod("getLoadedMods").invoke(null)) if (mf.isInstance(m)) mod = m;
            if (mod == null) { EEBalance.LOG.info("MineFactory: mod instance not found"); return; }
            animate.setBoolean(null, true);
            try {
                for (java.lang.reflect.Method m : mf.getMethods())
                    if (m.getName().equals("RegisterAnimation") && m.getParameterCount() == 1) { m.invoke(mod, (Object) null); break; }
            } finally {
                animate.setBoolean(null, false);
            }
            EEBalance.LOG.info("MineFactory Reloaded's conveyor and harvester animations added");
        } catch (Throwable t) {
            EEBalance.LOG.warn("MineFactory Reloaded's animations: {}", t.toString());
        }
    }
}
