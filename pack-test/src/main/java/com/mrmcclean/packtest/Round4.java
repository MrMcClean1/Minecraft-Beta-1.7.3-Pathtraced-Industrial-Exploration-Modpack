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
        try { // every goal names items that exist, and rewards that exist
            java.util.List<?> all = (java.util.List<?>) Class.forName("com.mrmcclean.eebalance.endgame.Goals").getField("ALL").get(null);
            java.util.List<String> bad = new java.util.ArrayList<>();
            java.util.Map<String, Integer> stages = new java.util.TreeMap<>();
            for (Object g : all) {
                String id = (String) g.getClass().getMethod("id").invoke(g);
                stages.merge((String) g.getClass().getMethod("stage").invoke(g), 1, Integer::sum);
                boolean any = false;
                for (String k : (String[]) g.getClass().getMethod("items").invoke(g)) if (find(k) != null) any = true;
                if (!any) bad.add(id + " (its items)");
                for (String r : ((String) g.getClass().getMethod("reward").invoke(g)).split(",")) {
                    String k = r.substring(0, r.lastIndexOf(':')).trim();
                    if (find(k) == null) bad.add(id + " (reward " + k + ")");
                }
            }
            check(bad.isEmpty(), "Goals: all " + all.size() + " name items and rewards that exist " + stages + (bad.isEmpty() ? "" : ", not: " + bad));
        } catch (Throwable t) { PackTest.fail("Goals list: " + t); }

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
            goals.getMethod("check", World.class, net.minecraft.entity.player.PlayerEntity.class).invoke(null, mc.world, mc.player); // the join catch-up runs here, with nothing carried
            { // catch-up: an iron pickaxe carried at join counts as already done, with its earlier steps, and no reward
                int[] ip = find("item.pickaxeIron");
                mc.player.inventory.main[5] = new ItemStack(ip[0], 1, 0);
                java.lang.reflect.Method cu = goals.getDeclaredMethod("catchUp", World.class, net.minecraft.entity.player.PlayerEntity.class, Map.class);
                cu.setAccessible(true);
                Map<String, Long> fresh = new java.util.LinkedHashMap<>();
                int n = (Integer) cu.invoke(null, mc.world, mc.player, fresh);
                check(n >= 4 && fresh.containsKey("table") && fresh.containsKey("iron") && fresh.containsKey("stonepick") && fresh.containsKey("ironpick"), "Goals: an iron pickaxe carried at join ticks off its earlier steps too (" + n + " found)");
                mc.player.inventory.main[5] = null;
            }
            mc.player.inventory.main[0] = new ItemStack(quarry[0], 1, Math.max(0, quarry[1]));
            goals.getMethod("check", World.class, net.minecraft.entity.player.PlayerEntity.class).invoke(null, mc.world, mc.player);
            Map<String, Long> reached = (Map<String, Long>) goals.getMethod("reached", World.class, String.class).invoke(null, mc.world, mc.player.name);
            int diamonds = find("item.emerald") == null ? -1 : count(mc, find("item.emerald")[0]);
            check(reached.containsKey("quarry") && diamonds == 0, "Goals: having a quarry reached its goal, no reward with rewards off (" + diamonds + " diamonds)");
            try { reached.remove("bronze"); } catch (UnsupportedOperationException ignored) {} // a world from an earlier run has it already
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
        if (types.contains("Flat")) types.add("Superflat"); // Flat with Better World Options' Superflat switch on: left as it is
        note("world types: " + types);
        Class<?> g;
        try { g = Class.forName("com.mrmcclean.eebalance.WorldGenAmounts"); } catch (Throwable t) { PackTest.fail("no world amounts"); return; }
        int[] ic2 = {-1, -1, -1, -1};
        String[] ic2Keys = {"blockOreCopper", "blockOreTin", "blockRubWood", "blockOreUran"};
        final Object st = storage;
        for (String type : types) {
            final int[][] c = new int[2][4]; // per amount: Beta's ores, IC2's ores, rubber wood, blocks under y 64
            final boolean[] opened = new boolean[2];
            final int[] leaves = new int[1];
            final java.util.Map<Integer, Integer> ids = new java.util.HashMap<>();
            for (int k = 0; k < 2; k++) {
                final int kk = k;
                String world = "PackTestType" + type.replaceAll("[^A-Za-z0-9]", "") + k;
                add(m -> {
                    deleteTree(new java.io.File(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toFile(), "saves/" + world));
                    try {
                        st.getClass().getMethod("setStringOptionValue", String.class, optionType, String.class).invoke(st, "WorldType", Enum.valueOf((Class) optionType, "GENERAL_OPTION"), type.equals("Superflat") ? "Flat" : type);
                        superflat(st, optionType, type.equals("Flat") || type.equals("Superflat") ? (Boolean) type.equals("Superflat") : null);
                        g.getField("pending").set(null, kk == 0 ? new float[]{1f, 1f, 1f, 1f, 1f} : new float[]{0f, 0f, 0f, 1f, 1f});
                    } catch (Throwable t) { note(type + ": " + t); }
                    m.startGame(world, world, 7317L);
                    m.setScreen(null);
                    waitTicks(100);
                });
                add(m -> {
                    if (m.world == null || m.player == null) { note(type + ": the world didn't open"); return; }
                    opened[kk] = true;
                    for (int i = 0; i < 4; i++) if (ic2[i] < 0) { // the block's number (StationAPI gives its item another)
                        ic2[i] = 0;
                        for (int id = 1; id < Block.BLOCKS.length; id++) if (Block.BLOCKS[id] != null && ("tile." + ic2Keys[i]).equals(Block.BLOCKS[id].getTranslationKey())) { ic2[i] = id; break; }
                    }
                    int px = (int) Math.floor(m.player.x) >> 4, pz = (int) Math.floor(m.player.z) >> 4;
                    int R = type.equals("Skylands") ? 5 : type.equals("Flat") || type.equals("Default") ? 6 : 2; // islands are far apart, rubber trees few: look wider
                    for (int cx = px - R - 1; cx <= px + R + 1; cx++) for (int cz = pz - R - 1; cz <= pz + R + 1; cz++) m.world.getBlockId(cx * 16, 64, cz * 16);
                    for (int cx = px - R; cx <= px + R; cx++) for (int cz = pz - R; cz <= pz + R; cz++)
                        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 1; y < 128; y++) {
                            int id = m.world.getBlockId(cx * 16 + x, y, cz * 16 + z);
                            if (id == 0) continue;
                            if (id == 14 || id == 15 || id == 16 || id == 21 || id == 56 || id == 73) c[kk][0]++;
                            else if (id == ic2[0] || id == ic2[1] || id == ic2[3]) c[kk][1]++;
                            else if (id == ic2[2]) c[kk][2]++;
                            if (y < 64) c[kk][3]++;
                            if (kk == 0) ids.merge(id, 1, Integer::sum);
                        }
                    if (kk == 0 && type.equals("Flat")) { // IC2 makes few rubber trees (forests and swamps): grow some here the way it does
                        int natural = c[0][2], planted = 0;
                        try {
                            Class<?> rt = null;
                            for (String n : new String[]{"ic2.WorldGenRubTree", "net.minecraft.WorldGenRubTree"}) try { rt = Class.forName(n); break; } catch (Throwable ignored) {}
                            Object tree = rt.getConstructor().newInstance();
                            java.lang.reflect.Method gen = Class.forName("com.mrmcclean.eebalance.WorldGenHook").getMethod("generate", Object.class, World.class, java.util.Random.class, int.class, int.class, int.class);
                            int sx = (int) Math.floor(m.player.x), sz = (int) Math.floor(m.player.z);
                            for (int i = 0; i < 6; i++) gen.invoke(null, tree, m.world, new java.util.Random(77 + i), sx + 8, 12, sz + 8);
                            for (int x = -24; x <= 40; x++) for (int z = -24; z <= 40; z++) for (int y = 40; y < 128; y++) if (m.world.getBlockId(sx + x, y, sz + z) == ic2[2]) planted++;
                        } catch (Throwable t) { note("Flat rubber trees: " + t); }
                        note("Flat: " + natural + " rubber wood grew by itself around spawn, " + planted + " after IC2's rubber tree generator ran at spawn");
                    }
                    if (kk == 0) for (var e : ids.entrySet()) { // Beta's leaves, or a mod's that grows Beta's trees with its own (It's Not Copper Tools)
                        net.minecraft.block.Block b = e.getKey() < net.minecraft.block.Block.BLOCKS.length ? net.minecraft.block.Block.BLOCKS[e.getKey()] : null;
                        if (e.getKey() == 18 || b != null && b.getClass().getSimpleName().contains("Leaves")) leaves[0] += e.getValue();
                    }
                    if (kk == 0) note(type + ": dungeons " + ids.getOrDefault(52, 0) + " in " + (2 * R + 1) * (2 * R + 1) + " chunks (one per "
                            + (ids.getOrDefault(52, 0) == 0 ? "-" : String.format("%.1f", (2 * R + 1) * (2 * R + 1) / (double) ids.getOrDefault(52, 0))) + " chunks), cactus " + ids.getOrDefault(81, 0));
                    if (kk == 0 && type.equals("Flat")) { // what Beta's decoration gives a world: ponds, sand, clay, lava, dungeons, cane
                        int[][] need = {{9, 8}, {11, 10}, {12, 12}, {82, 82}, {83, 83}, {52, 52}};
                        String[] nm = {"water", "lava", "sand", "clay", "sugar cane", "dungeon spawners"};
                        StringBuilder sb = new StringBuilder(); int miss = 0;
                        for (int i = 0; i < need.length; i++) {
                            int n = ids.getOrDefault(need[i][0], 0) + (need[i][1] != need[i][0] ? ids.getOrDefault(need[i][1], 0) : 0);
                            sb.append(nm[i]).append(' ').append(n).append(i < need.length - 1 ? ", " : "");
                            if (n == 0) miss++;
                        }
                        sb.append(", cactus ").append(ids.getOrDefault(81, 0)).append(", pumpkins ").append(ids.getOrDefault(86, 0)).append(", obsidian ").append(ids.getOrDefault(49, 0));
                        check(miss == 0, "Flat: Beta's ponds, lava, sand, clay, sugar cane and dungeons are there (" + sb + ")");
                    }
                    if (kk == 0) {
                        java.util.Map<String, Integer> bio = new java.util.TreeMap<>();
                        for (int cx = px - R; cx <= px + R; cx++) for (int cz = pz - R; cz <= pz + R; cz++)
                            bio.merge(m.world.method_1781().getBiome(cx * 16 + 8, cz * 16 + 8).name, 1, Integer::sum);
                        note(type + ": biomes (chunks) " + bio);
                    }
                    if (kk == 0) { // each kind of ore on its own: Beta's coal, iron, gold, diamond, redstone, lapis; IC2's copper, tin, uranium
                        int[] kinds = {16, 15, 14, 56, 73, 21, ic2[0], ic2[1], ic2[3]};
                        String[] names = {"coal", "iron", "gold", "diamond", "redstone", "lapis", "copper", "tin", "uranium"};
                        StringBuilder ores = new StringBuilder();
                        int missing = 0;
                        for (int i = 0; i < kinds.length; i++) {
                            int n = ids.getOrDefault(kinds[i], 0) + (kinds[i] == 73 ? ids.getOrDefault(74, 0) : 0);
                            ores.append(names[i]).append(' ').append(n).append(i < kinds.length - 1 ? ", " : "");
                            if (n == 0) missing++;
                        }
                        final int miss = missing; final String oreText = ores.toString();
                        boolean ground2 = c[0][3] > 20000 || type.equals("Skylands");
                                // Alpha, Infdev and Indev predate lapis (Beta 1.2): those generators make every other kind
                        boolean old = type.startsWith("Alpha") || type.contains("Infdev") || type.startsWith("Indev");
                        int missOk = old && oreText.contains("lapis 0,") ? miss - 1 : miss;
                        if (ground2) check(missOk == 0, type + ": every kind of ore is made" + (old ? " (lapis came in Beta 1.2)" : "") + " (" + oreText + ")");
                        else note(type + ": ores " + oreText);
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
                if (type.equals("Superflat")) note("Superflat: Better World Options decorates it itself (no caves), EE Balance leaves it alone");
                if (type.equals("Flat") || type.equals("Skylands")) check(c[0][2] > 0, type + ": IC2's rubber trees grow by themselves (" + c[0][2] + " rubber wood around spawn)");
                if (type.equals("Flat")) check(leaves[0] > 0, "Flat: Beta's trees grow (" + leaves[0] + " leaves around spawn, its own or a mod's)");
                boolean ground = c[0][3] > 20000 || type.equals("Skylands") && c[0][2] + c[0][0] + c[0][1] > 0; // Skylands: islands above y 64
                if (ground) check(c[0][0] > 0 && c[0][1] > 0, type + ": Beta's and IC2's ores are made (" + c[0][0] + ", " + c[0][1] + ")");
                if (ground) check(c[1][0] == 0 && c[1][1] == 0, type + ": world amounts at none: no ores (" + c[1][0] + ", " + c[1][1] + ")");
            });
        }
        add(m -> {
            try { st.getClass().getMethod("setStringOptionValue", String.class, optionType, String.class).invoke(st, "WorldType", Enum.valueOf((Class) optionType, "GENERAL_OPTION"), "Default"); g.getField("pending").set(null, null);
                  superflat(st, optionType, null); }
            catch (Throwable ignored) {}
        });
    }

    /** Breaking IC2's ores (copper, tin, uranium) sent out purple particles: the missing texture. Each one's particle sprite. */
    static void breakParticles(Minecraft mc) {
        add(m -> {
            String[] keys = {"tile.blockOreCopper", "tile.blockOreTin", "tile.blockOreUran", "tile.stone"};
            int x = PackTest.platX + 2, y = PackTest.PLAT_Y + 1, z = PackTest.platZ + 2;
            for (String k : keys) {
                int id = 0;
                for (int i = 1; i < Block.BLOCKS.length; i++) if (Block.BLOCKS[i] != null && k.equals(Block.BLOCKS[i].getTranslationKey())) { id = i; break; }
                if (id == 0) { note(k + ": not there"); continue; }
                m.world.setBlock(x, y, z, id);
                String sprite = "?";
                try {
                    net.minecraft.client.particle.BlockParticle bp = new net.minecraft.client.particle.BlockParticle(m.world, x + 0.5, y + 0.5, z + 0.5, 0, 0, 0, Block.BLOCKS[id], 0, 0);
                    bp.color(x, y, z); // where StationAPI swapped in the block model's sprite
                    for (Class<?> c = bp.getClass(); c != null && sprite.equals("?"); c = c.getSuperclass())
                        for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                            if (!f.getType().getSimpleName().equals("ArsenicDiggingParticle")) continue;
                            f.setAccessible(true);
                            Object adp = f.get(bp);
                            java.lang.reflect.Field tf = adp.getClass().getDeclaredField("texture");
                            tf.setAccessible(true);
                            Object spr = tf.get(adp);
                            Object contents = spr.getClass().getMethod("getContents").invoke(spr);
                            sprite = String.valueOf(contents.getClass().getMethod("getId").invoke(contents));
                        }
                } catch (Throwable t) { sprite = t.toString(); }
                check(!sprite.contains("missingno") && !sprite.equals("?") && !sprite.contains("Exception") && !sprite.contains("Error"), "Breaking " + Block.BLOCKS[id].getTranslatedName() + ": its particles use " + sprite);
            }
            m.world.setBlock(x, y, z, 0);
        });
        add(m -> { // the game atlas as the GPU has it, and which texture Beta binds for block bits
            try {
                var atlas = net.modificationstation.stationapi.api.client.StationRenderAPI.getBakedModelManager().getAtlas(net.modificationstation.stationapi.api.client.texture.atlas.Atlases.GAME_ATLAS_TEXTURE);
                java.nio.file.Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("packtest");
                atlas.save(atlas.getId(), dir);
                var spr = atlas.getSprite(net.modificationstation.stationapi.api.util.Identifier.of("mod_IC2:block/__IC2sprites__block_0.png_2_0"));
                note("game atlas " + atlas.getWidth() + "x" + atlas.getHeight() + " gl " + atlas.getGlId() + "; /terrain.png gl " + m.textureManager.getTextureId("/terrain.png")
                        + "; copper sprite at " + spr.getX() + "," + spr.getY() + " uv " + spr.getMinU() + "," + spr.getMinV() + " " + spr.getContents().getId());
            } catch (Throwable t) { note("atlas: " + t); }
        });
        // what you see: copper ore in front of you, its bits flying while a screenshot is taken
        for (String vk : new String[]{"tile.blockOreCopper", "tile.oreCoal"}) add(m -> {
            int id = 0;
            for (int i = 1; i < Block.BLOCKS.length; i++) if (Block.BLOCKS[i] != null && vk.equals(Block.BLOCKS[i].getTranslationKey())) { id = i; break; }
            if (id == 0) return;
            int x = (int) Math.floor(m.player.x), y = (int) Math.floor(m.player.boundingBox.minY) + 1, z = (int) Math.floor(m.player.z) + 2;
            m.world.setBlock(x, y, z, id);
            // hitting it: the bits go into Beta's own list (drawn from the game's atlas), not Forge's list for blocks
            // with their own texture sheet (drawn with that sheet bound: the missing texture, purple)
            try {
                java.util.List<?>[] lists = null;
                for (java.lang.reflect.Field f : m.particleManager.getClass().getDeclaredFields())
                    if (f.getType() == java.util.List[].class) { f.setAccessible(true); lists = (java.util.List<?>[]) f.get(m.particleManager); }
                int before = lists[1].size();
                for (int k = 0; k < 5; k++) m.particleManager.addBlockBreakingParticles(x, y, z, 2);
                int after = lists[1].size();
                Object last = lists[1].get(after - 1);
                StringBuilder sb = new StringBuilder(last.getClass().getSimpleName());
                for (Class<?> c = last.getClass(); c != null; c = c.getSuperclass())
                    for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                        f.setAccessible(true);
                        Object v = java.lang.reflect.Modifier.isStatic(f.getModifiers()) ? null : f.get(last);
                        if (v == null) continue;
                        if (f.getType().getSimpleName().equals("ArsenicDiggingParticle")) {
                            java.lang.reflect.Field tf = v.getClass().getDeclaredField("texture"); tf.setAccessible(true);
                            Object spr = tf.get(v);
                            sb.append(" sprite=").append(spr);
                        } else if (f.getType() == int.class || f.getType() == float.class) sb.append(' ').append(f.getName()).append('=').append(v);
                    }
                note(vk + " bit: " + sb);
                int b2 = lists[1].size();
                m.particleManager.addBlockBreakParticles(x, y, z, id, 0);
                check(lists[1].size() - b2 == 64, "Breaking " + vk + ": its 64 bits are drawn with the game's atlas (" + (lists[1].size() - b2) + " of 64)");
                check(after - before == 5, "Hitting " + vk + ": its 5 bits are drawn with the game's atlas, as other blocks' (" + (after - before) + " of 5)");
            } catch (Throwable t) { PackTest.fail("particle lists: " + t); }
            m.player.setPositionAndAngles(x + 0.5, m.player.y, z - 1.5, 0f, 0f);
            waitTicks(10);
            Input.request("shot particles-" + vk.substring(5));
            java.util.Random r = new java.util.Random(1);
            for (int t = 0; t < 80 && Input.pending(); t++) {
                for (int k = 0; k < 6; k++) m.particleManager.addBlockBreakingParticles(x, y, z, 2); // hitting it, as Beta does
                if (t % 10 == 0) m.particleManager.addBlockBreakParticles(x, y, z, id, 0); // and breaking it
                waitTicks(1);
            }
            m.world.setBlock(x, y, z, 0);
        });
    }

    /** Better World Options' Superflat switch (Flat worlds only; null: no such option, for the other world types). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void superflat(Object st, Class<?> optionType, Boolean on) {
        try {
            Object wt = Enum.valueOf((Class) optionType, "WORLD_TYPE_OPTION");
            if (on != null) st.getClass().getMethod("setBooleanOptionValue", String.class, optionType, boolean.class).invoke(st, "Superflat", wt, on);
            else ((java.util.Map<String, ?>) st.getClass().getMethod("getOptionsMap", optionType).invoke(st, wt)).remove("Superflat");
        } catch (Throwable ignored) {}
    }

    /** The path tracer's Quality levels (Very Low .. Very High, Custom) and Auto, which picks one by the frame rate. */
    private static boolean qualityWasOn;
    private static float[] qualityWas;

    static void quality(Minecraft mc) {
        add(m -> {
            try {
                Class<?> q = Class.forName("com.mrmcclean.betapt.render.Quality");
                Object pt = Class.forName("com.mrmcclean.betapt.render.PathTracer").getField("INSTANCE").get(null);
                StringBuilder sb = new StringBuilder(); boolean ok = true;
                for (Object lv : q.getEnumConstants()) {
                    q.getMethod("apply", pt.getClass()).invoke(lv, pt);
                    Object back = q.getMethod("of", pt.getClass()).invoke(null, pt);
                    ok &= back == lv;
                    sb.append(q.getField("label").get(lv)).append(back == lv ? " ok" : " -> " + back).append(", ");
                }
                pt.getClass().getField("bounces").setInt(pt, 3);
                boolean custom = q.getMethod("of", pt.getClass()).invoke(null, pt) == null;
                check(ok && custom, "Quality: each level sets and reads back (" + sb + "a setting changed by hand is Custom: " + custom + ")");
                qualityWasOn = pt.getClass().getField("enabled").getBoolean(pt);
                qualityWas = new float[]{pt.getClass().getField("renderScale").getFloat(pt), pt.getClass().getField("traceDistance").getInt(pt)};
                pt.getClass().getField("enabled").setBoolean(pt, true); // Auto needs the path tracer on (an earlier part may have left Beta's renderer on)
                q.getMethod("startAuto", pt.getClass()).invoke(null, pt);
            } catch (Throwable t) { PackTest.fail("Quality: " + t); }
            waitTicks(20);
        });
        add(m -> {
            try { m.setScreen((net.minecraft.client.gui.screen.Screen) Class.forName("com.mrmcclean.betapt.gui.PathTracerOptionsScreen").getConstructor(net.minecraft.client.gui.screen.Screen.class).newInstance((Object) null)); }
            catch (Throwable t) { PackTest.fail("PathTracerOptionsScreen: " + t); }
            waitTicks(10);
        });
        add(m -> NewMods.saveFrame(m, "screen-pathtracer"));
        add(m -> {
            try { m.setScreen((net.minecraft.client.gui.screen.Screen) Class.forName("com.mrmcclean.betapt.gui.EffectsScreen").getConstructor(net.minecraft.client.gui.screen.Screen.class).newInstance((Object) null)); }
            catch (Throwable t) { PackTest.fail("EffectsScreen: " + t); }
            waitTicks(10);
        });
        add(m -> NewMods.saveFrame(m, "screen-effects"));
        add(m -> { m.setScreen(null); waitTicks(1200); }); // Auto: up to five levels of about 4 seconds each (slow here)
        add(m -> {
            try {
                Class<?> q = Class.forName("com.mrmcclean.betapt.render.Quality");
                boolean running = (Boolean) q.getMethod("autoRunning").invoke(null);
                String res = (String) q.getMethod("lastResult").invoke(null);
                check(!running && !res.isEmpty() && !res.equals("testing"), "Quality Auto picked a level by the frame rate (" + res + ")");
                // as it was before (the parts after this one run with Beta's renderer when the tracer was off)
                Object pt = Class.forName("com.mrmcclean.betapt.render.PathTracer").getField("INSTANCE").get(null);
                if (running) q.getMethod("cancelAuto").invoke(null);
                pt.getClass().getField("enabled").setBoolean(pt, qualityWasOn);
                if (qualityWas != null) { pt.getClass().getField("renderScale").setFloat(pt, qualityWas[0]); pt.getClass().getField("traceDistance").setInt(pt, (int) qualityWas[1]); }
            } catch (Throwable t) { PackTest.fail("Quality Auto: " + t); }
        });
    }

    static void deleteWorld(String name) { deleteTree(new java.io.File(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toFile(), "saves/" + name)); }

    private static void deleteTree(java.io.File f) {
        java.io.File[] in = f.listFiles();
        if (in != null) for (java.io.File c : in) deleteTree(c);
        f.delete();
    }
}
