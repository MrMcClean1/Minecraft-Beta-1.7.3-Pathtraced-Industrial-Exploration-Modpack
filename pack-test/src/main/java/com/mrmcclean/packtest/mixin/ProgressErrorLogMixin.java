package com.mrmcclean.packtest.mixin;

import net.minecraft.client.render.ProgressRenderError;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Beta closes the game without a word when this is thrown: log where from. */
@Mixin(ProgressRenderError.class)
public class ProgressErrorLogMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void packtest$where(CallbackInfo ci) {
        com.mrmcclean.packtest.PackTest.LOG.error("ProgressRenderError (the game will close)", new Throwable("here"));
    }
}
