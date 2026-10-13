package com.alexmcclellan.eebalance.mixin;

import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A world's queued lighting updates (the server watchdog reports how many). */
@Mixin(World.class)
public interface WorldLightingAccessor {
    @Accessor("lightingQueue")
    java.util.List<?> eebalance$lightingQueue();
}
