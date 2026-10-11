package com.alexmcclellan.eebalance.mixin.ami;

import com.alexmcclellan.eebalance.ami.AutoCraft;
import net.glasslauncher.mods.alwaysmoreitems.gui.RecipeLayout;
import net.glasslauncher.mods.alwaysmoreitems.transfer.RecipeTransferUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Ctrl on the "+" button of a crafting recipe: move the ingredients onto the grid, then craft them (AutoCraft). */
@Mixin(targets = "net.glasslauncher.mods.alwaysmoreitems.gui.screen.RecipesGui", remap = false)
public abstract class RecipesGuiMixin {
    @Redirect(method = "method_120", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/glasslauncher/mods/alwaysmoreitems/transfer/RecipeTransferUtil;transferRecipe(Lnet/glasslauncher/mods/alwaysmoreitems/gui/RecipeLayout;Lnet/minecraft/class_54;Z)Z"))
    private boolean eebalance$craftToo(RecipeLayout layout, PlayerEntity player, boolean max) {
        boolean moved = RecipeTransferUtil.transferRecipe(layout, player, max);
        boolean ctrl = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
        if (!ctrl || !"minecraft.crafting".equals(layout.getRecipeCategory().getUid())) return moved;
        Minecraft mc = (Minecraft) net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
        if (moved) { AutoCraft.schedule(mc); return true; }
        // ingredients missing: make them first from what you carry, then the recipe (closes the page when it starts)
        return AutoCraft.craftWithParts(mc, layout.getRecipeWrapper());
    }
}
