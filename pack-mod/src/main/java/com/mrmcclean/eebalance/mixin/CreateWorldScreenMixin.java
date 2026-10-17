package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.Extras;
import com.mrmcclean.eebalance.WorldAmountsScreen;
import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Create New World, top left (out of the way of Better World Options' layout): "Bonus chest: ..." steps through
 * Settings file (eebalance.properties), Off, Starter, Diamond kit and Survival kit; "World amounts..." opens
 * WorldAmountsScreen. Both are for the world you create next. Coming back from World amounts keeps the name and seed.
 */
@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin extends Screen {
    private static final int BONUS_ID = 3103, AMOUNTS_ID = 3104;
    @Shadow private TextFieldWidget worldNameField;
    @Shadow private TextFieldWidget seedField;
    @Unique private String eebalance$name, eebalance$seed;
    @Unique private boolean eebalance$back;

    @Inject(method = "init", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    private void eebalance$bonusButton(CallbackInfo ci) {
        if (eebalance$back) {
            eebalance$back = false;
            if (eebalance$name != null) worldNameField.setText(eebalance$name);
            if (eebalance$seed != null) seedField.setText(eebalance$seed);
        } else {
            Extras.newWorldPreset = 0;
            WorldGenAmounts.pending = null;
        }
        this.buttons.add(new ButtonWidget(BONUS_ID, 4, 4, 150, 20, eebalance$label()));
        this.buttons.add(new ButtonWidget(AMOUNTS_ID, 4, 28, 150, 20, "World amounts..."));
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
    private void eebalance$click(ButtonWidget button, CallbackInfo ci) {
        if (button.id == AMOUNTS_ID) {
            eebalance$name = worldNameField.getText();
            eebalance$seed = seedField.getText();
            eebalance$back = true;
            this.minecraft.setScreen(new WorldAmountsScreen((Screen) (Object) this));
            ci.cancel();
            return;
        }
        if (button.id != BONUS_ID) return;
        Extras.newWorldPreset = (Extras.newWorldPreset + 1) % Extras.PRESET_NAMES.length;
        button.text = eebalance$label();
        ci.cancel();
    }

    private static String eebalance$label() {
        return "Bonus chest: " + Extras.PRESET_NAMES[Extras.newWorldPreset];
    }
}
