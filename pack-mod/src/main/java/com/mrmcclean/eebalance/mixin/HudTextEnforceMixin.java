package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.HudText;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Re-enforces HudText.mode before HUD rendering so GlassConfigAPI server config sync on multiplayer join
 * cannot overwrite the player's saved "Top of screen" preference.
 */
@Mixin(value = InGameHud.class, priority = 900)
public abstract class HudTextEnforceMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void eebalance$enforceHudText(float tickDelta, boolean screenOpen, int mouseX, int mouseY, CallbackInfo ci) {
        HudText.enforce();
    }
}
