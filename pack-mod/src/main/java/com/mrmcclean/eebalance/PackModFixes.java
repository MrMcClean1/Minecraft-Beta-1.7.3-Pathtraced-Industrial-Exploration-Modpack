package com.mrmcclean.eebalance;

import java.lang.reflect.Field;
import java.util.List;

/** Small fixes for the pack's classic ModLoader mods, done by reflection (they're loaded after the pack's mixins). */
public final class PackModFixes {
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
