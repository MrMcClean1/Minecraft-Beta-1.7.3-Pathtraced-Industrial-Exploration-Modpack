package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.endgame.EndGame;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipeManager;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.WeakHashMap;

/**
 * End game, boss trophies: an end game machine or armour piece shows in the crafting result only while the player
 * carries the trophy it needs (TrophyTakeMixin uses it up). The player is found through the crafting screen's own
 * inventory slots. In multiplayer only the server decides (a client's own check could disagree with it).
 */
@Mixin(CraftingRecipeManager.class)
public abstract class TrophyCraftMixin {
    private static final WeakHashMap<PlayerEntity, Long> eebalance$told = new WeakHashMap<>();

    @Inject(method = "craft", at = @At("RETURN"), cancellable = true)
    private void eebalance$gate(CraftingInventory inv, CallbackInfoReturnable<ItemStack> cir) {
        if (!EndGame.bossTrophies) return;
        ItemStack out = cir.getReturnValue();
        int tier = EndGame.trophyFor(out);
        if (tier < 0) return;
        PlayerEntity p = eebalance$player(((CraftingInventoryAccessor) inv).eebalance$handler());
        if (p == null || p.world == null || p.world.isRemote || EndGame.hasTrophy(p, tier)) return;
        cir.setReturnValue(null);
        long now = System.currentTimeMillis();
        Long last = eebalance$told.get(p);
        if (last == null || now - last > 20000) {
            eebalance$told.put(p, now);
            EndGame.tell.accept(p, "§6End game: this needs a " + EndGame.TROPHY[tier] + " (from " + EndGame.BOSS[tier] + ") in your inventory");
        }
    }

    private static PlayerEntity eebalance$player(ScreenHandler h) {
        if (h == null) return null;
        for (Object o : h.slots)
            if (((SlotAccessor) o).eebalance$inventory() instanceof PlayerInventory pi) return pi.player;
        return null;
    }
}
