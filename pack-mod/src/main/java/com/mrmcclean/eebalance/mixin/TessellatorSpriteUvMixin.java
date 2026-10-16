package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.ConveyorUv;
import net.minecraft.client.render.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** See {@link ConveyorUv}: does nothing unless a MineFactory conveyor is being drawn. */
@Mixin(Tessellator.class)
public class TessellatorSpriteUvMixin {
    @ModifyVariable(method = "vertex(DDDDD)V", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private double eebalance$u(double u) { return ConveyorUv.u(u); }

    @ModifyVariable(method = "vertex(DDDDD)V", at = @At("HEAD"), ordinal = 4, argsOnly = true)
    private double eebalance$v(double v) { return ConveyorUv.v(v); }
}
