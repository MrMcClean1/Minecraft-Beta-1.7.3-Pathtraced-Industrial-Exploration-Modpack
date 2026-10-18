package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.InvTweaksButtons;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves Inventory Tweaks' sort buttons where the player dragged them (see InvTweaksButtons). */
@Mixin(HandledScreen.class)
public abstract class HandledScreenButtonsMixin extends Screen {
    @Inject(method = "render", at = @At("HEAD"))
    private void eebalance$sortButtons(int mouseX, int mouseY, float delta, CallbackInfo ci) {
        InvTweaksButtons.frame(this, this.buttons, mouseX, mouseY);
    }
}
