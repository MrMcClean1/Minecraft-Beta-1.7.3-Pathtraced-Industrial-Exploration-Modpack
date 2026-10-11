package com.alexmcclellan.eebalance.mixin.ami;

import net.glasslauncher.mods.alwaysmoreitems.gui.RecipeLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.ArrayList;
import java.util.List;

/** The "+" button's tooltip on crafting recipes also says what Ctrl does. */
@Mixin(targets = "net.glasslauncher.mods.alwaysmoreitems.gui.widget.RecipeTransferButton", remap = false)
public abstract class RecipeTransferButtonMixin {
    @Shadow(remap = false) private RecipeLayout recipeLayout;

    @ModifyArg(method = "method_1186", remap = false, index = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/glasslauncher/mods/alwaysmoreitems/gui/Tooltip;setTooltip(Ljava/util/List;II)V"))
    private List<Object> eebalance$ctrlHint(List<Object> lines) {
        if (recipeLayout == null || !"minecraft.crafting".equals(recipeLayout.getRecipeCategory().getUid())) return lines;
        List<Object> out = new ArrayList<>(lines);
        out.add("\u00a77Ctrl: craft it into your inventory (with Shift: all you can)");
        return out;
    }
}
