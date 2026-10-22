package com.mrmcclean.eebalance.blocks;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * The pack's stronger solar panels, after Advanced Solar Panels: Advanced 8 EU/t by day and 1 at night, Hybrid 64 and
 * 8, Ultimate 512 and 64. Like IC2's own panel they need open sky above them and make the night rate in rain.
 * IC2's energy net can't be joined from outside (its interfaces aren't public), so a panel charges an IC2 storage
 * block it touches (BatBox, MFE, MFSU: put the panel on top of it), which sends the EU down its cables as usual.
 */
public class SolarPanelBlockEntity extends BlockEntity {
    public static final int[] DAY = {8, 64, 512}, NIGHT = {1, 8, 64};
    private static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    /** EU made in the last tick (0 when there's nowhere to put it). */
    public int lastOutput;

    public int tier() {
        Block b = world == null ? null : Block.BLOCKS[world.getBlockId(x, y, z)];
        return b instanceof SolarPanelBlock s ? s.tier : 0;
    }

    /** EU/t this panel makes right now. */
    public int rate() {
        if (world == null || world.dimension == null || world.dimension.hasCeiling) return 0;
        if (!world.hasSkyLight(x, y + 1, z)) return 0;
        boolean day = world.ambientDarkness < 4 && !world.isRaining();
        return day ? DAY[tier()] : NIGHT[tier()];
    }

    @Override
    public void tick() {
        lastOutput = 0;
        if (world == null || world.isRemote) return;
        int eu = rate();
        if (eu <= 0) return;
        for (int[] s : SIDES) {
            BlockEntity be = world.getBlockEntity(x + s[0], y + s[1], z + s[2]);
            Field[] f = be == null ? null : fields(be);
            if (f == null) continue;
            try {
                int energy = f[0].getInt(be), room = f[1].getInt(be) - energy;
                int n = Math.min(room, eu);
                if (n <= 0) continue;
                f[0].setInt(be, energy + n);
                be.markDirty();
                lastOutput += n;
                eu -= n;
                if (eu <= 0) return;
            } catch (Throwable ignored) {}
        }
    }

    private static final Map<Class<?>, Field[]> FIELDS = new HashMap<>();

    /** IC2's storage blocks (TileEntityElectricBlock): their public "energy" and "maxStorage", or null. */
    private static Field[] fields(BlockEntity be) {
        return FIELDS.computeIfAbsent(be.getClass(), c -> {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                if (!k.getSimpleName().equals("TileEntityElectricBlock")) continue;
                try { return new Field[]{k.getField("energy"), k.getField("maxStorage")}; } catch (Throwable ignored) {}
            }
            return null;
        });
    }
}
