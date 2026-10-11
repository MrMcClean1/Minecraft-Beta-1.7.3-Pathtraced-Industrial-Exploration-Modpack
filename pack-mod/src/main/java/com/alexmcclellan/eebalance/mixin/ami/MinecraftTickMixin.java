package com.alexmcclellan.eebalance.mixin.ami;

import com.alexmcclellan.eebalance.ami.AutoCraft;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each client tick: finish a Ctrl "+" craft once its ingredients are on the grid. */
@Mixin(Minecraft.class)
public abstract class MinecraftTickMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void eebalance$autoCraft(CallbackInfo ci) {
        AutoCraft.tick((Minecraft) (Object) this);
    }
}
