package com.mrmcclean.eebalance.smp;

import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.event.registry.EntityHandlerRegistryEvent;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.server.event.entity.TrackEntityEvent;
import net.modificationstation.stationapi.api.util.Identifier;

import java.lang.reflect.Constructor;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * StationAPI SMP entity spawn & tracking bridge for all classic non-mob mod entities
 * (Elevator, WeaponMod, IndustrialCraft 2, Equivalent Exchange).
 *
 * Paired with {@link ClassicSmpTransformer}, which injects EntitySpawnDataProvider onto
 * each entity class at classload time so EntityTrackerEntry uses StationAPI custom spawn packets.
 */
public final class ClassicEntityBridge {
    /** Runtime internal class name (slash form) -> StationAPI handler Identifier string. */
    public static final Map<String, String> CLASSIC_ENTITY_IDS = new LinkedHashMap<>();

    static {
        // Elevator
        CLASSIC_ENTITY_IDS.put("net/minecraft/movingElevator", "eebalance:moving_elevator");

        // Balkon's WeaponMod (8 projectiles)
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityBlowgunDart", "eebalance:wm_blowgun_dart");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityCrossbowBolt", "eebalance:wm_crossbow_bolt");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityDynamite", "eebalance:wm_dynamite");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityFlail", "eebalance:wm_flail");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityJavelin", "eebalance:wm_javelin");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityKnife", "eebalance:wm_knife");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityMusketBullet", "eebalance:wm_musket_bullet");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntitySpear", "eebalance:wm_spear");

        // IndustrialCraft 2 (3 explosives/projectiles)
        CLASSIC_ENTITY_IDS.put("ic2/EntityDynamite", "eebalance:ic2_dynamite");
        CLASSIC_ENTITY_IDS.put("ic2/EntityIC2Explosive", "eebalance:ic2_explosive");
        CLASSIC_ENTITY_IDS.put("ic2/EntityMiningLaser", "eebalance:ic2_mining_laser");

        // Equivalent Exchange 3.55 (8 projectiles/explosives)
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityGrimArrow", "eebalance:ee_grim_arrow");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityHyperkinesis", "eebalance:ee_hyperkinesis");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityLavaEssence", "eebalance:ee_lava_essence");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityNovaPrimed", "eebalance:ee_nova_primed");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityPhilosopherEssence", "eebalance:ee_phil_essence");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityPyrokinesis", "eebalance:ee_pyrokinesis");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityWaterEssence", "eebalance:ee_water_essence");
        CLASSIC_ENTITY_IDS.put("net/minecraft/EntityWindEssence", "eebalance:ee_wind_essence");
    }

    @EventListener
    public void registerEntityHandlers(EntityHandlerRegistryEvent event) {
        for (Map.Entry<String, String> entry : CLASSIC_ENTITY_IDS.entrySet()) {
            String dotName = entry.getKey().replace('/', '.');
            Identifier id = Identifier.of(entry.getValue());
            registerFactory(event, id, dotName);
        }
    }

    private static void registerFactory(EntityHandlerRegistryEvent event, Identifier id, String className) {
        Registry.register(event.registry, id, (world, x, y, z) -> createEntity(className, world, x, y, z));
    }

    private static Entity createEntity(String className, World world, double x, double y, double z) {
        try {
            Class<?> cls = Class.forName(className);
            try {
                Constructor<?> c4 = cls.getConstructor(World.class, double.class, double.class, double.class);
                return (Entity) c4.newInstance(world, x, y, z);
            } catch (NoSuchMethodException ignored) {}
            Constructor<?> c1 = cls.getConstructor(World.class);
            Entity e = (Entity) c1.newInstance(world);
            e.setPosition(x, y, z);
            return e;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @EventListener
    public void trackEntities(TrackEntityEvent event) {
        if (event.entityToTrack == null) return;
        String internal = event.entityToTrack.getClass().getName().replace('.', '/');
        if (CLASSIC_ENTITY_IDS.containsKey(internal)) {
            // Fast projectile/moving-platform tracking: range 64, interval 2 ticks, send velocity
            event.track(64, 2, true);
        }
    }
}
