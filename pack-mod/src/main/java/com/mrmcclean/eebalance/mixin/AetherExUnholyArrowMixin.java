package com.mrmcclean.eebalance.mixin;

import net.modificationstation.stationapi.api.server.entity.EntitySpawnDataProvider;
import net.modificationstation.stationapi.api.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Pack fix for Aether Expansion in multiplayer: gives EntityLightningUnholyArrow and its subclass
 * EntityExplosiveUnholyArrow StationAPI spawn data so clients see them when fired on a server.
 */
@Pseudo
@Mixin(targets = "io.github.kaosreven.aetherex.entity.projectile.EntityLightningUnholyArrow", remap = false)
public abstract class AetherExUnholyArrowMixin implements EntitySpawnDataProvider {
    private static final Identifier EEBALANCE$LIGHTNING = Identifier.of("eebalance:unholy_lightning_arrow");
    private static final Identifier EEBALANCE$EXPLOSIVE = Identifier.of("eebalance:unholy_explosive_arrow");

    @Override
    public Identifier getHandlerIdentifier() {
        return getClass().getName().endsWith("EntityExplosiveUnholyArrow") ? EEBALANCE$EXPLOSIVE : EEBALANCE$LIGHTNING;
    }
}
