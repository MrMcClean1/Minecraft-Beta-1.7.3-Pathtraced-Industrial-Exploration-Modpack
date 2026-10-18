package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.EEBalance;
import net.minecraft.util.crash.CrashReport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Beta closes after a crash without a word in the log (it prints to the console only, which MultiMC doesn't keep):
 * every crash goes into logs/latest.log and into crash-reports/crash-<time>.txt.
 */
@Mixin(CrashReport.class)
public class CrashLogMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void eebalance$log(String description, Throwable t, CallbackInfo ci) {
        EEBalance.LOG.error("The game crashed: " + description, t);
        try {
            java.nio.file.Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("crash-reports");
            java.nio.file.Files.createDirectories(dir);
            java.io.StringWriter w = new java.io.StringWriter();
            w.write("Beta PT Modpack crash, " + java.time.LocalDateTime.now() + "\n" + description + "\n\n");
            if (t != null) t.printStackTrace(new java.io.PrintWriter(w));
            String name = "crash-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss")) + ".txt";
            java.nio.file.Files.writeString(dir.resolve(name), w.toString());
        } catch (Throwable ignored) {}
    }
}
