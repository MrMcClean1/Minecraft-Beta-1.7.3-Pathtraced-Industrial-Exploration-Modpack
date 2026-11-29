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
        World w = (World) (Object) this;
        Extras.worldTick(w);
        com.mrmcclean.eebalance.endgame.Goals.tick(w);
        com.mrmcclean.eebalance.server.SleepVote.tick(w);
        com.mrmcclean.eebalance.blocks.ChunkLoaders.tick(w);
        com.mrmcclean.eebalance.blocks.MachineKeep.tick(w);
        com.mrmcclean.eebalance.bots.BotKeep.tick(w);
        com.mrmcclean.eebalance.bots.Bots.serverJoinTick(w);
        com.mrmcclean.eebalance.bots.BotsStation.syncWorld(w);
    }

    @Inject(method = "spawnEntity", at = @At("HEAD"), cancellable = true)
    private void eebalance$blockDisabledMoCreatures(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        World self = (World) (Object) this;
        if (!self.isRemote && MoCreaturesMobs.isBlocked(entity)) {
            cir.setReturnValue(false);
        }
    }
}
