package com.alexmcclellan.packtest.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Logs what hurts the player during a test run, with where it came from, and stops it: the tests stand you on a
 * platform among creatures (Mo' Creatures' polar bears and big cats spawn around it), and a death would lose the
 * inventory a test is checking.
 */
@Mixin(LivingEntity.class)
abstract class DamageLogMixin {
    private static final Logger LOG = LoggerFactory.getLogger("Pack test");

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void packtest$logDamage(Entity source, int amount, CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof PlayerEntity p) || System.getProperty("packtest.off") != null) return;
        StringBuilder from = new StringBuilder();
        StackWalker.getInstance().walk(s -> s.skip(2).limit(6).map(f -> f.getClassName().replaceAll(".*\\.", "") + "." + f.getMethodName()).toList())
                .forEach(f -> from.append(' ').append(f));
        if (com.alexmcclellan.packtest.PackTest.running()) cir.setReturnValue(false);
        LOG.info("Player hurt {} by {} at {} {} {} (health {}{}):{}", amount, source, (int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z), p.health, cir.isCancelled() ? ", stopped" : "", from);
    }
}
