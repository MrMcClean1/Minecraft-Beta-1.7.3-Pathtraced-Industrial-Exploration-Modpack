package com.mrmcclean.packtest.mixin;

import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A screen's own mouse click, for the qol part (a click as the game gets it, mods' handlers included). */
@Mixin(Screen.class)
public interface ScreenClickInvoker {
    @Invoker("mouseClicked")
    void packtest$mouseClicked(int x, int y, int button);
}
