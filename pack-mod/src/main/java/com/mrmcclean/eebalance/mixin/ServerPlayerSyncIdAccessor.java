package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.player.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ServerPlayerEntity.class)
public interface ServerPlayerSyncIdAccessor {
    @Accessor("screenHandlerSyncId")
    int eebalance$getScreenHandlerSyncId();

    @Invoker("incrementScreenHandlerSyncId")
    void eebalance$incrementScreenHandlerSyncId();
}
