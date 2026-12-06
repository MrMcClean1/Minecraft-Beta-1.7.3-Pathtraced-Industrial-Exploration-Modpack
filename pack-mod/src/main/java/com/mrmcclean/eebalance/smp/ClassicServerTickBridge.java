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

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Drives server-side per-tick logic for classic mods whose original OnTickInGame(Minecraft)
 * was client-signature-only:
 *  - IndustrialCraft 2: EnergyNet.onTick(), globalTicker, updateWind(), Jetpack/Electric Jetpack
 *    flight, Rubber Boots fall absorption, Quantum Suit armor, Nano Saber timed energy loss.
 *  - Equivalent Exchange: Dark Matter & Red Matter armor auto-repair tick.
 */
public final class ClassicServerTickBridge {
    private static final Logger LOG = LogManager.getLogger("EE Balance");

    private static boolean initialized = false;
    private static int tickCounter = 0;
    private static final Set<Integer> LOGGED_BAD_ITEMS = ConcurrentHashMap.newKeySet();

    // IC2 reflective handles
    private static boolean ic2Available = false;
    private static Method ic2EnergyNetTick;
    private static Method ic2UpdateWind;
    private static Field ic2GlobalTicker;
    private static Field ic2PlayerField;
    private static Field ic2JetpackItem;
    private static Field ic2JetpackElecItem;
    private static Method ic2UseJetpack;
    private static Method ic2ToggleHover;
    private static Field ic2ToggleTimer;
    private static Field ic2HoverMode;
    private static Method ic2RubBootsAbsorb;
    private static Method ic2QuantumPerform;
    private static Method ic2NanoSaberLoss;

    // EE reflective handles
    private static boolean eeAvailable = false;
    private static Item eeDmHelm, eeDmPlate, eeDmLegs, eeDmBoots;

    private ClassicServerTickBridge() {}

    private static void ensureInit() {
        if (initialized) return;
        initialized = true;
        auditBlockTickTable();
        initIc2();
        initEe();
    }

    /**
     * Guards against stale Block.TICKS_RANDOMLY entries whose Block.BLOCKS[id] slot became null
     * after StationAPI remaps legacy ModLoader block IDs when loading an existing world.
     */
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
            Class<?> modIc2 = Class.forName("net.minecraft.mod_IC2");
            Class<?> energyNet = Class.forName("ic2.EnergyNet");
            ic2EnergyNetTick = energyNet.getMethod("onTick");
            ic2UpdateWind = modIc2.getMethod("updateWind");
            ic2GlobalTicker = modIc2.getField("globalTicker");
            ic2PlayerField = modIc2.getField("player");
            ic2JetpackItem = modIc2.getField("itemArmorJetpack");
            ic2JetpackElecItem = modIc2.getField("itemArmorJetpackElectric");

            Class<?> jetpack = Class.forName("ic2.ItemArmorJetpack");
            ic2UseJetpack = jetpack.getMethod("useJetpack", PlayerEntity.class);
            ic2ToggleHover = jetpack.getMethod("toggleHover");
            ic2ToggleTimer = jetpack.getField("toggleTimer");
            ic2HoverMode = jetpack.getField("hoverMode");

