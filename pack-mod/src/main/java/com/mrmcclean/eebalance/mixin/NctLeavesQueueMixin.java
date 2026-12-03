package com.mrmcclean.eebalance.mixin;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Pack fix for It's Not Copper Tools: a leaf works out how far it is from a log, and when that changes it calls the
 * same on its six neighbours, which call it on theirs, recursively. A tree's leaves were recomputed over and over, and
 * when new land generated (every tree placing its leaves) one server tick took 13.8 s, which drops players. Here the
 * same work runs as a queue: each leaf waiting once, at most 4096 a time. Its rules (distance, decay) don't change.
 */
@Pseudo
@Mixin(targets = "io.github.GlacialSkyfarer.notcoppertools.block.NCTLeavesBlock", remap = false)
public class NctLeavesQueueMixin {
    private static boolean eebalance$queueing, eebalance$running;
    private static final ArrayDeque<Object[]> eebalance$queue = new ArrayDeque<>();
    private static final Set<BlockPos> eebalance$waiting = new HashSet<>();

    @Inject(method = "updateDistance", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void eebalance$queue(World world, BlockPos pos, boolean decay, CallbackInfo ci) {
        if (eebalance$running) { // a neighbour's update from inside the one running now: later, once
            if (eebalance$waiting.add(pos)) eebalance$queue.add(new Object[]{world, pos, decay});
            ci.cancel();
            return;
        }
        if (eebalance$queueing) return; // the queue running this one itself
        eebalance$queueing = true;
        try {
            eebalance$queue.add(new Object[]{world, pos, decay});
            eebalance$waiting.add(pos);
            int done = 0;
            while (!eebalance$queue.isEmpty() && done++ < 4096) {
                Object[] q = eebalance$queue.poll();
                eebalance$waiting.remove((BlockPos) q[1]);
                eebalance$running = false;
                try {
                    // the block's own update for this one; its calls on neighbours come back above and wait in the queue
                    java.lang.reflect.Method m = this.getClass().getMethod("updateDistance", World.class, BlockPos.class, boolean.class);
                    eebalance$running = false;
                    eebalance$step(m, q);
                } catch (ReflectiveOperationException ignored) { break; }
            }
        } finally {
            eebalance$queue.clear();
            eebalance$waiting.clear();
            eebalance$queueing = false;
            eebalance$running = false;
        }
        ci.cancel();
    }

    private void eebalance$step(java.lang.reflect.Method m, Object[] q) throws ReflectiveOperationException {
        // the first entry into updateDistance for q runs (queueing && !running); anything it calls waits (running)
        eebalance$enter = true;
        // a leaf only changing its distance from a log changes no light: Beta would still queue relighting for every
        // block it sets, thousands for each tree on new land (the lighting queue overflowed). Not while it decays.
        com.mrmcclean.eebalance.PackModFixes.noRelight = !(Boolean) q[2];
        try { m.invoke(this, q[0], q[1], q[2]); } finally { eebalance$enter = false; eebalance$running = false; com.mrmcclean.eebalance.PackModFixes.noRelight = false; }
    }

    private static boolean eebalance$enter;

    @Inject(method = "updateDistance", at = @At("HEAD"), remap = false, require = 0)
    private void eebalance$mark(World world, BlockPos pos, boolean decay, CallbackInfo ci) {
        if (eebalance$enter) { eebalance$enter = false; eebalance$running = true; }
    }
}
