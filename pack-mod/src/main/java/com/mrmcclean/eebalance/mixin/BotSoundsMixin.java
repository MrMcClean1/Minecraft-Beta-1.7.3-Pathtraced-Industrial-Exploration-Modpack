package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.bots.BotConfig;
import com.mrmcclean.eebalance.bots.Names;
import net.minecraft.block.Block;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A bot placed a block or is digging one (Names.placed, Names.digging): the sound a player would make there. Beta
 * sends world events to a server's players, not sounds, so a server's bots are heard this way too. This client's
 * sounds=false in classicbots.properties keeps them quiet.
 */
@Mixin(WorldRenderer.class)
public class BotSoundsMixin {
    @Shadow private World world;

    @Inject(method = "worldEvent", at = @At("HEAD"), cancellable = true)
    private void eebalance$botSound(PlayerEntity player, int event, int x, int y, int z, int data, CallbackInfo ci) {
        if (event != Names.PLACED && event != Names.DIGGING) return;
        ci.cancel();
        Block b = data > 0 && data < Block.BLOCKS.length ? Block.BLOCKS[data] : null;
        if (!BotConfig.sounds || world == null || b == null || b.soundGroup == null) return;
        boolean placed = event == Names.PLACED;
        world.playSound(x + 0.5, y + 0.5, z + 0.5, b.soundGroup.getSound(),
                (b.soundGroup.getVolume() + 1.0F) / (placed ? 2.0F : 8.0F), b.soundGroup.getPitch() * (placed ? 0.8F : 0.5F));
    }
}
