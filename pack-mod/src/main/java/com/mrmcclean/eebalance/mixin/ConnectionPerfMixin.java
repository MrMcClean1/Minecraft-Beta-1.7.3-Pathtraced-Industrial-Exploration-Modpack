package com.mrmcclean.eebalance.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.NetworkHandler;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.util.List;

/**
 * Removes Beta 1.7.3's artificial 100-300 ms round-trip latency on small interactive packets
 * (inventory clicks, crafting grid updates, furnace/machine progress bars, and slot syncs).
 *
 * Beta's Connection has three latency bugs on both client and server:
 * 1. TCP_NODELAY is never enabled, so Nagle + Linux delayed ACK stall small packets (~40 ms each way).
 * 2. The writer thread writes packets into a 5,120-byte BufferedOutputStream, then calls
 *    Thread.sleep(100L) BEFORE calling outputStream.flush(), trapping small packets until the next tick.
 * 3. sendPacket() never wakes the sleeping writer thread, adding up to a full tick before writing starts.
 */
@Mixin(Connection.class)
public abstract class ConnectionPerfMixin {
    @Shadow private DataOutputStream outputStream;
    @Shadow private Thread writer;
    @Shadow private boolean closed;
    @Shadow private boolean disconnected;
    @Shadow private List sendQueue;

    @Unique private boolean eebalance$pendingFlush;

    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/net/Socket;setSoTimeout(I)V"))
    private void eebalance$tcpNoDelay(Socket socket, String name, NetworkHandler handler, CallbackInfo ci) {
        try {
            socket.setTcpNoDelay(true);
        } catch (SocketException ignored) {
        }
    }

    @Inject(method = "sendPacket", at = @At("TAIL"))
    private void eebalance$wakeWriter(Packet packet, CallbackInfo ci) {
        if (packet == null || packet.worldPacket || closed || disconnected) return;
        Thread w = this.writer;
        if (w != null && this.sendQueue.size() == 1) {
            w.interrupt();
        }
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void eebalance$flushBeforeSleep(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            eebalance$pendingFlush = true;
        } else if (eebalance$pendingFlush) {
            eebalance$pendingFlush = false;
            DataOutputStream out = this.outputStream;
            if (out != null && !disconnected) {
                try {
                    out.flush();
                } catch (IOException ignored) {
                }
            }
        }
    }
}
