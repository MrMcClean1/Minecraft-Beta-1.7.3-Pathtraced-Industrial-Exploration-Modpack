package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.MoCreaturesMobs;
import com.mrmcclean.eebalance.Watchdog;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.SquidEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Server-only Entity Activation Range (EAR) throttling for distant non-player mobs on Raspberry Pi.
 * Mobs beyond entity-activation-range (default 32 blocks; 0 = off) tick AI 1 in 4 ticks (1 in 8 for squids),
 * never throttling players, AI bots, bosses, or mounted entities.
 */
@Mixin(LivingEntity.class)
public abstract class ServerEntityEarMixin extends Entity {
    protected ServerEntityEarMixin(World world) {
        super(world);
    }

    @Inject(method = "tickLiving", at = @At("HEAD"), cancellable = true)
    private void eebalance$throttleDistantMobAi(CallbackInfo ci) {
        World w = this.world;
        if (w != null && !w.isRemote && MoCreaturesMobs.isBlocked(this)) {
            this.markDead();
            ci.cancel();
            return;
        }
        int range = Watchdog.entityActivationRange;
        if (range <= 0) return;
        if ((Object) this instanceof PlayerEntity || this.vehicle != null || this.passenger != null) return;
        if (w == null || w.isRemote || w.players == null || w.players.isEmpty()) return;

        // Never throttle AI bots or bosses
        String clsName = this.getClass().getName();
        if (clsName.contains("BotEntity") || clsName.contains("Boss") || clsName.contains("Slider")
                || clsName.contains("ValkyrieQueen") || clsName.contains("FireMonster") || clsName.contains("SunSpirit")) {
            return;
        }

        double rangeSq = (double) range * range;
        @SuppressWarnings("unchecked")
        List<PlayerEntity> pls = (List<PlayerEntity>) w.players;
        for (int i = 0; i < pls.size(); i++) {
            PlayerEntity p = pls.get(i);
            if (p == null) continue;
            double dx = p.x - this.x;
            double dz = p.z - this.z;
            if (dx * dx + dz * dz <= rangeSq) {
                return;
            }
        }

        long mask = ((Object) this instanceof SquidEntity) ? 7L : 3L;
        if (((w.getTime() + this.id) & mask) != 0L) {
            ci.cancel();
        }
    }
}
