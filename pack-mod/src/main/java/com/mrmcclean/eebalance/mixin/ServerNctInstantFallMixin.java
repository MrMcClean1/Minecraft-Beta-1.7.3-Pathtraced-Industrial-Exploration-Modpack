package com.mrmcclean.eebalance.mixin;

import net.minecraft.block.SandBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pack fix for It's Not Copper Tools on servers: its falling blocks fall as an entity of its own that it never set up
 * for multiplayer (it gives clients a way to show its ash slime and huntsman, not that one), so the first one to fall
 * near a player crashed the server ("Don't know how to add class ... NCTFallingBlockEntity"), which then stopped and
 * every player timed out. On a dedicated server those blocks now drop straight to where they land, the way Beta's own
 * sand does when it falls instantly; NCT's fall code already does that when Beta's switch for it is on.
 */
@Pseudo
@Mixin(targets = "io.github.GlacialSkyfarer.notcoppertools.block.NCTFallingBlock", remap = false)
public class ServerNctInstantFallMixin {
    private static boolean eebalance$was;

    @Inject(method = "processFall", at = @At("HEAD"), remap = false, require = 0)
    private void eebalance$instantOn(CallbackInfo ci) {
        eebalance$was = SandBlock.fallInstantly;
        SandBlock.fallInstantly = true;
    }

    @Inject(method = "processFall", at = @At("RETURN"), remap = false, require = 0)
    private void eebalance$instantOff(CallbackInfo ci) {
        SandBlock.fallInstantly = eebalance$was;
    }
}
