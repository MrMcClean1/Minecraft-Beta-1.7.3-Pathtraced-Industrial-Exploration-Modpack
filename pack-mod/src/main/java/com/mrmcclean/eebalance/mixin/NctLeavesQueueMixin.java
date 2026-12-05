package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.PackModFixes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Pack fix for It's Not Copper Tools:
 * 1. During chunk decoration (PackModFixes.decoratingDepth > 0), tree leaves are recorded and solved in a single
 *    multi-source BFS at the end of decoration instead of recalculating recursively on every leaf placement.
 * 2. During normal play, leaf updates run as a bounded queue (max 4096) with a cached Method handle (no per-leaf reflection)
 *    and relighting suppressed while only distance changes.
 */
@Pseudo
@Mixin(targets = "io.github.GlacialSkyfarer.notcoppertools.block.NCTLeavesBlock", remap = false)
public class NctLeavesQueueMixin {
    private static boolean eebalance$queueing, eebalance$running, eebalance$enter;
    private static final ArrayDeque<Object[]> eebalance$queue = new ArrayDeque<>();
    private static final Set<BlockPos> eebalance$waiting = new HashSet<>();
    private static Method eebalance$updateMethod;

    @Inject(method = "method_1611", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void eebalance$deferOnPlaced(World world, int x, int y, int z, CallbackInfo ci) {
        if (PackModFixes.decoratingDepth > 0) {
            PackModFixes.deferNctLeaf(x, y, z);
            ci.cancel();
        }
    }

    @Inject(method = "method_1609", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void eebalance$skipNeighborDuringGen(World world, int x, int y, int z, int id, CallbackInfo ci) {
        if (PackModFixes.decoratingDepth > 0) {
            ci.cancel();
        }
    }

    @Inject(method = "updateDistance", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void eebalance$queue(World world, BlockPos pos, boolean decay, CallbackInfo ci) {
        if (!decay && PackModFixes.decoratingDepth > 0) {
            if (pos != null) PackModFixes.deferNctLeaf(pos.x, pos.y, pos.z);
            ci.cancel();
            return;
        }
        if (eebalance$running) { // a neighbour's update from inside the one running now: later, once
            if (eebalance$waiting.add(pos)) eebalance$queue.add(new Object[]{world, pos, decay});
            ci.cancel();
            return;
        }
        if (eebalance$queueing) return; // the queue running this one itself
        eebalance$queueing = true;
        try {
            Method m = eebalance$updateMethod;
            if (m == null) {
                m = this.getClass().getMethod("updateDistance", World.class, BlockPos.class, boolean.class);
                eebalance$updateMethod = m;
            }
            eebalance$queue.add(new Object[]{world, pos, decay});
            eebalance$waiting.add(pos);
            int done = 0;
            while (!eebalance$queue.isEmpty() && done++ < 4096) {
                Object[] q = eebalance$queue.poll();
                eebalance$waiting.remove((BlockPos) q[1]);
                eebalance$running = false;
                eebalance$step(m, q);
            }
        } catch (ReflectiveOperationException ignored) {
        } finally {
            eebalance$queue.clear();
            eebalance$waiting.clear();
            eebalance$queueing = false;
            eebalance$running = false;
        }
        ci.cancel();
    }

    private void eebalance$step(Method m, Object[] q) throws ReflectiveOperationException {
        eebalance$enter = true;
        PackModFixes.noRelight = !(Boolean) q[2];
        try { m.invoke(this, q[0], q[1], q[2]); } finally { eebalance$enter = false; eebalance$running = false; PackModFixes.noRelight = false; }
    }

    @Inject(method = "updateDistance", at = @At("HEAD"), remap = false, require = 0)
    private void eebalance$mark(World world, BlockPos pos, boolean decay, CallbackInfo ci) {
        if (eebalance$enter) { eebalance$enter = false; eebalance$running = true; }
    }

    /** When Copper Tools leaf drops are explicitly enabled in Pack Options / server.properties, drop the leaf block without shears. */
    @Inject(method = "method_1628", at = @At("TAIL"), remap = false, require = 0)
    private void eebalance$optionalLeafDrop(World world, net.minecraft.entity.player.PlayerEntity player, int x, int y, int z, int meta, CallbackInfo ci) {
        if (!com.mrmcclean.eebalance.Timber.nctLeafDrops || world == null || world.isRemote || com.mrmcclean.eebalance.Timber.holdingShears(player)) return;
        net.minecraft.block.Block self = (net.minecraft.block.Block) (Object) this;
        net.minecraft.item.Item item = self.asItem();
        if (item == null) return;
        net.minecraft.entity.ItemEntity drop = new net.minecraft.entity.ItemEntity(world, x + 0.5, y + 0.5, z + 0.5, new net.minecraft.item.ItemStack(item, 1));
        drop.pickupDelay = 10;
        world.spawnEntity(drop);
    }
}
