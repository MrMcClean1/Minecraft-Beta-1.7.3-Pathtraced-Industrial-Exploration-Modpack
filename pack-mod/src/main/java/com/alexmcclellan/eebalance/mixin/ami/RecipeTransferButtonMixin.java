package com.alexmcclellan.eebalance.mixin.ami;

import com.alexmcclellan.eebalance.ami.AutoCraft;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.transfer.RecipeTransferError;
import net.glasslauncher.mods.alwaysmoreitems.gui.RecipeLayout;
import net.glasslauncher.mods.alwaysmoreitems.gui.Tooltip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * The "+" button on crafting recipes: its tooltip says what Ctrl does, and when ingredients are missing but can be
 * crafted from what you carry, the button stays clickable (Ctrl) and says how many crafts that takes.
 */
@Mixin(targets = "net.glasslauncher.mods.alwaysmoreitems.gui.widget.RecipeTransferButton", remap = false)
public abstract class RecipeTransferButtonMixin {
    @Shadow(remap = false) private RecipeLayout recipeLayout;
    @Shadow(remap = false) private RecipeTransferError recipeTransferError;
    @Unique private int eebalance$crafts;

    @Unique
    private boolean eebalance$crafting() {
        return recipeLayout != null && "minecraft.crafting".equals(recipeLayout.getRecipeCategory().getUid());
    }

    @ModifyArg(method = "method_1186", remap = false, index = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/glasslauncher/mods/alwaysmoreitems/gui/Tooltip;setTooltip(Ljava/util/List;II)V"))
    private List<Object> eebalance$ctrlHint(List<Object> lines) {
        if (!eebalance$crafting()) return lines;
        List<Object> out = new ArrayList<>(lines);
        out.add("\u00a77Ctrl: craft it into your inventory (with Shift: all you can)");
        return out;
    }

    /** Missing ingredients: can they be crafted from what you carry? Then Ctrl-click does that. */
    @Inject(method = "init", remap = false, at = @At("TAIL"))
    private void eebalance$canCraftParts(RecipeLayout layout, PlayerEntity player, CallbackInfo ci) {
        eebalance$crafts = 0;
        if (recipeTransferError == null || recipeTransferError.getType() != RecipeTransferError.Type.PLAYER || !eebalance$crafting()) return;
        Minecraft mc = (Minecraft) net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
        eebalance$crafts = AutoCraft.craftsNeeded(mc, layout.getRecipeWrapper());
        if (eebalance$crafts > 0) ((ButtonWidget) (Object) this).active = true;
    }

    @Inject(method = "method_1186", remap = false, at = @At(value = "INVOKE", remap = false, shift = At.Shift.AFTER,
            target = "Lnet/glasslauncher/mods/alwaysmoreitems/api/recipe/transfer/RecipeTransferError;showError(Lnet/minecraft/client/Minecraft;IIIILnet/glasslauncher/mods/alwaysmoreitems/gui/RecipeLayout;)V"))
    private void eebalance$partsHint(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        if (eebalance$crafts <= 0) return;
        List<Object> lines = new ArrayList<>();
        lines.add("Missing items you can craft from what you have");
        lines.add("\u00a77Ctrl-click: make them, then this (" + eebalance$crafts + " crafts)");
        Tooltip.INSTANCE.setTooltip(lines, mouseX, mouseY);
    }
}
