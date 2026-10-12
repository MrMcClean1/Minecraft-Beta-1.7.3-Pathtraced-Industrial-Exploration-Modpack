package com.alexmcclellan.eebalance.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * What Balkon's WeaponMod 5.2.1 adds to Minecraft's LivingEntity class, which it replaces outright (the pack leaves
 * that file out, as replacing a Minecraft class would undo StationAPI's and other mods' changes to it):
 *   fKnockBack: how hard the next hit knocks this creature back (heavy weapons raise it; back to 0.4 after)
 *   sickness: blowgun darts' poison; while it lasts the creature slows down, gives off smoke and now and then takes
 *   1 damage, losing a level every 10 to 15 seconds
 * The field names are WeaponMod's own, so its classes find them.
 */
@Mixin(LivingEntity.class)
public abstract class WeaponModLivingMixin extends Entity {
    @Shadow protected float movementSpeed;

    public float fKnockBack = 0.4f;
    public int sickness;
    private int eebalance$sicknessTimer;
    private float eebalance$speedBefore = -1; // the creature's own speed, put back when the poison wears off

    private WeaponModLivingMixin() { super(null); }

    @ModifyConstant(method = "applyKnockback", constant = @Constant(floatValue = 0.4f))
    private float eebalance$weaponKnockback(float vanilla) {
        return fKnockBack;
    }

    @Inject(method = "applyKnockback", at = @At("TAIL"))
    private void eebalance$resetKnockback(Entity attacker, int damage, double dx, double dz, CallbackInfo ci) {
        fKnockBack = 0.4f;
    }

    @Inject(method = "baseTick", at = @At("TAIL"))
    private void eebalance$sickness(CallbackInfo ci) {
        if (sickness <= 0 || !isAlive()) return;
        if (eebalance$speedBefore < 0) eebalance$speedBefore = movementSpeed;
        movementSpeed = 0.3f;
        eebalance$sicknessTimer++;
        for (int i = 0; i < sickness; i++)
            world.addParticle("smoke", x + random.nextFloat() - random.nextFloat(), y + random.nextFloat() - random.nextFloat() + 0.8,
                    z + random.nextFloat() - random.nextFloat(), velocityX, velocityY, velocityZ);
        if (random.nextInt(20) == 1) damage(null, 1);
        if (eebalance$sicknessTimer > 200 + random.nextInt(100)) {
            sickness--;
            eebalance$sicknessTimer = 0;
            if (sickness <= 0) { movementSpeed = eebalance$speedBefore; eebalance$speedBefore = -1; }
        }
    }
}