            ic2RubBootsAbsorb = Class.forName("ic2.ItemArmorRubBoots").getMethod("absorbFalling", PlayerEntity.class);
            ic2QuantumPerform = Class.forName("ic2.ItemArmorQuantumSuit").getMethod("performQuantum", PlayerEntity.class);
            ic2NanoSaberLoss = Class.forName("ic2.ItemNanoSaber").getMethod("timedLoss", PlayerEntity.class);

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
            eeDmHelm = readStaticItem(modEe, "darkMatterHelmet");
            eeDmPlate = readStaticItem(modEe, "darkMatterArmor");
            eeDmLegs = readStaticItem(modEe, "darkMatterGreaves");
            eeDmBoots = readStaticItem(modEe, "darkMatterBoots");
            eeAvailable = (eeDmHelm != null || eeDmPlate != null || eeDmLegs != null || eeDmBoots != null);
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
        if ((tickCounter % 10) == 0) {
            sanitizeWorldItemEntities(server);
        }
    }

    /** Repairs or clears dropped ItemEntities with invalid/unmapped itemIds before pickup or chunk save. */
    private static void sanitizeWorldItemEntities(MinecraftServer server) {
        if (server.worlds == null) return;
        for (ServerWorld w : server.worlds) {
            if (w == null || w.entities == null) continue;
            @SuppressWarnings("unchecked")
            List<Entity> list = new ArrayList<>((List<Entity>) w.entities);
            for (Entity e : list) {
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
    }

    private static void tickIc2(MinecraftServer server) {
        try {
            // 1. Global IC2 EnergyNet & wind ticker (once per tick)
            ic2EnergyNetTick.invoke(null);
            int g = ic2GlobalTicker.getInt(null) + 1;
            ic2GlobalTicker.setInt(null, g);
            if ((g & 127) == 0) {
                ic2UpdateWind.invoke(null);
            }
        } catch (Throwable ignored) {}

        if (server.playerManager == null || server.playerManager.players == null) return;
        @SuppressWarnings("unchecked")
        List<ServerPlayerEntity> players = new ArrayList<>((List<ServerPlayerEntity>) server.playerManager.players);
        for (ServerPlayerEntity p : players) {
            if (p == null || p.dead) continue;
            ClassicInputBridge.withPlayer(p.name, () -> tickIc2Player(p));
        }
    }

    private static void tickIc2Player(ServerPlayerEntity player) {
        try {
            ic2PlayerField.set(null, player);

            // Jetpack / Electric Jetpack
            ItemStack chest = player.inventory != null && player.inventory.armor != null && player.inventory.armor.length > 2
                ? player.inventory.armor[2] : null;
            if (chest != null) {
                Item jp = (Item) ic2JetpackItem.get(null);
                Item jpe = (Item) ic2JetpackElecItem.get(null);
                if ((jp != null && chest.itemId == jp.id) || (jpe != null && chest.itemId == jpe.id)) {
                    int tt = ic2ToggleTimer.getInt(null);
                    if (tt > 0) ic2ToggleTimer.setInt(null, tt - 1);
                    // LWJGL key 50 = M (default IC2 hover toggle), key 57 = Space (jump/thrust)
                    if (ClassicInputBridge.isKeyDown(50) && tt <= 0) {
                        ic2ToggleHover.invoke(null);
                    }
                    boolean hover = ic2HoverMode.getBoolean(null);
                    if (ClassicInputBridge.isKeyDown(57) || (hover && player.velocityY < -0.05)) {
                        ic2UseJetpack.invoke(null, player);
                    }
                }
            }

            // Rubber Boots fall absorption
            ic2RubBootsAbsorb.invoke(null, player);

            // Quantum Suit helmet/chest/legs/boots
            ic2QuantumPerform.invoke(null, player);

            // Nano Saber timed energy drain
            ic2NanoSaberLoss.invoke(null, player);
        } catch (Throwable ignored) {}
    }

    private static void tickEe(MinecraftServer server) {
        if (server.playerManager == null || server.playerManager.players == null) return;
        @SuppressWarnings("unchecked")
        List<ServerPlayerEntity> players = new ArrayList<>((List<ServerPlayerEntity>) server.playerManager.players);
        for (ServerPlayerEntity p : players) {
            if (p == null || p.dead || p.inventory == null || p.inventory.armor == null) continue;
            for (ItemStack armor : p.inventory.armor) {
                if (armor == null) continue;
                Item item = armor.getItem();
                if (item != null && (item == eeDmHelm || item == eeDmPlate || item == eeDmLegs || item == eeDmBoots)) {
                    if (armor.getDamage() > 0) {
                        armor.setDamage(armor.getDamage() - 1);
                    }
                }
            }
        }
    }
}
