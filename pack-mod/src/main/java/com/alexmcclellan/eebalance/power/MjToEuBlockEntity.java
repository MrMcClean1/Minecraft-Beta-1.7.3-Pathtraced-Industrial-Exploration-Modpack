package com.alexmcclellan.eebalance.power;

import net.danygames2014.buildcraft.api.energy.IPowerReceptor;
import net.danygames2014.buildcraft.api.energy.PowerHandler;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.util.math.Direction;

/**
 * MJ to EU: a BuildCraft machine that engines and kinesis pipes power; it charges an IC2 storage block it touches,
 * which sends the EU on down IC2's cables.
 */
public class MjToEuBlockEntity extends BlockEntity implements IPowerReceptor {
    private final PowerHandler power = new PowerHandler(this, PowerHandler.Type.MACHINE);
    private double eu; // a fraction of an EU left over, so nothing is lost to rounding

    public MjToEuBlockEntity() {
        power.configure(1, Converters.MAX_MJ_PER_TICK, 1, Converters.BUFFER_MJ);
    }

    @Override
    public void tick() {
        if (world == null || world.isRemote) return;
        power.update();
        BlockEntity storage = Ic2Storage.next(world, x, y, z);
        if (storage == null) return;
        int room = Ic2Storage.room(storage);
        double want = Math.min(Converters.MAX_EU_PER_TICK, room) - eu;
        if (want > 0) eu += power.useEnergy(0, want / Converters.EU_PER_MJ, true) * Converters.EU_PER_MJ;
        int whole = (int) Math.min(Math.floor(eu), room);
        if (whole > 0) { Ic2Storage.add(storage, whole); eu -= whole; }
    }

    @Override
    public PowerHandler.PowerReceiver getPowerReceiver(Direction side) { return power.getPowerReceiver(); }

    @Override
    public void doWork(PowerHandler workProvider) {} // the work is done each tick, as room in the storage block allows

    @Override
    public World getWorld() { return world; }

    public double storedMj() { return power.getEnergyStored(); }

    @Override
    public void readNbt(NbtCompound nbt) { super.readNbt(nbt); power.readFromNBT(nbt); eu = nbt.getDouble("eu"); }

    @Override
    public void writeNbt(NbtCompound nbt) { super.writeNbt(nbt); power.writeToNBT(nbt); nbt.putDouble("eu", eu); }
}
