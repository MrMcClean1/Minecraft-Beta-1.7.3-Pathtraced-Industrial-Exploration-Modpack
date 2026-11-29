package com.mrmcclean.eebalance.bots.mixin;

import com.mrmcclean.eebalance.bots.Bots;
import net.minecraft.entity.player.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Single player: Beta drops chat on the floor; show it, and let the bots hear it (and /bot commands). Multiplayer passes through to server. */
@Mixin(ClientPlayerEntity.class)
public class BotChatClientMixin {
    @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
    private void classicbots$chat(String message, CallbackInfo ci) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        Bots.init();
        if (self.world != null && self.world.isRemote) {
            // In multiplayer, only client-local display toggles run here; all other /bot commands go to the server.
            String m = message == null ? "" : message.trim().toLowerCase(java.util.Locale.ROOT);
            if (m.equals("/bot map") || m.startsWith("/bot map ") || m.equals("/bot nametags") || m.startsWith("/bot nametags ")) {
                Bots.chat(self, message);
                ci.cancel();
            }
            return;
        }
        if (message != null && !message.trim().toLowerCase(java.util.Locale.ROOT).startsWith("/bot")) // single player: always shown, bots on or off
            Bots.broadcast(self.world, "<" + self.name + "> " + message);
        Bots.chat(self, message);
    }
}
