package com.mrmcclean.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipeManager;
import net.minecraft.recipe.ShapelessRecipe;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/** The end game options (EE Balance): boss trophies, goals and their rewards, Twilight treasure, world amount presets. */
final class Round4 {
    private Round4() {}

    private static Class<?> eg() throws ClassNotFoundException { return Class.forName("com.mrmcclean.eebalance.endgame.EndGame"); }
    private static void set(String f, boolean v) { try { eg().getField(f).setBoolean(null, v); } catch (Throwable t) { note("EndGame." + f + ": " + t); } }
    private static boolean get(String f) { try { return eg().getField(f).getBoolean(null); } catch (Throwable t) { return false; } }
    private static int[] find(String key) { try { return (int[]) eg().getMethod("find", String.class).invoke(null, key); } catch (Throwable t) { return null; } }
    private static int trophy(int tier) { try { return (Integer) eg().getMethod("trophyItem", int.class).invoke(null, tier); } catch (Throwable t) { return -1; } }

    private static int count(Minecraft mc, int id) {
        int n = 0;
        for (ItemStack s : mc.player.inventory.main) if (s != null && s.itemId == id) n += s.count;
        return n;
    }

    @SuppressWarnings("unchecked")
    static void endGame(Minecraft mc) {
        boolean[] was = {get("bossTrophies"), get("goals"), get("goalRewards"), get("twilightTreasure")};
        int[] quarry = find("tile.buildcraft.quarry");
        int bronze = trophy(0), silver = trophy(1), gold = trophy(2);
        check(bronze > 0 && silver > 0 && gold > 0, "End game: the three boss trophies are items (" + bronze + ", " + silver + ", " + gold + ")");
        if (quarry == null) { PackTest.fail("no BuildCraft quarry"); return; }

        // 1. boss trophies: a quarry (from a test recipe: one dirt) needs a bronze trophy, and uses it up
        List<Object> recipes = CraftingRecipeManager.getInstance().getRecipes();
        ShapelessRecipe test = new ShapelessRecipe(new ItemStack(quarry[0], 1, Math.max(0, quarry[1])), new ArrayList<>(List.of(new ItemStack(Block.DIRT))));
        recipes.add(0, test);
        try {
            for (int i = 0; i < mc.player.inventory.main.length; i++) mc.player.inventory.main[i] = null;
            CraftingScreenHandler h = new CraftingScreenHandler(mc.player.inventory, mc.world, 0, 64, 0);
            h.input.setStack(0, new ItemStack(Block.DIRT));
            set("bossTrophies", false);
            ItemStack off = CraftingRecipeManager.getInstance().craft(h.input);
            set("bossTrophies", true);
            ItemStack none = CraftingRecipeManager.getInstance().craft(h.input);
            mc.player.inventory.main[5] = new ItemStack(bronze, 1, 0);
            ItemStack with = CraftingRecipeManager.getInstance().craft(h.input);
            if (with != null) ((Slot) h.slots.get(0)).onTakeItem(with);
            check(off != null && none == null && with != null && count(mc, bronze) == 0,
                    "Boss trophies: a quarry crafts with the option off (" + (off != null) + "), not without a bronze trophy (" + (none == null)
                            + "), with one (" + (with != null) + "), and taking it uses the trophy up (" + count(mc, bronze) + " left)");
        } finally {
            recipes.remove(test);
        }

        // 2. a boss drops its trophy: the Slider
        try {
            Entity slider = net.minecraft.entity.EntityRegistry.create("aether:Slider", mc.world);
            if (slider == null) slider = net.minecraft.entity.EntityRegistry.create("Slider", mc.world);
            if (slider == null) note("no Slider to test");
            else {
                try { slider.getClass().getMethod("setBoss", boolean.class).invoke(slider, true); } catch (Throwable ignored) {}
                slider.setPositionAndAngles(mc.player.x + 3, mc.player.y, mc.player.z, 0, 0);
                mc.world.spawnEntity(slider);
                ((LivingEntity) slider).onKilledBy(mc.player);
                int got = 0;
                for (Object o : mc.world.entities) if (o instanceof ItemEntity it && !it.dead && it.stack != null && it.stack.itemId == bronze) { got++; it.markDead(); }
                slider.markDead();
                check(got > 0, "Boss trophies: the Slider dropped a Bronze Boss Trophy");
            }
        } catch (Throwable t) { PackTest.fail("Slider: " + t); }

        // 3. goals: having a quarry reaches "Dig without digging"; rewards only when goal rewards are on (off by default)
        try {
            Class<?> goals = Class.forName("com.mrmcclean.eebalance.endgame.Goals");
            check(!was[2], "Goal rewards are off by default");
            set("goals", true); set("goalRewards", false);
            for (int i = 0; i < mc.player.inventory.main.length; i++) mc.player.inventory.main[i] = null;
            mc.player.inventory.main[0] = new ItemStack(quarry[0], 1, Math.max(0, quarry[1]));
            goals.getMethod("check", World.class, net.minecraft.entity.player.PlayerEntity.class).invoke(null, mc.world, mc.player);
            Map<String, Long> reached = (Map<String, Long>) goals.getMethod("reached", World.class, String.class).invoke(null, mc.world, mc.player.name);
            int diamonds = find("item.emerald") == null ? -1 : count(mc, find("item.emerald")[0]);
            check(reached.containsKey("quarry") && diamonds == 0, "Goals: having a quarry reached its goal, no reward with rewards off (" + diamonds + " diamonds)");
            mc.player.inventory.main[1] = new ItemStack(bronze, 1, 0);
            set("goalRewards", true);
            goals.getMethod("check", World.class, net.minecraft.entity.player.PlayerEntity.class).invoke(null, mc.world, mc.player);
            int d2 = count(mc, find("item.emerald")[0]);
            check(reached.containsKey("bronze") && d2 == 3, "Goals: a bronze trophy reached \"Beat the Slider\" and with rewards on gave its 3 diamonds (" + d2 + ")");
            java.io.File f = new java.io.File(((java.io.File) Class.forName("com.mrmcclean.eebalance.WorldGenAmounts").getMethod("file", World.class).invoke(null, mc.world)).getParentFile(), "eebalance-goals.dat");
            check(f.exists(), "Goals are kept with the world (" + f.getName() + ")");
        } catch (Throwable t) { PackTest.fail("goals: " + t); }
        for (int i = 0; i < mc.player.inventory.main.length; i++) mc.player.inventory.main[i] = null;

        // 4. Twilight treasure: a large hollow hill's chest gets its tier's loot
        try {
            Object hill = Class.forName("net.minecraft.TFGenHollowHill").getConstructor(int.class).newInstance(3);
            int x = PackTest.platX + 3, y = PackTest.PLAT_Y + 1, z = PackTest.platZ + 3;
            mc.world.setBlock(x, y, z, Block.CHEST.id);
            set("twilightTreasure", true);
            eg().getMethod("hollowHill", World.class, Object.class, int.class, int.class, int.class).invoke(null, mc.world, hill, x, y, z);
            int stacks = 0;
            if (mc.world.getBlockEntity(x, y, z) instanceof ChestBlockEntity c) for (int i = 0; i < c.size(); i++) if (c.getStack(i) != null) { stacks++; c.setStack(i, null); }
            PackTest.clear(mc.world, x, y, z);
            check(stacks >= 4, "Twilight treasure: a large hollow hill's chest got " + stacks + " stacks of treasure");
        } catch (Throwable t) { PackTest.fail("Twilight treasure: " + t); }

        // 5. world amount presets
        try {
            Class<?> w = Class.forName("com.mrmcclean.eebalance.WorldGenAmounts");
            float[] hc = (float[]) w.getMethod("preset", String.class).invoke(null, "hardcore");
            check(hc != null && hc[0] == 0.5f && hc[4] == 1.5f, "World amounts preset hardcore: ores 50%, mobs 150%");
        } catch (Throwable t) { PackTest.fail("presets: " + t); }

        set("bossTrophies", was[0]); set("goals", was[1]); set("goalRewards", was[2]); set("twilightTreasure", was[3]);
    }

