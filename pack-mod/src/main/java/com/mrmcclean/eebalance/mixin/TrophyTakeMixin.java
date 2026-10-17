package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.endgame.EndGame;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.CraftingResultSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** End game, boss trophies: taking a crafted end game piece uses up one trophy of its tier. */
@Mixin(CraftingResultSlot.class)
public abstract class TrophyTakeMixin {
    @Shadow private PlayerEntity player;

    @Inject(method = "onTakeItem", at = @At("HEAD"))
    private void eebalance$use(ItemStack stack, CallbackInfo ci) {
        if (!EndGame.bossTrophies || player == null || player.world == null || player.world.isRemote) return;
        int tier = EndGame.trophyFor(stack);
        if (tier >= 0) EndGame.useTrophy(player, tier);
    }
}
