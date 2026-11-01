package com.mrmcclean.eebalance.bots;

import net.minecraft.world.World;
import net.modificationstation.stationapi.api.server.entity.MobSpawnDataProvider;
import net.modificationstation.stationapi.api.util.Identifier;

/** The modpack's bot: the same bot, sent to multiplayer clients through StationAPI's mob spawn data. */
public class PackBotEntity extends BotEntity implements MobSpawnDataProvider {
    public static final Identifier ID = Identifier.of("eebalance:bot");
    public PackBotEntity(World world) { super(world); }
    @Override public Identifier getHandlerIdentifier() { return ID; }
}