    /** Pictures of the new screens (packtest/shots/screen-*.png), with the three trophies in your hotbar. */
    static void screens(Minecraft mc) {
        String[][] screens = {{"com.mrmcclean.eebalance.PackOptionsScreen", "screen-packoptions"}, {"com.mrmcclean.eebalance.EndGameScreen", "screen-endgame"}};
        for (String[] sc : screens) {
            add(m -> {
                for (int i = 0; i < 3; i++) m.player.inventory.main[i] = new ItemStack(trophy(i), 1, 0);
                try { m.setScreen((net.minecraft.client.gui.screen.Screen) Class.forName(sc[0]).getConstructor(net.minecraft.client.gui.screen.Screen.class).newInstance((Object) null)); }
                catch (Throwable t) { PackTest.fail(sc[0] + ": " + t); }
                waitTicks(10);
            });
            add(m -> NewMods.saveFrame(m, sc[1]));
        }
        add(m -> {
            try { m.setScreen((net.minecraft.client.gui.screen.Screen) Class.forName("com.mrmcclean.eebalance.WorldAmountsScreen").getConstructor(net.minecraft.client.gui.screen.Screen.class, World.class).newInstance(null, m.world)); }
            catch (Throwable t) { PackTest.fail("WorldAmountsScreen: " + t); }
            waitTicks(10);
        });
        add(m -> NewMods.saveFrame(m, "screen-worldamounts"));
        add(m -> { m.setScreen(null); waitTicks(5); });
        add(m -> { NewMods.saveFrame(m, "screen-hotbar"); check(true, "screens drawn (packtest/shots/screen-*.png)"); for (int i = 0; i < 3; i++) m.player.inventory.main[i] = null; });
    }

