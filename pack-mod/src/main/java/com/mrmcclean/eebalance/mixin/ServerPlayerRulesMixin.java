package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.server.Essentials;
import com.mrmcclean.eebalance.server.Factions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Factions' rules on who may hurt whom (hits and arrows), and where a player died (/back). */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerRulesMixin {
    @org.spongepowered.asm.mixin.Shadow private int joinInvulnerabilityTicks;

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void eebalance$pvp(Entity source, int amount, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.getBoolean("eebalance.debugHits")) com.mrmcclean.eebalance.server.Chat.LOG.info("[debug] damage " + amount + " to " + ((ServerPlayerEntity) (Object) this).name + " by " + source);
        if (!Factions.enabled) return;
        Entity by = source instanceof ArrowEntity arrow ? arrow.owner : source;
        if (by instanceof ServerPlayerEntity attacker && !Factions.mayHurt(attacker, (ServerPlayerEntity) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "damage", at = @At("RETURN"))
    private void eebalance$pvpDebug(Entity source, int amount, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.getBoolean("eebalance.debugHits")) {
            ServerPlayerEntity me = (ServerPlayerEntity) (Object) this;
            com.mrmcclean.eebalance.server.Chat.LOG.info("[debug] damage " + amount + " to " + me.name + " returned " + cir.getReturnValue() + ", health now " + me.health
                    + ", join protection " + joinInvulnerabilityTicks + ", pvp " + me.server.pvpEnabled);
        }
    }

    @Inject(method = "onKilledBy", at = @At("HEAD"))
    private void eebalance$died(Entity killer, CallbackInfo ci) {
        Essentials.onDeath((ServerPlayerEntity) (Object) this);
    }
}
