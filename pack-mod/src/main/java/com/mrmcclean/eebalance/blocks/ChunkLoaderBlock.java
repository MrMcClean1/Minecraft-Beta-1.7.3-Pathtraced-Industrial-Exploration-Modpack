package com.mrmcclean.eebalance.blocks;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.template.block.TemplateBlock;
import net.modificationstation.stationapi.api.util.Identifier;

/** The Chunk Loader: keeps the 3 x 3 chunks around it loaded and ticking (ChunkLoaders). */
public class ChunkLoaderBlock extends TemplateBlock {
    public ChunkLoaderBlock(Identifier id) {
        super(id, Material.STONE);
        setHardness(5f);
        setResistance(2000f);
        setLuminance(0.5f);
        setSoundGroup(Block.STONE_SOUND_GROUP);
    }

    @Override
    public void onPlaced(World world, int x, int y, int z) {
        super.onPlaced(world, x, y, z);
        if (!world.isRemote) ChunkLoaders.add(world, x, y, z);
    }

    @Override
    public void onBreak(World world, int x, int y, int z) {
        if (!world.isRemote) ChunkLoaders.remove(world, x, y, z);
        super.onBreak(world, x, y, z);
    }
}
