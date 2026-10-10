package com.alexmcclellan.eebalance;

import com.alexmcclellan.eebalance.mixin.BlockItemAccessor;
import net.minecraft.block.Block;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Properties;

/**
 * Pack fix: a few of the pack's blocks and items have no English name, so tooltips and Block Helper showed their raw
 * keys ("item.buildcraft.facade.name", "tile.blockDoorAlloy.name") or "null.name" (IndustrialCraft's cable block).
 * Client side, once every mod has loaded (the title screen); names a mod already has are left alone.
 */
final class Names {
    private Names() {}

    private static final Map<String, String> KNOWN = Map.of(
            "item.buildcraft.facade", "Facade",
            "tile.buildcraft.render_block", "BuildCraft Render Block",
            "tile.aether.aether_bed", "Skyroot Bed",
            "tile.betterworldoptions.invisible_bedrock", "Invisible Bedrock",
            "tile.blockDynamite", "Dynamite",
            "tile.blockDynamiteRemote", "Sticky Dynamite",
            "tile.blockDoorAlloy", "Reinforced Door",
            "tile.rplampon", "Lamp");
    private static boolean done;

    static void fill() {
        if (done) return;
        done = true;
        Properties p = translations();
        if (p == null) return;
        int added = 0;
        for (int id = 256; id < Item.ITEMS.length; id++) {
            Item it = Item.ITEMS[id];
            if (it == null) continue;
            try {
                String key = new ItemStack(it).getTranslationKey();
                if ((key == null || key.equals("null") || key.endsWith(".null")) && it instanceof BlockItem) {
                    // a block that was never given a key: one from its class (IndustrialCraft's BlockCable: "Cable")
                    int bid = ((BlockItemAccessor) it).eebalance$blockId();
                    Block b = bid >= 0 && bid < Block.BLOCKS.length ? Block.BLOCKS[bid] : null;
                    if (b == null) continue;
                    String cls = b.getClass().getSimpleName().replaceFirst("^Block", "");
                    b.setTranslationKey("eebalance" + cls);
                    key = new ItemStack(it).getTranslationKey();
                    if (key == null || key.equals("null")) continue;
                    if (!has(p, key)) { p.setProperty(key + ".name", words(cls)); added++; }
                    continue;
                }
                String name = KNOWN.get(key);
                if (name != null && !has(p, key)) { p.setProperty(key + ".name", name); added++; }
            } catch (Throwable ignored) {}
        }
        // blocks with no key whose items are named per kind (IndustrialCraft's BlockGenerator, RedPower's BlockLogic):
        // Block Helper and the test name the block itself, and got "null.name"
        for (Block b : Block.BLOCKS) {
            if (b == null) continue;
            try {
                String key = b.getTranslationKey();
                if (key != null && !key.equals("null") && !key.endsWith(".null")) continue;
                String cls = b.getClass().getSimpleName().replaceFirst("^Block", "");
                b.setTranslationKey("eebalance" + cls);
                key = b.getTranslationKey();
                if (key != null && !key.equals("null") && !has(p, key)) { p.setProperty(key + ".name", words(cls)); added++; }
            } catch (Throwable ignored) {}
        }
        if (added > 0) EEBalance.LOG.info("Pack fix: {} blocks and items without an English name named", added);
    }

    private static boolean has(Properties p, String key) {
        String n = TranslationStorage.getInstance().get(key + ".name");
        return n != null && !n.isEmpty() && !n.endsWith(".name");
    }

    /** "IronFence" -> "Iron Fence". */
    private static String words(String camel) {
        return camel.replaceAll("([a-z])([A-Z])", "$1 $2");
    }

    private static Properties translations() {
        try {
            for (Field f : TranslationStorage.class.getDeclaredFields())
                if (f.getType() == Properties.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    f.setAccessible(true);
                    return (Properties) f.get(TranslationStorage.getInstance());
                }
        } catch (Throwable t) {
            EEBalance.LOG.warn("Pack fix: couldn't reach the game's names", t);
        }
        return null;
    }
}
