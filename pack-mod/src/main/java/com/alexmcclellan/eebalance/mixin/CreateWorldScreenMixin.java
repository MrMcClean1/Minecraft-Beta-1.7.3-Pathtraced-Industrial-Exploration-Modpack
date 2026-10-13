package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.Extras;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * "Bonus chest: ..." on the Create New World screen (top left, out of the way of Better World Options' layout):
 * clicking steps through Settings file (eebalance.properties), Off, Starter, Diamond kit and Survival kit.
 * The choice is for the world you create next.
 */
@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin extends Screen {
    private static final int BONUS_ID = 3103;

    @Inject(method = "init", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    private void eebalance$bonusButton(CallbackInfo ci) {
        Extras.newWorldPreset = 0;
        this.buttons.add(new ButtonWidget(BONUS_ID, 4, 4, 150, 20, eebalance$label()));
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
    private void eebalance$click(ButtonWidget button, CallbackInfo ci) {
        if (button.id != BONUS_ID) return;
        Extras.newWorldPreset = (Extras.newWorldPreset + 1) % Extras.PRESET_NAMES.length;
        button.text = eebalance$label();
        ci.cancel();
    }

    private static String eebalance$label() {
        return "Bonus chest: " + Extras.PRESET_NAMES[Extras.newWorldPreset];
    }
}
