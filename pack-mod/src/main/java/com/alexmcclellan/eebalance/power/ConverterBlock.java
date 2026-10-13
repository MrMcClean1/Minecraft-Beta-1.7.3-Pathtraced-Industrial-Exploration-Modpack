package com.alexmcclellan.eebalance.power;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.modificationstation.stationapi.api.template.block.TemplateBlockWithEntity;
import net.modificationstation.stationapi.api.util.Identifier;

/** A converter block: EU to MJ, or MJ to EU (Converters). */
public class ConverterBlock extends TemplateBlockWithEntity {
    private final boolean euToMj;

    public ConverterBlock(Identifier id, boolean euToMj) {
        super(id, Material.METAL);
        this.euToMj = euToMj;
        setHardness(3.5f);
        setSoundGroup(Block.METAL_SOUND_GROUP);
    }

    @Override
    protected BlockEntity createBlockEntity() {
        return euToMj ? new EuToMjBlockEntity() : new MjToEuBlockEntity();
    }
}
