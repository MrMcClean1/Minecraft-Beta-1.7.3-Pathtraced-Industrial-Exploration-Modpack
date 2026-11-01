package com.mrmcclean.eebalance.bots.mixin;

import com.mrmcclean.eebalance.bots.BotTest;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class BotTestTickMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void classicbots$test(CallbackInfo ci) { if (BotTest.ON) BotTest.tick((Minecraft) (Object) this); }
}
