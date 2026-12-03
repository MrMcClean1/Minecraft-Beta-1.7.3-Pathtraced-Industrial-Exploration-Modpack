package com.mrmcclean.packtest;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.modificationstation.stationapi.api.client.registry.EntityHandlerRegistry;
import net.modificationstation.stationapi.api.client.registry.MobHandlerRegistry;
import net.modificationstation.stationapi.api.server.entity.MobSpawnDataProvider;
import net.modificationstation.stationapi.api.server.entity.StationSpawnDataProvider;
import net.modificationstation.stationapi.api.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;

/**
 * Multiplayer: an entity a server describes with StationAPI's spawn data names the client handler that shows it. A
 * name the client hasn't registered crashes every player near one (the Aether's mini cloud said aether:MiniCloud,
 * its handler is aether:Minicloud). Here every listed entity with spawn data is made and its handler looked up.
 */
final class SpawnHandlers {
    private SpawnHandlers() {}

    static void run(Minecraft mc) {
        Set<Class<?>> classes = new java.util.LinkedHashSet<>();
        try {
            for (var f : net.minecraft.entity.EntityRegistry.class.getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                for (Map.Entry<?, ?> e : ((Map<?, ?>) f.get(null)).entrySet()) {
                    if (e.getKey() instanceof Class<?> c) classes.add(c);
                    if (e.getValue() instanceof Class<?> c) classes.add(c);
                }
            }
        } catch (Throwable t) { check(false, "couldn't read the entity list: " + t); return; }
        int n = 0;
        Set<String> ok = new TreeSet<>(), unmade = new TreeSet<>();
        List<String> bad = new ArrayList<>();
        for (Class<?> c : classes) {
            if (!StationSpawnDataProvider.class.isAssignableFrom(c) || java.lang.reflect.Modifier.isAbstract(c.getModifiers())) continue;
            Entity e;
            try { e = make(c, mc.world); }
            catch (Throwable t) { bad.add(c.getSimpleName() + " (couldn't be made: " + t + ")"); continue; }
            if (e == null) { unmade.add(c.getSimpleName()); continue; }
            n++;
            Identifier id = ((StationSpawnDataProvider) e).getHandlerIdentifier();
            boolean mob = e instanceof MobSpawnDataProvider;
            Object handler = mob ? MobHandlerRegistry.INSTANCE.get(id) : EntityHandlerRegistry.INSTANCE.get(id);
            if (handler == null && NOT_SENT.contains(c.getSimpleName())) note(c.getSimpleName() + ": no client handler; servers don't send it (players don't see it)");
            else if (handler == null) bad.add(c.getSimpleName() + " names " + (mob ? "mob" : "entity") + " handler " + id + ", which isn't registered");
            else ok.add(id.toString());
        }
        note(n + " entities with spawn data; handlers found: " + ok);
        if (!unmade.isEmpty()) note("no constructor taking a world (and x, y, z), not checked: " + unmade);
        check(bad.isEmpty(), "every entity a server sends names a client handler that exists" + (bad.isEmpty() ? "" : ": " + bad));
    }

    // the server never tracks these (EE Balance's ServerEntityTrackingMixin): their mod gave clients no handler
    private static final Set<String> NOT_SENT = Set.of("EntityHomeShot");

    private static Entity make(Class<?> c, net.minecraft.world.World w) throws Exception {
        try { return (Entity) c.getConstructor(net.minecraft.world.World.class).newInstance(w); } catch (NoSuchMethodException ignored) {}
        try { return (Entity) c.getConstructor(net.minecraft.world.World.class, double.class, double.class, double.class).newInstance(w, 0.0, 100.0, 0.0); } catch (NoSuchMethodException ignored) {}
        return null;
    }
}
