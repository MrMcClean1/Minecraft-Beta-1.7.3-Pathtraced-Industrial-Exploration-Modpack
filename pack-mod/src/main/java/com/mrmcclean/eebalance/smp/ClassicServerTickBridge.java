package com.mrmcclean.eebalance.smp;

import com.mrmcclean.eebalance.ItemIds;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ServerWorld;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Drives server-side per-tick logic for classic mods whose original OnTickInGame(Minecraft)
 * was client-signature-only (IC2 EnergyNet/wind/Jetpack/Quantum/NanoSaber, EE armor regen).
 *
 * Optimizations:
 *  - Cached MethodHandles (zero reflection Object[] allocations on every tick).
 *  - Cached primitive item IDs for Jetpack/Electric Jetpack & EE armor (no per-tick Field.get).
 *  - Zero-allocation indexed iteration over players and staggered 1-world/sec ItemEntity sweep.
 */
public final class ClassicServerTickBridge {
    private static final Logger LOG = LogManager.getLogger("EE Balance");

    private static boolean initialized = false;
    private static int tickCounter = 0;
    private static int sanitizeWorldCursor = 0;
    private static final Set<Integer> LOGGED_BAD_ITEMS = ConcurrentHashMap.newKeySet();

    // IC2 MethodHandles & cached primitive IDs
    private static boolean ic2Available = false;
    private static MethodHandle ic2EnergyNetTick;
    private static MethodHandle ic2UpdateWind;
    private static Field ic2GlobalTicker;
    private static Field ic2PlayerField;
    private static int ic2JetpackId = -1;
    private static int ic2JetpackElecId = -1;
    private static MethodHandle ic2UseJetpack;
    private static MethodHandle ic2ToggleHover;
    private static Field ic2ToggleTimer;
    private static Field ic2HoverMode;
    private static MethodHandle ic2RubBootsAbsorb;
    private static MethodHandle ic2QuantumPerform;
    private static MethodHandle ic2NanoSaberLoss;

    // EE cached armor item IDs
    private static boolean eeAvailable = false;
    private static int eeDmHelmId = -1, eeDmPlateId = -1, eeDmLegsId = -1, eeDmBootsId = -1;

    private ClassicServerTickBridge() {}

    private static void ensureInit() {
        if (initialized) return;
        initialized = true;
        auditBlockTickTable();
        initIc2();
        initEe();
    }

    private static void auditBlockTickTable() {
        try {
            int len = Math.min(Block.BLOCKS.length, Block.BLOCKS_RANDOM_TICK.length);
            int cleared = 0;
            StringBuilder ids = new StringBuilder();
            for (int i = 0; i < len; i++) {
                if (Block.BLOCKS_RANDOM_TICK[i] && Block.BLOCKS[i] == null) {
                    Block.BLOCKS_RANDOM_TICK[i] = false;
                    if (cleared > 0) ids.append(", ");
                    ids.append(i);
                    cleared++;
                }
            }
            if (cleared > 0) {
                LOG.warn("ClassicServerTickBridge: cleared {} stale BLOCKS_RANDOM_TICK slot(s) with null Block.BLOCKS[id]: [{}]", cleared, ids);
            }
        } catch (Throwable t) {
            LOG.warn("ClassicServerTickBridge: auditBlockTickTable failed: {}", t.toString());
        }
    }

