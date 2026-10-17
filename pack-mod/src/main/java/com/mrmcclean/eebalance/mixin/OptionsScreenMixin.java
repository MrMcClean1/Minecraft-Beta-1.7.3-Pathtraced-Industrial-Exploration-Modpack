package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.EEBalance;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * "Equivalent Exchange: Normal" in Options, in the free spot beside Difficulty. Clicking it steps through the levels.
 * "Block Helper..." in the free row below opens Block Helper's own settings (the overlay's size, place and
 * transparency under "Configure aspect", and what it shows), which otherwise only a key on the number pad opens.
 */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
    private static final int BUTTON_ID = 3101, BLOCK_HELPER_ID = 3102, PACK_ID = 3103;
    private static final String BLOCK_HELPER_SCREEN = "mcp.mobius.waila.gui.screens.config.ScreenConfig";

    @Inject(method = "init", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    private void eebalance$addButton(CallbackInfo ci) {
        if (blockHelperScreen() != null)
            this.buttons.add(new ButtonWidget(BLOCK_HELPER_ID, this.width / 2 - 155, this.height / 6 + 72, 150, 20, "Block Helper..."));
        this.buttons.add(new ButtonWidget(PACK_ID, this.width / 2 + 5, this.height / 6 + 72, 150, 20, "Pack Options..."));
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
        if (button.active && button.id == PACK_ID) {
            this.minecraft.setScreen(new com.mrmcclean.eebalance.PackOptionsScreen((Screen) this));
            ci.cancel();
        }
        if (button.active && button.id == BLOCK_HELPER_ID) {
            try {
                Screen settings = (Screen) blockHelperScreen().getConstructors()[0].newInstance((Screen) this); // its Back comes here
                this.minecraft.setScreen(settings);
            } catch (Throwable t) {
                EEBalance.LOG.warn("Couldn't open Block Helper's settings: {}", t.toString());
            }
            ci.cancel();
        }
    }

    /** Block Helper's settings screen, if Block Helper is installed (a classic mod, so looked up by name). */
    private static Class<?> blockHelperScreen() {
        try { return Class.forName(BLOCK_HELPER_SCREEN, false, OptionsScreenMixin.class.getClassLoader()); } catch (Throwable t) { return null; }
    }
}
