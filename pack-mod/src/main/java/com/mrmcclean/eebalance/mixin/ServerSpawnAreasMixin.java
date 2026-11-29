package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.blocks.SpawnAreas;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A server loads every dimension's spawn area at startup and keeps it loaded forever (about 289 chunks each, the
 * Nether, Skylands and Aether too, with nobody there). Only the Overworld's now (SpawnAreas); other-dimension-spawns=true
 * in server.properties brings Beta's way back.
 */
@Mixin(MinecraftServer.class)
public class ServerSpawnAreasMixin {
    @Redirect(method = "loadWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/ServerProperties;getProperty(Ljava/lang/String;Z)Z"))
    private boolean eebalance$otherSpawns(ServerProperties properties, String key, boolean def) {
        boolean v = properties.getProperty(key, def);
        if (!"allow-nether".equals(key)) return v; // (spawn-monsters is read here too)
        SpawnAreas.keepOthers = properties.getProperty("other-dimension-spawns", false);
        return v && SpawnAreas.keepOthers; // false: the other dimensions' spawn areas aren't prepared at startup
    }
}