    private static void initIc2() {
        try {
            MethodHandles.Lookup lk = MethodHandles.publicLookup();
            Class<?> modIc2 = Class.forName("net.minecraft.mod_IC2");
            Class<?> energyNet = Class.forName("ic2.EnergyNet");
            ic2EnergyNetTick = lk.unreflect(energyNet.getMethod("onTick"));
            ic2UpdateWind = lk.unreflect(modIc2.getMethod("updateWind"));
            ic2GlobalTicker = modIc2.getField("globalTicker");
            ic2PlayerField = modIc2.getField("player");

            Item jp = readStaticItem(modIc2, "itemArmorJetpack");
            Item jpe = readStaticItem(modIc2, "itemArmorJetpackElectric");
            ic2JetpackId = jp != null ? jp.id : -1;
            ic2JetpackElecId = jpe != null ? jpe.id : -1;

            Class<?> jetpack = Class.forName("ic2.ItemArmorJetpack");
            ic2UseJetpack = lk.unreflect(jetpack.getMethod("useJetpack", PlayerEntity.class));
            ic2ToggleHover = lk.unreflect(jetpack.getMethod("toggleHover"));
            ic2ToggleTimer = jetpack.getField("toggleTimer");
            ic2HoverMode = jetpack.getField("hoverMode");

            ic2RubBootsAbsorb = lk.unreflect(Class.forName("ic2.ItemArmorRubBoots").getMethod("absorbFalling", PlayerEntity.class));
            ic2QuantumPerform = lk.unreflect(Class.forName("ic2.ItemArmorQuantumSuit").getMethod("performQuantum", PlayerEntity.class));
            ic2NanoSaberLoss = lk.unreflect(Class.forName("ic2.ItemNanoSaber").getMethod("timedLoss", PlayerEntity.class));

            ic2Available = true;
            LOG.info("ClassicServerTickBridge: IC2 EnergyNet & equipment server tick active");
        } catch (Throwable t) {
            ic2Available = false;
            LOG.warn("ClassicServerTickBridge: IC2 tick init skipped ({})", t.toString());
        }
    }

    private static void initEe() {
        try {
            Class<?> modEe = Class.forName("net.minecraft.mod_EE");
            Item h = readStaticItem(modEe, "darkMatterHelmet");
            Item p = readStaticItem(modEe, "darkMatterArmor");
            Item l = readStaticItem(modEe, "darkMatterGreaves");
            Item b = readStaticItem(modEe, "darkMatterBoots");
            eeDmHelmId = h != null ? h.id : -1;
            eeDmPlateId = p != null ? p.id : -1;
            eeDmLegsId = l != null ? l.id : -1;
            eeDmBootsId = b != null ? b.id : -1;
            eeAvailable = (eeDmHelmId > 0 || eeDmPlateId > 0 || eeDmLegsId > 0 || eeDmBootsId > 0);
            if (eeAvailable) {
                LOG.info("ClassicServerTickBridge: Equivalent Exchange server armor tick active");
            }
        } catch (Throwable t) {
            eeAvailable = false;
            LOG.warn("ClassicServerTickBridge: EE tick init skipped ({})", t.toString());
        }
    }

