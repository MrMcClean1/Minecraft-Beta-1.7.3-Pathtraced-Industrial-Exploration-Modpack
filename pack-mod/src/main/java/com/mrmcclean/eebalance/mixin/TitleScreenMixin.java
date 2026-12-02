package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.EEBalance;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** By the title screen every mod has added its recipes: set EE's to the chosen difficulty before any world opens. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void eebalance$apply(CallbackInfo ci) {
        EEBalance.applyOnce();
        EEBalance.nameUnnamed();
        com.mrmcclean.eebalance.PackModFixes.quietBlockHelper();
        com.mrmcclean.eebalance.HudText.apply(); // the top of the screen: UniTweaks' version text, What Are You Scoring's score
        // the end game's messages in single player: your chat
        java.util.function.Consumer<String> chat = m -> {
            Object g = net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
            if (g instanceof net.minecraft.client.Minecraft mc && mc.inGameHud != null) mc.inGameHud.addChatMessage(m);
        };
        com.mrmcclean.eebalance.endgame.EndGame.tell = (p, m) -> chat.accept(m);
        com.mrmcclean.eebalance.endgame.EndGame.announce = m -> {}; // single player: you were already told
    }
}
