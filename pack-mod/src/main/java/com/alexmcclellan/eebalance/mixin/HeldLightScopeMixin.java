package com.alexmcclellan.eebalance.mixin;

import com.alexmcclellan.eebalance.HeldLight;
import net.minecraft.block.CropBlock;
import net.minecraft.block.GrassBlock;
import net.minecraft.block.IceBlock;
import net.minecraft.block.SaplingBlock;
import net.minecraft.block.SnowBlock;
import net.minecraft.block.SnowyBlock;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Held light counts for these blocks' growth and melting (their random ticks), like a placed torch's light. */
@Mixin({CropBlock.class, SaplingBlock.class, GrassBlock.class, IceBlock.class, SnowBlock.class, SnowyBlock.class})
public class HeldLightScopeMixin {
    @Inject(method = "onTick", at = @At("HEAD"))
    private void eebalance$heldLightOn(World world, int x, int y, int z, java.util.Random random, CallbackInfo ci) { HeldLight.depth++; }

    @Inject(method = "onTick", at = @At("RETURN"))
    private void eebalance$heldLightOff(World world, int x, int y, int z, java.util.Random random, CallbackInfo ci) { HeldLight.depth--; }
}
