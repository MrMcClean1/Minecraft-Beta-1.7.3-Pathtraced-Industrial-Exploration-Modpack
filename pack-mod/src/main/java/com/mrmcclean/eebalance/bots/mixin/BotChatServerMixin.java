package com.mrmcclean.eebalance.bots.mixin;

import com.mrmcclean.eebalance.bots.Bots;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.packet.play.ChatMessagePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** On the pack's server: /bot commands, and bots hear chat after everyone else has seen it. */
@Mixin(ServerPlayNetworkHandler.class)
public class BotChatServerMixin {
    @Shadow private MinecraftServer server;
    @Shadow private ServerPlayerEntity player;

    @Inject(method = "onChatMessage", at = @At("HEAD"), cancellable = true)
    private void classicbots$command(ChatMessagePacket packet, CallbackInfo ci) {
        MinecraftServer s = server;
        if (Bots.serverChat == null) Bots.serverChat = msg -> {
            for (String part : com.mrmcclean.eebalance.bots.Names.splitChat(msg)) s.playerManager.sendToAll(new ChatMessagePacket(part));
        };
        String m = packet.chatMessage == null ? "" : packet.chatMessage.trim();
        if (m.toLowerCase().startsWith("/bot")) { Bots.chat(player, m); ci.cancel(); }
    }

    @Inject(method = "onChatMessage", at = @At("RETURN"))
    private void classicbots$hear(ChatMessagePacket packet, CallbackInfo ci) {
        String m = packet.chatMessage == null ? "" : packet.chatMessage.trim();
        if (!m.startsWith("/") && !player.dead) Bots.chat(player, m);
    }
}
