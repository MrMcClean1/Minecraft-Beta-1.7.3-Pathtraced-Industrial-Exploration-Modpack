package com.mrmcclean.eebalance.blocks;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.modificationstation.stationapi.api.template.block.TemplateBlockWithEntity;
import net.modificationstation.stationapi.api.util.Identifier;

/** An Advanced, Hybrid or Ultimate solar panel (SolarPanelBlockEntity). */
public class SolarPanelBlock extends TemplateBlockWithEntity {
    public final int tier;

    public SolarPanelBlock(Identifier id, int tier) {
        super(id, Material.METAL);
        this.tier = tier;
        setHardness(3f);
        setSoundGroup(Block.METAL_SOUND_GROUP);
    }

    @Override
    protected BlockEntity createBlockEntity() { return new SolarPanelBlockEntity(); }
}
