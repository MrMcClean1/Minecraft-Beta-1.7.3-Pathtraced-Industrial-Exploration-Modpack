package com.alexmcclellan.eebalance.ami;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.glasslauncher.mods.alwaysmoreitems.api.AMIHelpers;
import net.glasslauncher.mods.alwaysmoreitems.api.ItemRegistry;
import net.glasslauncher.mods.alwaysmoreitems.api.ModPluginProvider;
import net.glasslauncher.mods.alwaysmoreitems.api.ModRegistry;
import net.glasslauncher.mods.alwaysmoreitems.api.RecipeRegistry;
import net.glasslauncher.mods.alwaysmoreitems.api.SyncableRecipe;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.VanillaRecipeCategoryUid;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.transfer.RecipeTransferRegistry;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.modificationstation.stationapi.api.util.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Recipe pages in Always More Items for the pack's machines, which keep their recipes in lists of their own:
 * IndustrialCraft 2's Macerator, Extractor and Compressor, and the Aether's Enchanter and Freezer. Crafting and
 * furnace recipes from every mod (ModLoader ones included) are already read by the viewer itself, and BuildCraft
 * brings its own pages. Read by reflection, so a missing mod only leaves its pages out.
 */
public final class PackPlugin implements ModPluginProvider {
    static final Logger LOG = LogManager.getLogger("EE Balance");
    static final Identifier ID = Identifier.of("eebalance:pack_machines");

    static final String MACERATOR = "eebalance.ic2.macerator", EXTRACTOR = "eebalance.ic2.extractor",
            COMPRESSOR = "eebalance.ic2.compressor", ENCHANTER = "eebalance.aether.enchanter", FREEZER = "eebalance.aether.freezer";

    @Override public String getName() { return "Beta PT Modpack machines"; }
    @Override public Identifier getId() { return ID; }
    @Override public void onAMIHelpersAvailable(AMIHelpers helpers) {}
    @Override public void onItemRegistryAvailable(ItemRegistry itemRegistry) {}
    @Override public void onRecipeRegistryAvailable(RecipeRegistry recipeRegistry) {}
    @Override public SyncableRecipe deserializeRecipe(NbtCompound recipe) { return null; } // ours are never sent: every client reads them from its own mods
    @Override public void updateBlacklist(AMIHelpers helpers) {}

