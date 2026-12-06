package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restores vanilla's currentScreenHandler = playerScreenHandler reset after closing a screen on the client.
 *
 * It's Not Copper Tools cancels PlayerEntity.closeHandledScreen(), which leaves ClientPlayerEntity.currentScreenHandler
 * stuck on the last closed GenericContainerScreenHandler. Because vanilla InventoryScreen.init() does not call
 * super.init(), opening and closing the player inventory afterward:
 * 1. Triggers UniTweaks' chest closing sound (checking currentScreenHandler instanceof GenericContainerScreenHandler).
 * 2. Breaks multiplayer click prediction in InventoryScreen (InteractionManager.clickSlot runs against the stale chest
 *    handler, causing the server to reject every click and send a full inventory resync).
 *
 * Injecting at TAIL runs after UniTweaks' HEAD check, so real chests still play their closing sound normally.
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientScreenCloseFixMixin extends PlayerEntity {
    protected ClientScreenCloseFixMixin(World world) {
        super(world);
    }

    @Inject(method = "closeHandledScreen", at = @At("TAIL"))
    private void eebalance$resetScreenHandlerOnClose(CallbackInfo ci) {
        if (this.playerScreenHandler != null) {
            this.currentScreenHandler = this.playerScreenHandler;
        }
    }
}
