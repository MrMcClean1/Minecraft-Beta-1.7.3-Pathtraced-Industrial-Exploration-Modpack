package com.mrmcclean.eebalance.mixin;

import net.minecraft.network.packet.Packet;
import net.minecraft.server.entity.EntityTrackerEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The packet that tells players about a tracked entity (server.EntityAudit). Server only. */
@Mixin(EntityTrackerEntry.class)
public interface EntityTrackerEntryInvoker {
    @Invoker("createAddEntityPacket")
    Packet eebalance$createAddEntityPacket();
}
