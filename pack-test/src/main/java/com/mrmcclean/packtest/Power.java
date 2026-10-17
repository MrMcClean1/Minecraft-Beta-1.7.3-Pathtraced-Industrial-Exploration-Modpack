package com.mrmcclean.packtest;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.modificationstation.stationapi.api.registry.BlockRegistry;
import net.modificationstation.stationapi.api.registry.ItemRegistry;
import net.modificationstation.stationapi.api.util.Identifier;

import static com.mrmcclean.packtest.PackTest.add;
import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;
import static com.mrmcclean.packtest.PackTest.waitTicks;

/**
 * The pack's EU/MJ converters: a full BatBox, the EU to MJ converter, (kinesis pipes,) the MJ to EU converter and an
 * empty BatBox in a row. EU must arrive in the second BatBox, no faster than 32 EU a tick, none made from nothing.
 */
final class Power {
    private Power() {}

    private static Object field(Object o, String name) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException ignored) {}
        throw new NoSuchFieldException(name);
    }

    private static void setEnergy(BlockEntity be, int eu) throws Exception {
        for (Class<?> c = be.getClass(); c != null; c = c.getSuperclass())
            try { c.getField("energy").setInt(be, eu); return; } catch (NoSuchFieldException ignored) {}
    }

    private static int energy(BlockEntity be) { try { return (Integer) field(be, "energy"); } catch (Exception e) { return -1; } }

    /** row: block ids to place along +x (0 = a BatBox); pipes are placed with their item, so they know which pipe they are. */
    static void run(Minecraft mc) {
        Block euToMj = BlockRegistry.INSTANCE.get(Identifier.of("eebalance:eu_to_mj_converter"));
        Block mjToEu = BlockRegistry.INSTANCE.get(Identifier.of("eebalance:mj_to_eu_converter"));
        if (!check(euToMj != null && mjToEu != null, "the converters are registered")) return;
        Block batBox;
        try { batBox = (Block) Class.forName("net.minecraft.mod_IC2", true, Power.class.getClassLoader()).getField("blockElectric").get(null); }
        catch (Throwable t) { note("IndustrialCraft 2 isn't installed: no EU side to test"); return; }
        check(converterRecipes(euToMj.id) && converterRecipes(mjToEu.id), "both converters have a crafting recipe");
        chain(mc, "next to each other", batBox, euToMj, mjToEu, new String[0]);
        chain(mc, "through 3 kinesis pipes (wooden, stone, stone)", batBox, euToMj, mjToEu,
                new String[]{"buildcraft:wooden_energy_pipe", "buildcraft:stone_energy_pipe", "buildcraft:stone_energy_pipe"});
    }

    private static boolean converterRecipes(int id) {
        for (Object r : net.minecraft.recipe.CraftingRecipeManager.getInstance().getRecipes()) {
            ItemStack out = ((net.minecraft.recipe.CraftingRecipe) r).getOutput();
            if (out != null && out.getItem() != null && out.getItem() instanceof net.minecraft.item.BlockItem && out.itemId == ((net.modificationstation.stationapi.api.block.StationFlatteningBlock) Block.BLOCKS[id]).asItem().id) return true;
        }
        return false;
    }

    private static void chain(Minecraft mc, String how, Block batBox, Block euToMj, Block mjToEu, String[] pipes) {
        int[] p = PackTest.spot(mc);
        int x0 = p[0], y = p[1], z = p[2] - 4, n = 4 + pipes.length; // (beside you, away from where the parts after this one build)
        int[] start = new int[2];
        int ticks = 100;
        add(m -> {
            m.world.setBlock(x0, y, z, batBox.id, 0);
            m.world.setBlock(x0 + 1, y, z, euToMj.id, 0);
            for (int i = 0; i < pipes.length; i++) {
                Item item = ItemRegistry.INSTANCE.get(Identifier.of(pipes[i]));
                m.world.setBlock(x0 + 2 + i, y - 1, z, 1, 0);
                if (item != null) item.useOnBlock(new ItemStack(item), m.player, m.world, x0 + 2 + i, y - 1, z, 1);
            }
            m.world.setBlock(x0 + 2 + pipes.length, y, z, mjToEu.id, 0);
            m.world.setBlock(x0 + 3 + pipes.length, y, z, batBox.id, 0);
            try {
                setEnergy(m.world.getBlockEntity(x0, y, z), 20000);
                setEnergy(m.world.getBlockEntity(x0 + 3 + pipes.length, y, z), 0);
            } catch (Exception e) { PackTest.fail("couldn't charge the BatBox: " + e); }
            start[0] = energy(m.world.getBlockEntity(x0, y, z));
            waitTicks(ticks);
        });
        add(m -> {
            int from = energy(m.world.getBlockEntity(x0, y, z)), to = energy(m.world.getBlockEntity(x0 + 3 + pipes.length, y, z));
            int sent = start[0] - from;
            double inside = 0;
            for (BlockEntity be : new BlockEntity[]{m.world.getBlockEntity(x0 + 1, y, z), m.world.getBlockEntity(x0 + 2 + pipes.length, y, z)})
                try { inside += (Double) be.getClass().getMethod("storedMj").invoke(be) * 2.5; } catch (Throwable ignored) {}
            StringBuilder row = new StringBuilder(how + ": in the row");
            for (int i = 0; i < n; i++) {
                int id = m.world.getBlockId(x0 + i, y, z);
                BlockEntity be = m.world.getBlockEntity(x0 + i, y, z);
                row.append(" | ").append(id == 0 ? "air" : Block.BLOCKS[id].getClass().getSimpleName());
                if (be instanceof net.danygames2014.buildcraft.block.entity.pipe.PipeBlockEntity pipe)
                    row.append(" ").append(pipe.behavior == null ? "no pipe kind" : pipe.behavior.getClass().getSimpleName()).append("/")
                            .append(pipe.transporter == null ? "none" : pipe.transporter.getClass().getSimpleName());
            }
            note(row.toString());
            note(how + ": the first BatBox gave " + sent + " EU, the second got " + to + " EU, " + String.format("%.1f", inside) + " EU still in the converters");
            check(to > 0, "EU to MJ to EU " + how + ": EU arrives in the second BatBox (" + to + " EU in " + ticks + " ticks)");
            check(sent <= 32 * (ticks + 2), "it takes no more than 32 EU a tick (" + sent + " in " + ticks + " ticks)");
            if (pipes.length == 0) check(Math.abs(sent - to - inside) <= 3, "nothing is made from nothing or lost: " + sent + " EU in, " + to + " out, " + String.format("%.1f", inside) + " held (2.5 EU = 1 MJ)");
            else check(to <= sent, "the pipes don't make power: " + to + " EU out of " + sent + " in (kinesis pipes lose some, as in BuildCraft)");
            for (int i = 0; i < n; i++) for (int dy = -1; dy <= 0; dy++) try { m.world.setBlockWithoutNotifyingNeighbors(x0 + i, y + dy, z, 0, 0); } catch (Throwable ignored) {}
        });
    }
}