    @Override
    public void register(ModRegistry registry) {
        List<Object> recipes = new ArrayList<>();
        int ic2 = ic2(recipes, "ic2.TileEntityMacerator", MachineRecipe.Macerator::new)
                + ic2(recipes, "ic2.TileEntityExtractor", MachineRecipe.Extractor::new)
                + ic2(recipes, "ic2.TileEntityCompressor", MachineRecipe.Compressor::new);
        int aether = aether(recipes, "com.matthewperiut.aether.blockentity.block.BlockEntityEnchanter", "enchantments", "enchant",
                stack("com.matthewperiut.aether.item.AetherItems", "AmbrosiumShard"), MachineRecipe.Enchanter::new)
                + aether(recipes, "com.matthewperiut.aether.blockentity.block.BlockEntityFreezer", "frozen", "frozen",
                stack("com.matthewperiut.aether.block.AetherBlocks", "Icestone"), MachineRecipe.Freezer::new);
        if (ic2 > 0) {
            registry.addRecipeCategories(
                    new MachineCategory(MACERATOR, "Macerator", "/IC2sprites/GUIMacerator.png", 1, 20, 18),
                    new MachineCategory(EXTRACTOR, "Extractor", "/IC2sprites/GUIExtractor.png", 1, 20, 18),
                    new MachineCategory(COMPRESSOR, "Compressor", "/IC2sprites/GUICompressor.png", 1, 20, 18));
            registry.addRecipeHandlers(
                    new MachineHandler<>(MachineRecipe.Macerator.class, MACERATOR),
                    new MachineHandler<>(MachineRecipe.Extractor.class, EXTRACTOR),
                    new MachineHandler<>(MachineRecipe.Compressor.class, COMPRESSOR));
            clickArea(registry, "ic2.GuiMacerator", 79, 34, MACERATOR);
            clickArea(registry, "ic2.GuiExtractor", 79, 34, EXTRACTOR);
            clickArea(registry, "ic2.GuiCompressor", 79, 34, COMPRESSOR);
        }
        if (aether > 0) {
            String gui = "/assets/aether/stationapi/textures/gui/enchanter.png";
            registry.addRecipeCategories(
                    new MachineCategory(ENCHANTER, "Enchanter", gui, 2, 19, 19),
                    new MachineCategory(FREEZER, "Freezer", gui, 2, 19, 19));
            registry.addRecipeHandlers(
                    new MachineHandler<>(MachineRecipe.Enchanter.class, ENCHANTER),
                    new MachineHandler<>(MachineRecipe.Freezer.class, FREEZER));
            clickArea(registry, "com.matthewperiut.aether.client.gui.GuiEnchanter", 79, 35, ENCHANTER);
            clickArea(registry, "com.matthewperiut.aether.client.gui.GuiFreezer", 79, 35, FREEZER);
        }
        registry.addRecipes(recipes);
        // client only: a server just carries out the moves the client's "+" asks for (Always More Items' packet)
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) transfers(registry);
        LOG.info("Recipe viewer: {} IndustrialCraft machine recipes, {} Aether Enchanter and Freezer recipes", ic2, aether);
    }

    /**
     * The "+" button (move the recipe's items into the screen you have open; Shift: as many sets as you have; Ctrl on
     * a crafting recipe: craft them too). Always More Items does the crafting table and furnace; these add your own
     * 2x2 inventory grid, BuildCraft's Autocrafting Table, IndustrialCraft's machines and furnaces, and the Aether's
     * Enchanter and Freezer. The slot numbers are each screen's own: input first, then the 36 inventory slots.
     */
    private static void transfers(ModRegistry registry) {
        RecipeTransferRegistry t = registry.getRecipeTransferRegistry();
        t.addRecipeTransferHandler(new PlayerCraftingTransfer());
        Class<? extends ScreenHandler> c;
        if ((c = screen("net.danygames2014.buildcraft.screen.handler.AutocraftingTableScreenHandler")) != null)
            t.addRecipeTransferHandler(c, VanillaRecipeCategoryUid.CRAFTING, 1, 9, 10, 36);
        if ((c = screen("ic2.ContainerElectricMachine")) != null) {
            t.addRecipeTransferHandler(new MachineTransfer(c, MACERATOR, 0, 1, 3, "ic2.TileEntityMacerator"));
            t.addRecipeTransferHandler(new MachineTransfer(c, EXTRACTOR, 0, 1, 3, "ic2.TileEntityExtractor"));
            t.addRecipeTransferHandler(new MachineTransfer(c, COMPRESSOR, 0, 1, 3, "ic2.TileEntityCompressor"));
            t.addRecipeTransferHandler(new MachineTransfer(c, VanillaRecipeCategoryUid.SMELTING, 0, 1, 3, "ic2.TileEntityElecFurnace"));
        }
        if ((c = screen("ic2.ContainerIronFurnace")) != null) {
            t.addRecipeTransferHandler(new MachineTransfer(c, VanillaRecipeCategoryUid.SMELTING, 0, 1, 3, null));
            t.addRecipeTransferHandler(new MachineTransfer(c, VanillaRecipeCategoryUid.FUEL, 1, 1, 3, null));
        }
        if ((c = screen("com.matthewperiut.aether.blockentity.container.ContainerEnchanter")) != null)
            t.addRecipeTransferHandler(new MachineTransfer(c, ENCHANTER, 0, 1, 3, null));
        if ((c = screen("com.matthewperiut.aether.blockentity.container.ContainerFreezer")) != null)
            t.addRecipeTransferHandler(new MachineTransfer(c, FREEZER, 0, 1, 3, null));
    }

    private static Class<? extends ScreenHandler> screen(String name) {
        try {
            Class<?> c = Class.forName(name);
            return ScreenHandler.class.isAssignableFrom(c) ? c.asSubclass(ScreenHandler.class) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** IndustrialCraft's machines: a static map from input item ID to output (any damage value of the input works). */
    private static int ic2(List<Object> out, String cls, BiFunction<ItemStack, ItemStack, MachineRecipe> make) {
        try {
            Map<?, ?> map = (Map<?, ?>) Class.forName(cls).getField("recipes").get(null);
            if (map == null) return 0;
            int n = 0;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                int id = (Integer) e.getKey();
                if (id < 0 || id >= Item.ITEMS.length || Item.ITEMS[id] == null || !(e.getValue() instanceof ItemStack result)) continue;
                out.add(make.apply(new ItemStack(id, 1, 0), result.copy()));
                n++;
            }
            return n;
        } catch (Throwable t) {
            LOG.info("Recipe viewer: no {} recipes ({})", cls, t.toString());
            return 0;
        }
    }

    /** The Aether's machines: a static list of {from, to, power needed} (power burns down one a tick). */
    private static int aether(List<Object> out, String cls, String listField, String prefix, ItemStack fuel, Maker make) {
        try {
            Field f = Class.forName(cls).getDeclaredField(listField);
            f.setAccessible(true);
            List<?> list = (List<?>) f.get(null);
            int n = 0;
            for (Object o : list) {
                Field from = o.getClass().getDeclaredField(prefix + "From"), to = o.getClass().getDeclaredField(prefix + "To"),
                        power = o.getClass().getDeclaredField(prefix + "PowerNeeded");
                from.setAccessible(true); to.setAccessible(true); power.setAccessible(true);
                ItemStack a = (ItemStack) from.get(o), b = (ItemStack) to.get(o);
                if (a == null || b == null) continue;
                int ticks = power.getInt(o);
                MachineRecipe m = make.make(a.copy(), b.copy(), String.format(java.util.Locale.ROOT, "%.1f s", ticks / 20f));
                m.fuel = fuel;
                out.add(m);
                n++;
            }
            return n;
        } catch (Throwable t) {
            LOG.info("Recipe viewer: no {} recipes ({})", cls, t.toString());
            return 0;
        }
    }

    /** A mod's item or block (a static field) as a stack, or null. */
    private static ItemStack stack(String cls, String field) {
        try {
            Object o = Class.forName(cls).getField(field).get(null);
            return o instanceof Item i ? new ItemStack(i) : o instanceof net.minecraft.block.Block b ? new ItemStack(b) : null;
        } catch (Throwable t) { return null; }
    }

    interface Maker { MachineRecipe make(ItemStack from, ItemStack to, String note); }

    /** Clicking the machine screen's arrow opens its recipes (the client's screens only). */
    @SuppressWarnings("unchecked")
    private static void clickArea(ModRegistry registry, String guiClass, int x, int y, String uid) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) return;
        try {
            Class<?> c = Class.forName(guiClass);
            if (HandledScreen.class.isAssignableFrom(c)) registry.addRecipeClickArea((Class<? extends HandledScreen>) c, x, y, 24, 17, uid);
        } catch (Throwable ignored) {}
    }
}
