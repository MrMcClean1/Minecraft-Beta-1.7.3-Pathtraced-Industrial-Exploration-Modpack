package com.mrmcclean.eebalance.smp;

import com.mrmcclean.eebalance.EEBalance;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.event.registry.DimensionRegistryEvent;
import net.modificationstation.stationapi.api.event.registry.MobHandlerRegistryEvent;
import net.modificationstation.stationapi.api.mod.entrypoint.EntrypointManager;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.server.event.entity.TrackEntityEvent;
import net.modificationstation.stationapi.api.util.Identifier;
import net.modificationstation.stationapi.api.util.Namespace;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;

/**
 * Common (client + server) StationAPI entrypoint for Twilight Forest 1.4 SMP support.
 * All server-only types (ServerPlayerEntity, MinecraftServer, ServerWorld) live in
 * {@link TwilightForestServer} so this entrypoint loads cleanly on Beta 1.7.3 clients.
 */
public final class TwilightForestSmp {
    public static final Identifier TWILIGHT_DIM_ID = Namespace.of("mod_TwilightForest").id("7");
    public static final Identifier OVERWORLD_DIM_ID = Identifier.of("overworld");

    public static final Identifier TF_DEER_ID = Identifier.of("eebalance:tf_deer");
    public static final Identifier TF_BOAR_ID = Identifier.of("eebalance:tf_boar");
    public static final Identifier TF_BIGHORN_ID = Identifier.of("eebalance:tf_bighorn");

    static { EntrypointManager.registerLookup(MethodHandles.lookup()); }

    static Class<?> findClass(String simple) {
        for (String n : new String[]{"net.minecraft." + simple, simple}) {
            try { return Class.forName(n, true, TwilightForestSmp.class.getClassLoader()); } catch (Throwable ignored) {}
        }
        return null;
    }

    @EventListener
    public void registerDimensions(DimensionRegistryEvent event) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) return;
        TwilightForestServer.registerDimension(event);
    }

    @EventListener
    public void registerMobHandlers(MobHandlerRegistryEvent event) {
        registerMob(event, TF_DEER_ID, "EntityTwilightDeer");
        registerMob(event, TF_BOAR_ID, "EntityTwilightBoar");
        registerMob(event, TF_BIGHORN_ID, "EntityTwilightBighorn");
    }

    private static void registerMob(MobHandlerRegistryEvent event, Identifier id, String simpleName) {
        if (event.registry.get(id) != null) return;
        Class<?> cls = findClass(simpleName);
        if (cls == null) return;
        try {
            Constructor<?> ctor = cls.getConstructor(World.class);
            Registry.register(event.registry, id, world -> {
                try { return (LivingEntity) ctor.newInstance(world); } catch (Throwable t) { return null; }
            });
        } catch (Throwable t) {
            EEBalance.LOG.warn("Twilight Forest SMP: couldn't register mob handler {}: {}", simpleName, t.toString());
        }
    }

    private static final ClassValue<Boolean> IS_TF_MOB = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String n = type.getSimpleName();
            return "EntityTwilightDeer".equals(n) || "EntityTwilightBoar".equals(n) || "EntityTwilightBighorn".equals(n);
        }
    };

    @EventListener
    public void trackEntities(TrackEntityEvent event) {
        if (event.entityToTrack != null && IS_TF_MOB.get(event.entityToTrack.getClass())) {
            event.track(80, 3, true);
        }
    }
}
