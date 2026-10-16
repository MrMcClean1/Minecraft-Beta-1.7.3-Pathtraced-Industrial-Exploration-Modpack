package com.mrmcclean.eebalance;

import net.minecraft.block.Block;
import net.minecraft.world.BlockView;
import net.modificationstation.stationapi.api.client.texture.atlas.Atlas;
import net.modificationstation.stationapi.api.client.texture.atlas.Atlases;

import java.util.Map;

/**
 * MineFactory Reloaded's conveyor belt draws its own flat face and works out where its picture is on Beta's
 * 16 x 16 terrain grid: u from ((texture & 15) * 16) / 256 to + 15.99 / 256, v likewise from (texture & 240).
 * Under StationAPI the terrain atlas is far larger and the conveyor's picture is a sprite anywhere in it, so the belt
 * showed a stretched piece of other textures (white with a black cross). While Apron has the conveyor drawn
 * (ConveyorRenderMixin), each texture coordinate it gives the Tessellator (TessellatorSpriteUvMixin) is moved from
 * that grid cell to the same spot in the belt's real sprite.
 */
public final class ConveyorUv {
    private ConveyorUv() {}

    private static Atlas.Sprite sprite;
    private static double cellU, cellV;

    public static void begin(Block block, BlockView world, int x, int y, int z) {
        sprite = null;
        if (block == null || !block.getClass().getSimpleName().equals("BlockFactoryConveyor")) return;
        try {
            int texture = block.getTexture(0, world.getBlockMeta(x, y, z));
            cellU = ((texture & 15) << 4) / 256.0;
            cellV = (texture & 240) / 256.0;
            int t = texture;
            if (t < 0) {
                @SuppressWarnings("unchecked")
                Map<Integer, Integer> map = (Map<Integer, Integer>) Class.forName(
                        "io.github.fabriccompatibilitylayers.modloader.stapi.client.ClientModLoaderEvents").getField("TEXTURES").get(null);
                Integer real = map.get(t);
                if (real == null) return;
                t = real;
            }
            sprite = Atlases.getTerrain().getTexture(t);
        } catch (Throwable ignored) {
            sprite = null;
        }
    }

    public static void end() { sprite = null; }

    public static double u(double u) {
        Atlas.Sprite s = sprite;
        if (s == null) return u;
        double f = Math.max(0, Math.min(1, (u - cellU) * 256 / 15.99));
        return s.getStartU() + f * (s.getEndU() - s.getStartU());
    }

    public static double v(double v) {
        Atlas.Sprite s = sprite;
        if (s == null) return v;
        double f = Math.max(0, Math.min(1, (v - cellV) * 256 / 15.99));
        return s.getStartV() + f * (s.getEndV() - s.getStartV());
    }
}
