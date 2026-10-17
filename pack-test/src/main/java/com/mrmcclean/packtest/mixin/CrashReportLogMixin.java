package com.mrmcclean.packtest.mixin;

import net.minecraft.util.crash.CrashReport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Beta closes after a crash without a word in the log: log every crash report made. */
@Mixin(CrashReport.class)
public class CrashReportLogMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void packtest$log(String description, Throwable t, CallbackInfo ci) {
        com.mrmcclean.packtest.PackTest.LOG.error("The game crashed: " + description, t);
    }
}
