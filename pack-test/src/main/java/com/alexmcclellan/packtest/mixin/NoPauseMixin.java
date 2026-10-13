package com.alexmcclellan.packtest.mixin;

import com.alexmcclellan.packtest.PackTest;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the tests run the game doesn't pause itself (a test display has no window manager to keep it focused);
 * -Dpacktest.noPause keeps it from pausing at all (when another test, like the path tracer's, drives the game).
 */
@Mixin(Minecraft.class)
public class NoPauseMixin {
    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void packtest$noPause(CallbackInfo ci) {
        if (PackTest.running() || System.getProperty("packtest.noPause") != null) ci.cancel();
    }
}
