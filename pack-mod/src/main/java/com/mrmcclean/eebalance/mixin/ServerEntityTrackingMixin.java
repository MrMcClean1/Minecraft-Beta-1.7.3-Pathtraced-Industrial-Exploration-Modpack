package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.server.entity.EntityTracker;
import net.minecraft.server.entity.EntityTrackerEntry;
import net.minecraft.util.IntHashMap;
import net.modificationstation.stationapi.api.server.entity.HasTrackingParameters;
import net.modificationstation.stationapi.api.server.entity.StationSpawnDataProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pack fixes for which entities a server tells its players about (server.EntityAudit finds the cases). Server only.
 * - An entity that gives StationAPI what a client needs to show it, but that nothing tracks (Beta tracks only its own
 *   kinds of mob, and the mod didn't mark it for tracking), is tracked like a mob: the Aether's fire boss, Slider,
 *   mini cloud and lightning were never seen by players on a server. That waits for the tracker's next tick, so any
 *   mod that tracks it itself when it's added (EE Balance's bots) has done so first.
 * - Before an entity is tracked, the packet that tells players about it is made once as a test. If that fails, the
 *   entity isn't tracked (players don't see it; the log says so once per kind) rather than the server crashing the
 *   first time a player comes near one, as It's Not Copper Tools' falling blocks and the Aether's fireballs did.
 * - Entities clients have no way to show (their mod registered no client handler for them) aren't tracked either: a
 *   server sending one crashed every player near it. The Aether's homing shot (EntityHomeShot) is one.
 */
@Mixin(EntityTracker.class)
public abstract class ServerEntityTrackingMixin {
    @Shadow private IntHashMap entriesById;

    @Shadow public abstract void startTracking(Entity entity, int distance, int frequency, boolean velocity);

    private static final Set<Class<?>> eebalance$warned = new HashSet<>();
    /** Entities whose mod gives clients nothing to show them with (the pack test's handlers part finds these). */
    private static final Set<String> eebalance$noClientHandler = Set.of("com.matthewperiut.aether.entity.projectile.EntityHomeShot");
    private final List<Entity> eebalance$showable = new ArrayList<>();

    @Inject(method = "onEntityAdded", at = @At("TAIL"))
    private void eebalance$noteShowable(Entity entity, CallbackInfo ci) {
        if (!(entity instanceof StationSpawnDataProvider)) return;
        for (Class<?> c = entity.getClass(); c != null; c = c.getSuperclass())
            if (c.isAnnotationPresent(HasTrackingParameters.class)) return; // StationAPI tracks it with the mod's own settings
        eebalance$showable.add(entity);
    }

    @Inject(method = "onEntityRemoved", at = @At("HEAD"))
    private void eebalance$forgetShowable(Entity entity, CallbackInfo ci) {
        eebalance$showable.remove(entity); // gone (killed, or its chunk unloaded) before the next tick
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void eebalance$trackShowable(CallbackInfo ci) {
        if (eebalance$showable.isEmpty()) return;
        List<Entity> now = new ArrayList<>(eebalance$showable);
        eebalance$showable.clear();
        for (Entity e : now) if (!e.dead && !entriesById.containsKey(e.id)) startTracking(e, 160, 3, true);
    }

    @Inject(method = "startTracking(Lnet/minecraft/entity/Entity;IIZ)V", at = @At("HEAD"), cancellable = true)
    private void eebalance$onlySendable(Entity entity, int distance, int frequency, boolean velocity, CallbackInfo ci) {
        if (eebalance$noClientHandler.contains(entity.getClass().getName())) {
            ci.cancel();
            if (eebalance$warned.add(entity.getClass()))
                com.mrmcclean.eebalance.server.Chat.LOG.info("[EE Balance] Players won't see " + entity.getClass().getName() + ": clients have nothing to show it with");
            return;
        }
        try {
            ((EntityTrackerEntryInvoker) new EntityTrackerEntry(entity, distance, frequency, velocity)).eebalance$createAddEntityPacket();
        } catch (RuntimeException e) {
            ci.cancel();
            if (eebalance$warned.add(entity.getClass()))
                com.mrmcclean.eebalance.server.Chat.LOG.warning("[EE Balance] Players won't see " + entity.getClass().getName()
                        + ": the server can't tell clients about it (" + e + ")");
        }
    }
}
