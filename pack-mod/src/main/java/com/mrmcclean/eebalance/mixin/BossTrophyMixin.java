package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.endgame.EndGame;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** End game: an Aether boss drops its trophy when it dies. */
@Mixin(LivingEntity.class)
public abstract class BossTrophyMixin {
    @Inject(method = "onKilledBy", at = @At("HEAD"))
    private void eebalance$trophy(Entity adversary, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        EndGame.bossDied(self);
        com.mrmcclean.eebalance.endgame.Goals.onKill(adversary, self);
    }
}
