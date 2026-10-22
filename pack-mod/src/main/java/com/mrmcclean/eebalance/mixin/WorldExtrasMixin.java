package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Extras;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The bonus chest of a new world (see Extras). */
@Mixin(World.class)
public class WorldExtrasMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void eebalance$bonusChest(CallbackInfo ci) {
        Extras.worldTick((World) (Object) this);
        com.mrmcclean.eebalance.endgame.Goals.tick((World) (Object) this);
        com.mrmcclean.eebalance.server.SleepVote.tick((World) (Object) this);
        com.mrmcclean.eebalance.blocks.ChunkLoaders.tick((World) (Object) this);
    }
}
