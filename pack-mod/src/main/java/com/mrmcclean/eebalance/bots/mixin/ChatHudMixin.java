package com.mrmcclean.eebalance.bots.mixin;

import com.mrmcclean.eebalance.bots.BotConfig;
import com.mrmcclean.eebalance.bots.Bots;
import com.mrmcclean.eebalance.bots.BotsClient;
import com.mrmcclean.eebalance.bots.ChatWrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.ScreenScaler;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** A long chat line (a bot's reply) breaks at spaces to fit the chat's 320 pixels, and Tab shows multiplayer bots with coords. */
@Mixin(InGameHud.class)
public abstract class ChatHudMixin extends DrawContext {
    @Shadow private Minecraft minecraft;

    @Inject(method = "addChatMessage", at = @At("HEAD"), cancellable = true)
    private void classicbots$wrap(String message, CallbackInfo ci) {
        if (com.mrmcclean.eebalance.packmods.PackModsClient.fromServer(message)) { ci.cancel(); return; } // the server's Pack Mods choice, not for showing
        if (message == null || this.minecraft == null || this.minecraft.textRenderer == null || this.minecraft.textRenderer.getWidth(message) <= 320) return;
        List<String> l = ChatWrap.wrap(this.minecraft.textRenderer::getWidth, message, 320);
        ChatWrap.pieces = l.size();
        ci.cancel();
        for (String s : l) ((InGameHud) (Object) this).addChatMessage(s);
    }

    /** Hold Tab in multiplayer: shows all server bots with coordinates, distance, direction, status, and health. */
    @Inject(method = "render", at = @At("TAIL"))
    private void classicbots$multiplayerBotList(float tickDelta, boolean screenOpen, int mouseX, int mouseY, CallbackInfo ci) {
        Minecraft mc = this.minecraft;
        com.mrmcclean.eebalance.endgame.AdventureHud.render(mc, this);
        if (mc == null || mc.world == null || mc.player == null || !mc.world.isRemote || mc.currentScreen != null) return;
        if (!BotConfig.tabList || !Keyboard.isKeyDown(Keyboard.KEY_TAB)) return;
        List<BotsClient.RemoteBot> bots = BotsClient.remoteBots(mc.world);
        TextRenderer text = mc.textRenderer;
        int sw = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight).getScaledWidth();
        String title = bots.isEmpty() ? "No bots on server (/bot spawn)" : "Bots (" + bots.size() + ") - /bot where";
        int rows = bots.size();
        String[] lefts = new String[rows];
        String[] coords = new String[rows];
        String[] hps = new String[rows];
        int leftW = 0, coordW = 0, hpW = 0, statusW = 0;
        for (int i = 0; i < rows; i++) {
            BotsClient.RemoteBot b = bots.get(i);
            lefts[i] = b.archetype().isEmpty() ? b.name() : b.name() + " [" + b.archetype() + "]";
            double dx = b.x() - mc.player.x, dy = b.y() - mc.player.y, dz = b.z() - mc.player.z;
            int dist = (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
            coords[i] = b.x() + "," + b.y() + "," + b.z() + " (" + dist + "m " + Bots.compass(dx, dz) + ")";
            hps[i] = b.health() < 0 ? "unloaded" : (b.health() / 2 + (b.health() % 2 == 1 ? ".5" : "") + "/10");
            leftW = Math.max(leftW, text.getWidth(lefts[i]));
            coordW = Math.max(coordW, text.getWidth(coords[i]));
            hpW = Math.max(hpW, text.getWidth(hps[i]));
            statusW = Math.max(statusW, text.getWidth(b.status()));
        }
        statusW = Math.max(0, Math.min(statusW, sw - 40 - leftW - coordW - hpW - 30));
        int total = Math.max(text.getWidth(title) + 12, leftW + statusW + coordW + hpW + 30);
        int x0 = sw / 2 - total / 2, y0 = 10;
        this.fill(x0 - 1, y0 - 1, x0 + total + 1, y0 + 11 + rows * 9 + 1, 0x80000000);
        this.drawTextWithShadow(text, title, sw / 2 - text.getWidth(title) / 2, y0 + 1, 0xFFFFFF);
        for (int i = 0; i < rows; i++) {
            BotsClient.RemoteBot b = bots.get(i);
            int y = y0 + 11 + i * 9;
            this.fill(x0, y, x0 + total, y + 8, 0x20FFFFFF);
            this.drawTextWithShadow(text, lefts[i], x0 + 2, y, 0x55FFFF);
            if (statusW > 12 && !b.status().isEmpty()) {
                String st = b.status();
                if (text.getWidth(st) > statusW) {
                    while (st.length() > 1 && text.getWidth(st + "...") > statusW) st = st.substring(0, st.length() - 1);
                    st = st + "...";
                }
                this.drawTextWithShadow(text, st, x0 + leftW + 8, y, 0xAAAAAA);
            }
            int hpX = x0 + total - 2 - text.getWidth(hps[i]);
            int coordX = hpX - 8 - text.getWidth(coords[i]);
            this.drawTextWithShadow(text, coords[i], coordX, y, 0xFFFF55);
            int hpCol = b.health() < 0 ? 0x888888 : b.health() <= 6 ? 0xFF5555 : b.health() <= 12 ? 0xFFFF55 : 0x55FF55;
            this.drawTextWithShadow(text, hps[i], hpX, y, hpCol);
        }
    }
}