    private static Item readStaticItem(Class<?> cls, String fieldName) {
        try {
            Object v = cls.getField(fieldName).get(null);
            return v instanceof Item it ? it : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void serverTick(MinecraftServer server) {
        if (server == null) return;
        ensureInit();
        tickCounter++;

        if (ic2Available) {
            tickIc2(server);
        }
        if (eeAvailable && (tickCounter % 5) == 0) {
            tickEe(server);
        }
        // Staggered 1-world-per-second zero-allocation ItemEntity audit (ItemStackIdFixMixin already fixes at creation/read)
        if ((tickCounter % 20) == 0) {
            sanitizeOneWorldItemEntities(server);
        }
    }

    private static void sanitizeOneWorldItemEntities(MinecraftServer server) {
        if (server.worlds == null || server.worlds.length == 0) return;
        ServerWorld w = server.worlds[(sanitizeWorldCursor++) % server.worlds.length];
        if (w == null || w.entities == null) return;
        @SuppressWarnings("unchecked")
        List<Entity> list = (List<Entity>) w.entities;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (i >= list.size()) continue;
            Entity e = list.get(i);
            if (!(e instanceof ItemEntity ie) || ie.dead) continue;
            ItemStack st = ie.stack;
            if (st == null || st.count <= 0 || st.itemId <= 0) {
                ie.markDead();
                continue;
            }
            if (st.itemId >= Item.ITEMS.length || Item.ITEMS[st.itemId] == null) {
                int fixed = ItemIds.fix(st.itemId);
                if (fixed > 0 && fixed < Item.ITEMS.length && Item.ITEMS[fixed] != null) {
                    st.itemId = fixed;
                } else {
                    if (LOGGED_BAD_ITEMS.add(st.itemId)) {
                        LOG.warn("ClassicServerTickBridge: removed dropped ItemEntity with unmapped itemId={} in dim {}",
                            st.itemId, w.dimension != null ? w.dimension.id : 0);
                    }
                    ie.markDead();
                }
            }
        }
    }

    private static void tickIc2(MinecraftServer server) {
        try {
            ic2EnergyNetTick.invokeExact();
            int g = ic2GlobalTicker.getInt(null) + 1;
            ic2GlobalTicker.setInt(null, g);
            if ((g & 127) == 0) {
                ic2UpdateWind.invokeExact();
            }
        } catch (Throwable ignored) {}

        if (server.playerManager == null || server.playerManager.players == null) return;
        @SuppressWarnings("unchecked")
        List<ServerPlayerEntity> players = (List<ServerPlayerEntity>) server.playerManager.players;
        for (int i = players.size() - 1; i >= 0; i--) {
            if (i >= players.size()) continue;
            ServerPlayerEntity p = players.get(i);
            if (p == null || p.dead) continue;
            ClassicInputBridge.setCurrentPlayer(p.name);
            try {
                tickIc2Player(p);
            } finally {
                ClassicInputBridge.setCurrentPlayer(null);
            }
        }
    }

    private static void tickIc2Player(ServerPlayerEntity player) {
        try {
            ic2PlayerField.set(null, player);

            ItemStack[] armor = player.inventory != null ? player.inventory.armor : null;
            ItemStack chest = (armor != null && armor.length > 2) ? armor[2] : null;
            if (chest != null && (chest.itemId == ic2JetpackId || chest.itemId == ic2JetpackElecId)) {
                int tt = ic2ToggleTimer.getInt(null);
                if (tt > 0) ic2ToggleTimer.setInt(null, tt - 1);
                if (ClassicInputBridge.isKeyDown(50) && tt <= 0) {
                    ic2ToggleHover.invokeExact();
                }
                boolean hover = ic2HoverMode.getBoolean(null);
                if (ClassicInputBridge.isKeyDown(57) || (hover && player.velocityY < -0.05)) {
                    ic2UseJetpack.invokeExact((PlayerEntity) player);
                }
            }

            ic2RubBootsAbsorb.invokeExact((PlayerEntity) player);
            ic2QuantumPerform.invokeExact((PlayerEntity) player);
            ic2NanoSaberLoss.invokeExact((PlayerEntity) player);
        } catch (Throwable ignored) {}
    }

    private static void tickEe(MinecraftServer server) {
        if (server.playerManager == null || server.playerManager.players == null) return;
        @SuppressWarnings("unchecked")
        List<ServerPlayerEntity> players = (List<ServerPlayerEntity>) server.playerManager.players;
        for (int i = players.size() - 1; i >= 0; i--) {
            if (i >= players.size()) continue;
            ServerPlayerEntity p = players.get(i);
            if (p == null || p.dead || p.inventory == null || p.inventory.armor == null) continue;
            ItemStack[] armors = p.inventory.armor;
            for (int slot = 0; slot < armors.length; slot++) {
                ItemStack armor = armors[slot];
                if (armor == null) continue;
                int id = armor.itemId;
                if ((id == eeDmHelmId || id == eeDmPlateId || id == eeDmLegsId || id == eeDmBootsId)
                        && armor.getDamage() > 0) {
                    armor.setDamage(armor.getDamage() - 1);
                }
            }
        }
    }
}
