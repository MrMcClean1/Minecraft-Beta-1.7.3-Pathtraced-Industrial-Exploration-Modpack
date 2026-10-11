package com.alexmcclellan.packtest.mixin;

import com.alexmcclellan.packtest.PackTest;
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
}
