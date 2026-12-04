package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Extras;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Death chest (see Extras): the dying player's items go in a chest instead of scattering. Replaces the old Death Chest mod. */
@Mixin(PlayerInventory.class)
public abstract class DeathChestMixin {
    @Shadow public PlayerEntity player;

    @Inject(method = "dropInventory", at = @At("HEAD"), cancellable = true)
    private void eebalance$deathChest(CallbackInfo ci) {
        if (player != null) {
            com.mrmcclean.eebalance.endgame.HardcoreHall.recordDeath(player);
            if (Extras.deathChest(player)) ci.cancel();
        }
    }
}
