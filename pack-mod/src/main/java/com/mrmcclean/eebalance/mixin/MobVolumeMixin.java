package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Timber;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Mob volume (Options > Pack Options): every sound a mob makes (its calls, hurt and death sounds, footsteps) is
 * played through World.playSound with the mob as the source, here turned down. Players aren't mobs. Client only:
 * in multiplayer the game plays mob sounds itself too, so it works on servers as well.
 */
@Mixin(World.class)
public abstract class MobVolumeMixin {
    @ModifyVariable(method = "playSound(Lnet/minecraft/entity/Entity;Ljava/lang/String;FF)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float eebalance$mobVolume(float volume, Entity source) {
        if (Timber.mobVolume >= 1f || !(source instanceof LivingEntity) || source instanceof PlayerEntity) return volume;
        return volume * Timber.mobVolume;
    }
}
