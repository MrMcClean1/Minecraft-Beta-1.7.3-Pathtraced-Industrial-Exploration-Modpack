package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.util.IntHashMap;
import net.minecraft.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pack fix: a server world makes its table of entities by id only after its first chunks have generated, so a mod
 * that adds an entity while generating those (the Aether's silver dungeon puts in its mobs) stopped the server as it
 * started ("entitiesById is null"), depending on the seed. The table is now made when the first entity needs it, and
 * the world's own setup keeps that one instead of replacing it with an empty one.
 */
@Mixin(ServerWorld.class)
public class ServerWorldEarlyEntityMixin {
    @Shadow private IntHashMap entitiesById;

    @Inject(method = "notifyEntityAdded", at = @At("HEAD"))
    private void eebalance$tableFirst(Entity entity, CallbackInfo ci) {
        if (entitiesById == null) entitiesById = new IntHashMap();
    }

    @Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/world/ServerWorld;entitiesById:Lnet/minecraft/util/IntHashMap;", opcode = org.objectweb.asm.Opcodes.PUTFIELD))
    private void eebalance$keepTable(ServerWorld world, IntHashMap fresh) {
        if (entitiesById == null) entitiesById = fresh;
    }
}
