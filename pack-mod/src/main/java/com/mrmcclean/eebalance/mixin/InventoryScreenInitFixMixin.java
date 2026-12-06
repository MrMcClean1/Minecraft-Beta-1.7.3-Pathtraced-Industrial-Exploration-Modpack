package com.mrmcclean.eebalance.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.screen.ScreenHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla InventoryScreen.init() clears buttons without calling super.init(), so if any screen closed without
 * resetting player.currentScreenHandler, opening the player inventory leaves currentScreenHandler stale.
 * Syncing currentScreenHandler = this.handler here guarantees player inventory clicks and close checks match.
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenInitFixMixin extends HandledScreen {
    protected InventoryScreenInitFixMixin(ScreenHandler handler) {
        super(handler);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void eebalance$syncPlayerScreenHandler(CallbackInfo ci) {
        if (this.minecraft != null && this.minecraft.player != null && this.handler != null) {
            this.minecraft.player.currentScreenHandler = this.handler;
        }
    }
}
