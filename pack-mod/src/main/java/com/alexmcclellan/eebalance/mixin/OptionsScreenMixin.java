package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.EEBalance;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Equivalent Exchange: Normal" in Options, in the free spot beside Difficulty. Clicking it steps through the levels. */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
    private static final int BUTTON_ID = 3101;

    @Inject(method = "init", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    private void eebalance$addButton(CallbackInfo ci) {
        if (!EEBalance.eeInstalled()) return;
        ButtonWidget b = new ButtonWidget(BUTTON_ID, this.width / 2 + 5, this.height / 6 + 48, 150, 20, EEBalance.buttonText());
        if (this.minecraft.world != null && this.minecraft.world.isRemote) { b.active = false; b.text = "Equivalent Exchange: server's"; }
        this.buttons.add(b);
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
    private void eebalance$click(ButtonWidget button, CallbackInfo ci) {
        if (button.active && button.id == BUTTON_ID) {
            EEBalance.cycle();
            button.text = EEBalance.buttonText();
            ci.cancel();
        }
    }
}
