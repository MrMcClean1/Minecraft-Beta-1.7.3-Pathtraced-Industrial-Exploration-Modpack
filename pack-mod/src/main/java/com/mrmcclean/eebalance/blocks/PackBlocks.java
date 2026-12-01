package com.mrmcclean.eebalance.blocks;

import com.mrmcclean.eebalance.EEBalance;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ShapedRecipe;
import net.modificationstation.stationapi.api.event.block.entity.BlockEntityRegisterEvent;
import net.modificationstation.stationapi.api.event.registry.BlockRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.util.Namespace;

import java.lang.invoke.MethodHandles;
import java.util.List;

/**
 * The pack's own blocks: the Chunk Loader (keeps the 3 x 3 chunks around it loaded and growing, ChunkLoaders) and
 * three stronger solar panels for IndustrialCraft 2 (SolarPanelBlockEntity).
 */
public class PackBlocks {
    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    public static final Namespace NAMESPACE = Namespace.of("eebalance");
    public static Block chunkLoader;
    public static final String[] SOLAR_IDS = {"advanced_solar_panel", "hybrid_solar_panel", "ultimate_solar_panel"};
    public static final Block[] SOLAR = new Block[3];

    @EventListener
    public void registerBlocks(BlockRegistryEvent event) {
        chunkLoader = new ChunkLoaderBlock(NAMESPACE.id("chunk_loader")).setTranslationKey(NAMESPACE, "chunk_loader");
        for (int i = 0; i < 3; i++) SOLAR[i] = new SolarPanelBlock(NAMESPACE.id(SOLAR_IDS[i]), i).setTranslationKey(NAMESPACE, SOLAR_IDS[i]);
    }

    /**
     * Pack fix for It's Not Copper Tools: while it registers its blocks it reads a vanilla item (the apple its leaves
     * drop), which makes the game register every mod's items there and then, before the mods after it have their
     * blocks: Tropicraft's items, made from its blocks, crashed the game. Its blocks are registered here instead, after
     * every other mod's (its own listener waits for this: mixin.NctBlocksLastMixin).
     */
    @EventListener(priority = net.mine_diver.unsafeevents.listener.ListenerPriority.LOWEST)
    public void notCopperToolsLast(BlockRegistryEvent event) {
        try {
            Class<?> c = Class.forName("io.github.GlacialSkyfarer.notcoppertools.events.init.CommonListener");
            com.mrmcclean.eebalance.PackModFixes.nctBlocksNow = true;
            c.getMethod("registerBlocks", BlockRegistryEvent.class).invoke(null, event);
        } catch (ClassNotFoundException notInstalled) {
        } catch (Throwable t) {
            throw new RuntimeException("It's Not Copper Tools' blocks", t);
        }
    }

    @EventListener
    public void registerBlockEntities(BlockEntityRegisterEvent event) {
        event.register(NAMESPACE.id("solar_panel"), SolarPanelBlockEntity.class);
    }

    private static boolean added;

    /** Recipes, once every mod is loaded. The chunk loader's always; the solar panels' only with IndustrialCraft 2. */
    @SuppressWarnings("unchecked")
    public static void addRecipes(List<?> list) {
        if (added || chunkLoader == null) return;
        added = true;
        List<Object> recipes = (List<Object>) list;
        //   G O G
        //   O D O    gold, obsidian, a diamond
        //   G O G
        ItemStack g = new ItemStack(Item.GOLD_INGOT), o = new ItemStack(Block.OBSIDIAN), d = new ItemStack(Item.DIAMOND);
        recipes.add(new ShapedRecipe(3, 3, new ItemStack[]{g, o, g, o, d, o, g, o, g}, new ItemStack(chunkLoader)));
        try {
            Class<?> ic2 = Class.forName("net.minecraft.mod_IC2", true, PackBlocks.class.getClassLoader());
            Block generator = (Block) ic2.getField("blockGenerator").get(null), glass = (Block) ic2.getField("blockAlloyGlass").get(null),
                    machine = (Block) ic2.getField("blockMachine").get(null);
            Item alloy = (Item) ic2.getField("itemPartAlloy").get(null), circuit = (Item) ic2.getField("itemPartCircuitAdv").get(null),
                    lapotron = (Item) ic2.getField("itemBatLamaCrystal").get(null), matter = (Item) ic2.getField("itemMatter").get(null);
            ItemStack sol = new ItemStack(generator, 1, 3), gl = new ItemStack(glass), al = new ItemStack(alloy), ci = new ItemStack(circuit),
                    ma = new ItemStack(machine, 1, 0), la = new ItemStack(lapotron, 1, 0), lb = new ItemStack(Block.LAPIS_BLOCK), uu = new ItemStack(matter);
            ItemStack adv = new ItemStack(SOLAR[0]), hyb = new ItemStack(SOLAR[1]);
            //   advanced: G G G / A S A / C M C   reinforced glass, advanced alloy, IC2 solar panel, advanced circuits, machine casing
            recipes.add(new ShapedRecipe(3, 3, new ItemStack[]{gl, gl, gl, al, sol, al, ci, ma, ci}, new ItemStack(SOLAR[0])));
            //   hybrid:   L L L / C P C / A X A   lapis blocks, advanced circuits, advanced panel, advanced alloy, a lapotron crystal
            recipes.add(new ShapedRecipe(3, 3, new ItemStack[]{lb, lb, lb, ci, adv, ci, al, la, al}, new ItemStack(SOLAR[1])));
            //   ultimate: U H U / H X H / U H U   UU-matter, four hybrid panels, a lapotron crystal
            recipes.add(new ShapedRecipe(3, 3, new ItemStack[]{uu, hyb, uu, hyb, la, hyb, uu, hyb, uu}, new ItemStack(SOLAR[2])));
            EEBalance.LOG.info("Pack blocks: chunk loader and solar panel recipes added");
        } catch (ClassNotFoundException e) {
            EEBalance.LOG.info("Pack blocks: chunk loader recipe added (no IndustrialCraft 2, so no solar panel recipes)");
        } catch (Throwable t) {
            EEBalance.LOG.warn("Pack blocks: couldn't add the solar panel recipes: {}", t.toString());
        }
    }
}
