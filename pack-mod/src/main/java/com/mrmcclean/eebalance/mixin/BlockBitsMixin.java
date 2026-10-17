package com.mrmcclean.eebalance.mixin;

import net.minecraft.block.Block;
import net.minecraft.client.particle.BlockParticle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/**
 * Purple bits when breaking IC2's ores (and other Forge blocks with their own texture sheet). Forge's part of Apron
 * draws every block's bits itself, in lists by texture file: Beta's terrain for most blocks, the mod's own sheet for
 * these, bound while they're drawn. But StationAPI draws a bit from the game's atlas (ForgeStAPI has put the sheet's
 * tiles there), so with the mod's sheet bound the bits showed whatever is at that spot of it: the missing texture.
 * Here those blocks' bits go into the terrain list, drawn with the atlas bound like everyone else's, with their own
 * tile. Beta's code, otherwise unchanged.
 */
@Mixin(value = ParticleManager.class, priority = 900)
public abstract class BlockBitsMixin {
    @Shadow protected World world;
    @Shadow private Random random;
    @Shadow public abstract void addParticle(net.minecraft.client.particle.Particle particle);

    private static java.lang.reflect.Method dig;
    private static boolean digLooked;

    /** Into Forge's list for Beta's terrain (keyed by a block of the terrain: stone), or Beta's own list without Forge. */
    private void eebalance$add(net.minecraft.client.particle.Particle p) {
        if (!digLooked) {
            digLooked = true;
            for (java.lang.reflect.Method m : ParticleManager.class.getMethods())
                if (m.getName().equals("addDigParticleEffect") && m.getParameterCount() == 2) dig = m;
        }
        if (dig != null) try { dig.invoke(this, p, Block.STONE); return; } catch (Throwable ignored) {}
        addParticle(p);
    }

    private static boolean ownSheet(Block b) {
        if (b == null) return false;
        for (Class<?> c = b.getClass(); c != null; c = c.getSuperclass())
            for (Class<?> i : c.getInterfaces()) if (i.getName().equals("forge.ITextureProvider")) return true;
        return false;
    }

    @Inject(method = "addBlockBreakParticles", at = @At("HEAD"), cancellable = true)
    private void eebalance$breakBits(int x, int y, int z, int blockId, int blockMeta, CallbackInfo ci) {
        if (blockId <= 0 || blockId >= Block.BLOCKS.length || !ownSheet(Block.BLOCKS[blockId])) return;
        ci.cancel();
        Block b = Block.BLOCKS[blockId];
        int n = 4;
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) for (int k = 0; k < n; k++) {
            double px = x + (i + 0.5) / n, py = y + (j + 0.5) / n, pz = z + (k + 0.5) / n;
            eebalance$add(new BlockParticle(world, px, py, pz, px - x - 0.5, py - y - 0.5, pz - z - 0.5, b, random.nextInt(6), blockMeta).color(x, y, z));
        }
    }

    @Inject(method = "addBlockBreakingParticles", at = @At("HEAD"), cancellable = true)
    private void eebalance$hitBits(int x, int y, int z, int side, CallbackInfo ci) {
        int id = world.getBlockId(x, y, z);
        if (id <= 0 || id >= Block.BLOCKS.length || !ownSheet(Block.BLOCKS[id])) return;
        ci.cancel();
        Block b = Block.BLOCKS[id];
        float e = 0.1F;
        double px = x + random.nextDouble() * (b.maxX - b.minX - e * 2.0F) + e + b.minX;
        double py = y + random.nextDouble() * (b.maxY - b.minY - e * 2.0F) + e + b.minY;
        double pz = z + random.nextDouble() * (b.maxZ - b.minZ - e * 2.0F) + e + b.minZ;
        if (side == 0) py = y + b.minY - e;
        if (side == 1) py = y + b.maxY + e;
        if (side == 2) pz = z + b.minZ - e;
        if (side == 3) pz = z + b.maxZ + e;
        if (side == 4) px = x + b.minX - e;
        if (side == 5) px = x + b.maxX + e;
        eebalance$add(new BlockParticle(world, px, py, pz, 0.0, 0.0, 0.0, b, side, world.getBlockMeta(x, y, z)).color(x, y, z).multiplyVelocity(0.2F).setScale(0.6F));
    }
}