    /**
     * Every Better World Options world type (Default, Amplified, Skylands, Flat, Alpha, Infdev, Indev, MCPE...): a new
     * world of it at normal amounts and one at none. In each: the world opens, Beta's ores, IC2's ores and rubber trees
     * (the mods' world generation) are counted around spawn, and at none the ores are gone.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void worldTypes(Minecraft mc) {
        List<String> types = new ArrayList<>();
        Object storage;
        Class<?> optionType;
        try {
            for (Object e : (List<?>) Class.forName("com.itselix99.betterworldoptions.api.worldtype.WorldTypes").getMethod("getList").invoke(null)) {
                if (e.getClass().getField("isDimension").getBoolean(e)) continue;
                types.add((String) e.getClass().getField("name").get(e));
            }
            storage = Class.forName("com.itselix99.betterworldoptions.world.BWOWorldPropertiesStorage").getMethod("getInstance").invoke(null);
            optionType = Class.forName("com.itselix99.betterworldoptions.api.options.OptionType");
        } catch (Throwable t) { PackTest.fail("Better World Options isn't there: " + t); return; }
        String only = System.getProperty("packtest.worldTypes");
        if (only != null) types.removeIf(t -> !java.util.Arrays.asList(only.split(",")).contains(t));
        note("world types: " + types);
        Class<?> g;
        try { g = Class.forName("com.mrmcclean.eebalance.WorldGenAmounts"); } catch (Throwable t) { PackTest.fail("no world amounts"); return; }
        int[] ic2 = {-1, -1, -1};
        String[] ic2Keys = {"blockOreCopper", "blockOreTin", "blockRubWood"};
        final Object st = storage;
        for (String type : types) {
            final int[][] c = new int[2][4]; // per amount: Beta's ores, IC2's ores, rubber wood, blocks under y 64
            final boolean[] opened = new boolean[2];
            final java.util.Map<Integer, Integer> ids = new java.util.HashMap<>();
            for (int k = 0; k < 2; k++) {
                final int kk = k;
                String world = "PackTestType" + type.replaceAll("[^A-Za-z0-9]", "") + k;
                add(m -> {
                    deleteTree(new java.io.File(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toFile(), "saves/" + world));
                    try {
                        st.getClass().getMethod("setStringOptionValue", String.class, optionType, String.class).invoke(st, "WorldType", Enum.valueOf((Class) optionType, "GENERAL_OPTION"), type);
                        g.getField("pending").set(null, kk == 0 ? new float[]{1f, 1f, 1f, 1f, 1f} : new float[]{0f, 0f, 0f, 1f, 1f});
                    } catch (Throwable t) { note(type + ": " + t); }
                    m.startGame(world, world, 7317L);
                    m.setScreen(null);
                    waitTicks(100);
                });
                add(m -> {
                    if (m.world == null || m.player == null) { note(type + ": the world didn't open"); return; }
                    opened[kk] = true;
                    for (int i = 0; i < 3; i++) if (ic2[i] < 0) { // the block's number (StationAPI gives its item another)
                        ic2[i] = 0;
                        for (int id = 1; id < Block.BLOCKS.length; id++) if (Block.BLOCKS[id] != null && ("tile." + ic2Keys[i]).equals(Block.BLOCKS[id].getTranslationKey())) { ic2[i] = id; break; }
                    }
                    int px = (int) Math.floor(m.player.x) >> 4, pz = (int) Math.floor(m.player.z) >> 4;
                    int R = type.equals("Skylands") ? 5 : 2; // islands are far apart: look wider
                    for (int cx = px - R - 1; cx <= px + R + 1; cx++) for (int cz = pz - R - 1; cz <= pz + R + 1; cz++) m.world.getBlockId(cx * 16, 64, cz * 16);
                    for (int cx = px - R; cx <= px + R; cx++) for (int cz = pz - R; cz <= pz + R; cz++)
                        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 1; y < 128; y++) {
                            int id = m.world.getBlockId(cx * 16 + x, y, cz * 16 + z);
                            if (id == 0) continue;
                            if (id == 14 || id == 15 || id == 16 || id == 21 || id == 56 || id == 73) c[kk][0]++;
                            else if (id == ic2[0] || id == ic2[1]) c[kk][1]++;
                            else if (id == ic2[2]) c[kk][2]++;
                            if (y < 64) c[kk][3]++;
                            if (kk == 0) ids.merge(id, 1, Integer::sum);
                        }
                    if (kk == 0) {
                        StringBuilder col = new StringBuilder();
                        ids.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12).forEach(e -> col.append(e.getKey()).append('x').append(e.getValue()).append(' '));
                        int lo = 999, hi = -1;
                        for (int y = 0; y < 128; y++) if (m.world.getBlockId((int) Math.floor(m.player.x), y, (int) Math.floor(m.player.z)) == 1) { lo = Math.min(lo, y); hi = Math.max(hi, y); }
                        note(type + ": commonest blocks " + col + "; stone at spawn from y " + lo + " to " + hi);
                    }
                });
            }
            add(m -> {
                note(type + ": normal amounts: " + c[0][0] + " of Beta's ores, " + c[0][1] + " IC2 ores, " + c[0][2] + " rubber wood; none: "
                        + c[1][0] + " / " + c[1][1] + " / " + c[1][2] + " (" + c[0][3] + " blocks under y 64)");
                check(opened[0] && opened[1], type + ": opens");
                boolean ground = c[0][3] > 20000 || type.equals("Skylands") && c[0][2] + c[0][0] + c[0][1] > 0; // Skylands: islands above y 64
                if (ground) check(c[0][0] > 0 && c[0][1] > 0, type + ": Beta's and IC2's ores are made (" + c[0][0] + ", " + c[0][1] + ")");
                if (ground) check(c[1][0] == 0 && c[1][1] == 0, type + ": world amounts at none: no ores (" + c[1][0] + ", " + c[1][1] + ")");
            });
        }
        add(m -> {
            try { st.getClass().getMethod("setStringOptionValue", String.class, optionType, String.class).invoke(st, "WorldType", Enum.valueOf((Class) optionType, "GENERAL_OPTION"), "Default"); g.getField("pending").set(null, null); }
            catch (Throwable ignored) {}
        });
    }

    private static void deleteTree(java.io.File f) {
        java.io.File[] in = f.listFiles();
        if (in != null) for (java.io.File c : in) deleteTree(c);
        f.delete();
    }
}
