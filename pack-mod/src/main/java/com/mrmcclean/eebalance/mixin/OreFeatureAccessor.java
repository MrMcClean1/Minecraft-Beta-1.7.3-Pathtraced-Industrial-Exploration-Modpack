package com.mrmcclean.eebalance.mixin;

import net.minecraft.world.gen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OreFeature.class)
public interface OreFeatureAccessor {
    @Accessor("oreBlockId")
    int eebalance$oreBlockId();
}
