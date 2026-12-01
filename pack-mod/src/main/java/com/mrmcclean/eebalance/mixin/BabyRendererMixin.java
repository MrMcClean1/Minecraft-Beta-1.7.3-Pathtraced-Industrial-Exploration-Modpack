package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pack fix for Animal Breeding: a baby is drawn with its grown-up kind's model, and a baby whose kind has no model
 * there (an animal from another mod) crashed the game when it came into view. Such a baby isn't drawn.
 */
@Pseudo
@Mixin(targets = "dev.gabrielkaszewski.animalbreeding.client.BabyEntityRenderer", remap = false)
public class BabyRendererMixin {
    @Inject(method = "method_822", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void eebalance$noModel(LivingEntity entity, double x, double y, double z, float yaw, float delta, CallbackInfo ci) {
        try {
            String adult = (String) entity.getClass().getField("adultClassName").get(entity);
            Object model = Class.forName("dev.gabrielkaszewski.animalbreeding.client.BabyModelRegistry")
                    .getMethod("getModel", String.class).invoke(null, adult);
            if (model == null) ci.cancel();
        } catch (Throwable t) { ci.cancel(); }
    }
}
