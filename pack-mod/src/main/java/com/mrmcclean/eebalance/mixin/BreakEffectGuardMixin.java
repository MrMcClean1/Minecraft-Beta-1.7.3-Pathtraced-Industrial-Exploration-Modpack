package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.BreakEffect;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A block break effect for a block that doesn't exist (sent Beta's way, by a server or a classic mod) never crashes. */
@Mixin(WorldRenderer.class)
public class BreakEffectGuardMixin {
    @ModifyVariable(method = "worldEvent", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int eebalance$safeBreakData(int data, PlayerEntity player, int event, int x, int y, int z, int original) {
        return event == 2001 ? BreakEffect.safe(data) : data;
    }
}
