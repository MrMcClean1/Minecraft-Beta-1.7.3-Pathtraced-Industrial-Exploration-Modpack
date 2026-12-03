package com.mrmcclean.eebalance.mixin;

import net.modificationstation.stationapi.api.server.entity.EntitySpawnDataProvider;
import net.modificationstation.stationapi.api.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Pack fix for multiplayer: the Aether's fireball (shot by the fire boss and its minions) and Aether Expansion's one
 * each have a client handler registered for showing them, but the fireball itself never says to use it, so a server
 * had no way to tell players about one and crashed ("Don't know how to add class ... EntityFiroBall") when one was
 * shot near a player. Here each says which handler shows it, the one its own mod registered.
 */
@Pseudo
@Mixin(targets = {"com.matthewperiut.aether.entity.projectile.EntityFiroBall", "io.github.kaosreven.aetherex.entity.projectile.EntityFiroBallEx"}, remap = false)
public abstract class AetherFireballSpawnMixin implements EntitySpawnDataProvider {
    @Override
    public Identifier getHandlerIdentifier() {
        return Identifier.of(getClass().getName().endsWith("EntityFiroBallEx") ? "aetherex:FiroBallEx" : "aether:FiroBall");
    }
}
