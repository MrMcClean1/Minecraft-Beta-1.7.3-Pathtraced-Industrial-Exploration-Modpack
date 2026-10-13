package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.server.Factions;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** On a server with factions: explosions (creepers, TNT) don't break blocks in claimed land. */
@Mixin(Explosion.class)
public abstract class ExplosionClaimsMixin {
    @Shadow private World world;
    @Shadow public Set<BlockPos> damagedBlocks;

    @Inject(method = "explode", at = @At("TAIL"))
    private void eebalance$spareClaims(CallbackInfo ci) {
        if (!Factions.enabled || world == null || world.dimension == null) return;
        int dim = world.dimension.id;
        damagedBlocks.removeIf(p -> !Factions.explosionMayBreak(dim, p.x, p.z));
    }
}
