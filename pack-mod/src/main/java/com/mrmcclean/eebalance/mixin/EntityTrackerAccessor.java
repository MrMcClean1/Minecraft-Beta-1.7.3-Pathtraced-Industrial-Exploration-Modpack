package com.mrmcclean.eebalance.mixin;

import net.minecraft.server.entity.EntityTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** An entity tracker's entries (server.EntityAudit). Server only. */
@Mixin(EntityTracker.class)
public interface EntityTrackerAccessor {
    @Accessor("entries")
    java.util.Set<?> eebalance$entries();
}
