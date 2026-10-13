package com.alexmcclellan.eebalance.ami;

import net.glasslauncher.mods.alwaysmoreitems.api.gui.AMIDrawable;
import net.glasslauncher.mods.alwaysmoreitems.api.gui.AnimatedDrawable;
import net.glasslauncher.mods.alwaysmoreitems.api.gui.GuiItemStackGroup;
import net.glasslauncher.mods.alwaysmoreitems.api.gui.RecipeLayout;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.RecipeCategory;
import net.glasslauncher.mods.alwaysmoreitems.api.recipe.RecipeWrapper;
import net.glasslauncher.mods.alwaysmoreitems.gui.DrawableHelper;
import net.minecraft.client.Minecraft;

import javax.annotation.Nonnull;

/**
 * A machine page drawn from the machine's own screen: the part around its input slot, progress arrow and output
 * slot, which IndustrialCraft and the Aether lay out the way Beta's furnace does (input 56,17; arrow 79,34; output
 * 116,35), so the slots sit where the player knows them from.
 */
final class MachineCategory implements RecipeCategory {
    private final String uid, title;
    private final AMIDrawable background;
    private final AnimatedDrawable arrow, power;
    private final int powerX, powerY, arrowY;

    /**
     * texture: the machine screen's image. Its power or flame icon (14 by 14 at 176,0) and progress arrow (24 by 16 at
     * 176,14) are drawn where that screen draws them: IndustrialCraft's energy at 56,36 and arrow at 79,34, the
     * Aether's flame at 57,35 and arrow at 79,35 (powerX/powerY/arrowY are those, less the page's 55,16 corner).
     */
    MachineCategory(String uid, String title, String texture, int powerX, int powerY, int arrowY) {
        this.uid = uid;
        this.title = title;
        this.powerX = powerX;
        this.powerY = powerY;
        this.arrowY = arrowY;
        this.background = DrawableHelper.createDrawable(texture, 55, 16, 82, 54);
        this.arrow = DrawableHelper.createAnimatedDrawable(DrawableHelper.createDrawable(texture, 176, 14, 24, 16), 200, AnimatedDrawable.StartDirection.LEFT, false);
        this.power = DrawableHelper.createAnimatedDrawable(DrawableHelper.createDrawable(texture, 176, 0, 14, 14), 300, AnimatedDrawable.StartDirection.TOP, true);
    }

    @Nonnull @Override public String getUid() { return uid; }
    @Nonnull @Override public String getTitle() { return title; }
    @Nonnull @Override public AMIDrawable getBackground() { return background; }
    @Override public void drawExtras(Minecraft minecraft) {}

    @Override
    public void drawAnimations(Minecraft minecraft) {
        power.draw(minecraft, powerX, powerY);
        arrow.draw(minecraft, 24, arrowY);
    }

    @Override
    public void setRecipe(@Nonnull RecipeLayout layout, @Nonnull RecipeWrapper wrapper) {
        GuiItemStackGroup stacks = layout.getItemStacks();
        stacks.init(0, true, 0, 0);
        stacks.init(1, false, 60, 18);
        if (wrapper instanceof MachineRecipe r) {
            stacks.set(0, r.input);
            stacks.set(1, r.output);
            if (r.fuel != null) {
                stacks.init(2, true, 0, 36);
                stacks.set(2, r.fuel);
            }
        }
    }
}
