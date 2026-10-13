package com.alexmcclellan.eebalance.power;

import net.danygames2014.buildcraft.Buildcraft;
import net.danygames2014.buildcraft.api.energy.IPowerEmitter;
import net.danygames2014.buildcraft.api.energy.IPowerReceptor;
import net.danygames2014.buildcraft.api.energy.PowerHandler;
import net.danygames2014.buildcraft.block.entity.pipe.PipeBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.modificationstation.stationapi.api.util.math.Direction;

/**
 * EU to MJ: takes EU from an IC2 storage block it touches and powers the BuildCraft machines and wooden kinesis pipes
 * beside it, as an engine would.
 */
public class EuToMjBlockEntity extends BlockEntity implements IPowerEmitter {
    private double mj; // converted, not yet delivered

    @Override
    public void tick() {
        if (world == null || world.isRemote) return;
        BlockEntity storage = Ic2Storage.next(world, x, y, z);
        if (storage != null) { // fill up from the EU
            int eu = (int) Math.min(Math.min(Ic2Storage.energy(storage), Converters.MAX_EU_PER_TICK), (Converters.BUFFER_MJ - mj) * Converters.EU_PER_MJ);
            if (eu > 0) { Ic2Storage.add(storage, -eu); mj += eu / Converters.EU_PER_MJ; }
        }
        for (Direction d : Direction.values()) { // and hand it out, an engine's way
            if (mj <= 0) break;
            BlockEntity t = world.getBlockEntity(x + d.getOffsetX(), y + d.getOffsetY(), z + d.getOffsetZ());
            if (t == null || t == storage) continue;
            double offer = Math.min(mj, Converters.MAX_MJ_PER_TICK);
            if (t instanceof PipeBlockEntity pipe) {
                if (pipe.behavior == Buildcraft.woodenPipeBehavior && pipe.transporter instanceof net.danygames2014.buildcraft.block.entity.pipe.transporter.EnergyPipeTransporter e)
                    mj -= Math.max(0, e.receiveEnergy(net.danygames2014.buildcraft.block.entity.pipe.ForgeDirection.fromDirection(d.getOpposite()), (float) offer));
                continue;
            }
            if (t instanceof IPowerReceptor r) {
                PowerHandler.PowerReceiver in = r.getPowerReceiver(d.getOpposite());
                if (in == null || offer < in.getMinEnergyReceived()) continue;
                mj -= Math.max(0, in.receiveEnergy(PowerHandler.Type.ENGINE, Math.min(offer, in.getMaxEnergyReceived()), d.getOpposite()));
            }
        }
        if (mj < 0) mj = 0;
    }

    @Override
    public boolean canEmitPowerFrom(Direction side) { return true; }

    public double storedMj() { return mj; }

    @Override
    public void readNbt(NbtCompound nbt) { super.readNbt(nbt); mj = nbt.getDouble("mj"); }

    @Override
    public void writeNbt(NbtCompound nbt) { super.writeNbt(nbt); nbt.putDouble("mj", mj); }
}
