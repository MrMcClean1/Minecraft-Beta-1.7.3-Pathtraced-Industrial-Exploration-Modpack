package com.alexmcclellan.eebalance.ami;

import net.glasslauncher.mods.alwaysmoreitems.api.gui.RecipeLayout;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.transfer.RecipeTransferError;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.transfer.RecipeTransferHandler;
import net.glasslauncher.mods.alwaysmoreitems.transfer.BasicRecipeTransferHandler;
import net.glasslauncher.mods.alwaysmoreitems.transfer.BasicRecipeTransferInfo;
import net.glasslauncher.mods.alwaysmoreitems.util.AlwaysMoreItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;

import javax.annotation.Nonnull;
import java.lang.reflect.Field;

/**
 * The "+" button for a machine's screen: moves the recipe's input into the machine's input slot. IndustrialCraft
 * uses one screen for all its single-input machines, so for those the machine behind it must be the recipe's
 * (tileClass); otherwise a Macerator's screen would take an Extractor recipe.
 */
final class MachineTransfer implements RecipeTransferHandler {
    private final BasicRecipeTransferHandler basic;
    private final String tileClass;
    private Field tileField;

    MachineTransfer(Class<? extends ScreenHandler> container, String uid, int recipeSlot, int recipeSlots, int invFirst, String tileClass) {
        this.basic = new BasicRecipeTransferHandler(new BasicRecipeTransferInfo(container, uid, recipeSlot, recipeSlots, invFirst, 36));
        this.tileClass = tileClass;
    }

    @Override public Class<? extends ScreenHandler> getContainerClass() { return basic.getContainerClass(); }
    @Override public String getRecipeCategoryUid() { return basic.getRecipeCategoryUid(); }

    @Override
    public RecipeTransferError transferRecipe(@Nonnull ScreenHandler container, @Nonnull RecipeLayout layout, @Nonnull PlayerEntity player, boolean max, boolean doTransfer) {
        if (tileClass != null && !machineIs(container)) return AlwaysMoreItems.getHelpers().recipeTransferHandlerHelper().createInternalError();
        return basic.transferRecipe(container, layout, player, max, doTransfer);
    }

    private boolean machineIs(ScreenHandler container) {
        try {
            if (tileField == null) tileField = container.getClass().getField("tileentity");
            Object tile = tileField.get(container);
            return tile != null && tile.getClass().getName().equals(tileClass);
        } catch (Throwable t) {
            return false;
        }
    }
}
