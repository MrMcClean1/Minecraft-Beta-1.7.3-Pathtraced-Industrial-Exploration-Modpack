package com.mrmcclean.packtest.mixin;

import com.mrmcclean.packtest.PackTest;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void packtest$tick(CallbackInfo ci) {
        PackTest.onTick((Minecraft) (Object) this);
    }

    /** Who closes the game, and why it crashed (Beta closes after a crash without a word in the log). */
    @Inject(method = "scheduleStop", at = @At("HEAD"))
    private void packtest$whoStops(CallbackInfo ci) {
        PackTest.LOG.info("The game was asked to close", new Throwable("here"));
    }
}
