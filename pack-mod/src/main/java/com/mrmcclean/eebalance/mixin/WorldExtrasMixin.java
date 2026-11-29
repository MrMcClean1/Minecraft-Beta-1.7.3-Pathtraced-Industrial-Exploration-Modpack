package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Extras;
import com.mrmcclean.eebalance.MoCreaturesMobs;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The bonus chest of a new world (see Extras) and live Mo' Creatures per-entity spawn toggles. */
@Mixin(World.class)
public class WorldExtrasMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void eebalance$bonusChest(CallbackInfo ci) {
        Extras.worldTick((World) (Object) this);
        com.mrmcclean.eebalance.endgame.Goals.tick((World) (Object) this);
        com.mrmcclean.eebalance.server.SleepVote.tick((World) (Object) this);
        com.mrmcclean.eebalance.blocks.ChunkLoaders.tick((World) (Object) this);
    }

    @Inject(method = "spawnEntity", at = @At("HEAD"), cancellable = true)
    private void eebalance$blockDisabledMoCreatures(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        World self = (World) (Object) this;
        if (!self.isRemote && MoCreaturesMobs.isBlocked(entity)) {
            cir.setReturnValue(false);
        }
    }
}
