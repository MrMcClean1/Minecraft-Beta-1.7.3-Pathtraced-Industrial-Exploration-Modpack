package com.mrmcclean.eebalance.mixin;

import net.minecraft.client.render.texture.DynamicTexture;
import net.modificationstation.stationapi.api.client.texture.atlas.Atlas;
import net.modificationstation.stationapi.api.client.texture.atlas.Atlases;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Pack fix for Apron (ModLoader under StationAPI): a classic mod's texture number from ModLoader.getUniqueSpriteIndex
 * is a negative placeholder (-2, -3, ...) that Apron maps to a real StationAPI sprite when the mod adds a texture for
 * it (ModLoader.addOverride). Animations added with ModLoader.addAnimation skipped that mapping and looked the
 * negative number up directly, which lands on terrain sprite 0: MineFactory Reloaded's moving conveyor and harvester
 * faces were painted over the grass block's top. Here the animation finds the sprite its number was mapped to.
 */
@Pseudo
@Mixin(targets = "io.github.fabriccompatibilitylayers.modloader.stapi.client.ClientModLoaderEvents", remap = false)
public class ApronAnimationSpriteMixin {
    @Inject(method = "textureEvent", at = @At("HEAD"), remap = false, require = 0)
    private static void eebalance$mineFactory(CallbackInfo ci) {
        com.mrmcclean.eebalance.PackModFixes.mineFactoryAnimations();
    }

    @Inject(method = "getSpriteFromTexture", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void eebalance$mappedSprite(DynamicTexture tex, CallbackInfoReturnable<Atlas.Sprite> cir) {
        if (tex.sprite >= 0) return;
        try {
            @SuppressWarnings("unchecked")
            Map<Integer, Integer> textures = (Map<Integer, Integer>) Class.forName(
                    "io.github.fabriccompatibilitylayers.modloader.stapi.client.ClientModLoaderEvents")
                    .getField("TEXTURES").get(null);
            Integer real = textures.get(tex.sprite);
            if (real == null) return;
            cir.setReturnValue((tex.atlas == 0 ? Atlases.getTerrain() : Atlases.getGuiItems()).getTexture(real));
        } catch (Throwable ignored) {}
    }
}
