package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.server.AntiCheat;
import com.mrmcclean.eebalance.server.Essentials;
import com.mrmcclean.eebalance.server.Factions;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.play.PlayerMovePacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.hit.HitResultType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

/**
 * The server's optional features where players act: the anticheat watches, factions protect claimed land, and the
 * commands of both and the Essentials-style ones. Each does nothing unless turned on in server.properties.
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerFeaturesMixin {
    @Shadow private ServerPlayerEntity player;
    @Shadow private net.minecraft.server.MinecraftServer server;
    @Shadow public abstract void sendPacket(net.minecraft.network.packet.Packet packet);

    @Inject(method = "onPlayerMove", at = @At("HEAD"))
    private void eebalance$move(PlayerMovePacket packet, CallbackInfo ci) {
        AntiCheat.onMove(player, packet);
    }

    @Inject(method = "onPlayerMove", at = @At("TAIL"))
    private void eebalance$moved(PlayerMovePacket packet, CallbackInfo ci) {
        Factions.onMove(player);
    }

    @Inject(method = "teleport", at = @At("HEAD"))
    private void eebalance$teleport(double x, double y, double z, float yaw, float pitch, CallbackInfo ci) {
        AntiCheat.grace(player);
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void eebalance$dig(PlayerActionC2SPacket a, CallbackInfo ci) {
        if ((a.action == 0 || a.action == 2) && !Factions.mayBuild(player, a.x, a.z, false)) {
            ci.cancel();
            sendPacket(new BlockUpdateS2CPacket(a.x, a.y, a.z, player.world));
            if (a.action == 0) eebalance$deny("You can't break blocks in this land");
            return;
        }
        AntiCheat.onDig(player, a);
    }

    @Inject(method = "onPlayerInteractBlock", at = @At("HEAD"), cancellable = true)
    private void eebalance$use(PlayerInteractBlockC2SPacket u, CallbackInfo ci) {
        if (u.side == 255) { // using the held item in the air: a bucket still empties or fills where you look
            ItemStack held = player.inventory.getSelectedItem();
            if (held == null || held.itemId < 325 || held.itemId > 327 || !Factions.enabled) return;
            HitResult hit = player.raycast(5, 1);
            if (hit != null && hit.type == HitResultType.BLOCK && !Factions.mayBuild(player, hit.blockX, hit.blockZ, false)) {
                ci.cancel();
                eebalance$resync(hit.blockX, hit.blockY, hit.blockZ, hit.side);
                eebalance$deny("You can't use buckets in this land");
            }
            return;
        }
        int[] o = eebalance$offset(u.x, u.y, u.z, u.side);
        if (!Factions.mayBuild(player, u.x, u.z, true) || !Factions.mayBuild(player, o[0], o[2], false)) {
            ci.cancel();
            eebalance$resync(u.x, u.y, u.z, u.side);
            eebalance$deny("You can't build or use things in this land");
            return;
        }
        AntiCheat.onPlaceOrUse(player, u.x, u.y, u.z);
    }

    @Inject(method = "handleInteractEntity", at = @At("HEAD"))
    private void eebalance$hit(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        if (packet.isLeftClick == 1 && player.world instanceof net.minecraft.world.ServerWorld w) AntiCheat.onAttack(player, w.getEntity(packet.entityId));
        if (Boolean.getBoolean("eebalance.debugHits") && player.world instanceof net.minecraft.world.ServerWorld w2) {
            net.minecraft.entity.Entity t = w2.getEntity(packet.entityId);
            com.mrmcclean.eebalance.server.Chat.LOG.info("[debug] " + player.name + " hits " + packet.entityId + " " + t + (t == null ? "" : " see " + player.canSee(t) + " dist2 " + player.getSquaredDistance(t)));
        }
    }

    @Inject(method = "handleCommand", at = @At("HEAD"), cancellable = true)
    private void eebalance$commands(String command, CallbackInfo ci) {
        String[] a = command.trim().split("\\s+");
        if (a.length == 0 || !a[0].startsWith("/")) return;
        String cmd = a[0].substring(1).toLowerCase(Locale.ROOT);
        try {
            if ((cmd.equals("f") || cmd.equals("faction") || cmd.equals("factions")) && Factions.enabled) { ci.cancel(); Factions.command(player, a); }
            else if (cmd.equals("anticheat") || cmd.equals("ac")) { ci.cancel(); AntiCheat.command(player, a); }
            else if (com.mrmcclean.eebalance.server.EndGameCommands.handles(cmd)) { ci.cancel(); com.mrmcclean.eebalance.server.EndGameCommands.command(server, player, cmd, a); }
            else if (cmd.equals("timber")) { ci.cancel(); com.mrmcclean.eebalance.server.TimberCommand.command(player, a); }
            else if (Essentials.handles(cmd)) { ci.cancel(); Essentials.command(player, cmd, a); }
        } catch (Throwable t) {
            com.mrmcclean.eebalance.server.Chat.send(player, "§c" + a[0] + " failed: " + t);
            com.mrmcclean.eebalance.server.Chat.LOG.warning("[EE Balance] " + command + " failed: " + t);
        }
    }

    @Unique
    private void eebalance$deny(String msg) {
        com.mrmcclean.eebalance.server.Chat.send(player, "§c" + msg);
    }

    /** Puts back what the client already changed: the block, the one beside it, and the item in hand. */
    @Unique
    private void eebalance$resync(int x, int y, int z, int side) {
        sendPacket(new BlockUpdateS2CPacket(x, y, z, player.world));
        int[] o = eebalance$offset(x, y, z, side);
        if (o[1] >= 0 && o[1] < 128) sendPacket(new BlockUpdateS2CPacket(o[0], o[1], o[2], player.world));
        int slot = player.inventory.selectedSlot;
        sendPacket(new ScreenHandlerSlotUpdateS2CPacket(player.playerScreenHandler.syncId, 36 + slot, player.inventory.getSelectedItem()));
    }

    @Unique
    private static int[] eebalance$offset(int x, int y, int z, int side) {
        switch (side) {
            case 0 -> y--; case 1 -> y++; case 2 -> z--; case 3 -> z++; case 4 -> x--; case 5 -> x++;
            default -> {}
        }
        return new int[]{x, y, z};
    }
}
