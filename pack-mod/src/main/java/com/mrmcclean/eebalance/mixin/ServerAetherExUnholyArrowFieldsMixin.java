package com.mrmcclean.eebalance.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Server-only fix for Aether Expansion: EntityLightningUnholyArrow.initDataTracker (method_1310) writes to
 * Beta's client-only trackedPos fields (field_1654, field_1655, field_1656), which threw NoSuchFieldError on
 * dedicated servers whenever a lightning or explosive unholy arrow spawned. Providing those three int fields
 * on the server lets the arrow construct and fly cleanly.
 */
@Pseudo
@Mixin(targets = "io.github.kaosreven.aetherex.entity.projectile.EntityLightningUnholyArrow", remap = false)
public abstract class ServerAetherExUnholyArrowFieldsMixin {
    public int field_1654;
    public int field_1655;
    public int field_1656;
}
