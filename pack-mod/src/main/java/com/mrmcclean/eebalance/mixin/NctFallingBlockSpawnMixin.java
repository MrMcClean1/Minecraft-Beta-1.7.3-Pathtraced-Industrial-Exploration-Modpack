package com.mrmcclean.eebalance.mixin;

import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.server.entity.EntitySpawnDataProvider;
import net.modificationstation.stationapi.api.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Pack fix for It's Not Copper Tools in multiplayer: gives NCTFallingBlockEntity StationAPI spawn data
 * (carrying its blockId in message.longs) so falling blocks animate visibly on clients instead of crashing
 * or teleporting instantly. Paired with BotsStation's eebalance:nct_falling_block client handler.
 */
@Pseudo
@Mixin(targets = "io.github.GlacialSkyfarer.notcoppertools.entity.NCTFallingBlockEntity", remap = false)
public abstract class NctFallingBlockSpawnMixin implements EntitySpawnDataProvider {
    private static final Identifier EEBALANCE$ID = Identifier.of("eebalance:nct_falling_block");

    @Shadow(remap = false)
    int blockId;

    @Override
    public Identifier getHandlerIdentifier() {
        return EEBALANCE$ID;
    }

    @Override
    public void writeToMessage(MessagePacket message) {
        // Use doubles (not longs): StationAPI 2.0.0-alpha.6.4 MessagePacket.write writes ints.length for longs!
        message.doubles = new double[]{ this.blockId };
    }

    @Override
    public void readFromMessage(MessagePacket message) {
        if (message != null && message.doubles != null && message.doubles.length > 0) {
            this.blockId = (int) message.doubles[0];
        }
    }
}
