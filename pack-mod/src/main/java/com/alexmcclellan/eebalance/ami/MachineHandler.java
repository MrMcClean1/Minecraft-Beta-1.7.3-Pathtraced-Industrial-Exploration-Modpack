package com.alexmcclellan.eebalance.ami;

import net.glasslauncher.mods.alwaysmoreitems.api.recipe.RecipeHandler;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.RecipeWrapper;

import javax.annotation.Nonnull;

final class MachineHandler<T extends MachineRecipe> implements RecipeHandler<T> {
    private final Class<T> type;
    private final String uid;

    MachineHandler(Class<T> type, String uid) { this.type = type; this.uid = uid; }

    @Nonnull @Override public Class<T> getRecipeClass() { return type; }
    @Nonnull @Override public String getRecipeCategoryUid() { return uid; }
    @Nonnull @Override public RecipeWrapper getRecipeWrapper(@Nonnull T recipe) { return recipe; }
    @Override public boolean isRecipeValid(@Nonnull T recipe) { return recipe.input != null && recipe.output != null && recipe.output.getItem() != null && recipe.input.getItem() != null; }
}
