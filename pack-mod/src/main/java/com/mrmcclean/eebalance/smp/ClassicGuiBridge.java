package com.mrmcclean.eebalance.smp;

import com.mrmcclean.eebalance.mixin.ServerPlayerSyncIdAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.modificationstation.stationapi.api.event.registry.MessageListenerRegistryEvent;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.network.packet.PacketHelper;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.util.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Universal SMP GUI & TileEntity state bridge for classic ModLoader/Forge mods
 * (Wireless Redstone + addons, IndustrialCraft 2, Advanced Machines, Equivalent Exchange).
 *
 * Transcompiled server mods rewrite `new GuiX(args...)` to {@link #createSpec(String, Object[])}
 * and `ModLoader.OpenGUI(player, gui)` to {@link #openClassicGuiSpec(Object, Object)}.
 * On the server, this opens the matching Container (ScreenHandler), attaches the ServerPlayerEntity
 * as a listener for full vanilla slot/progress synchronization, sends compressed TileEntity NBT,
 * and tells the client to open the original authentic GuiX screen bound to the same syncId.
 */
public final class ClassicGuiBridge {
    private static final Logger LOG = LogManager.getLogger("EE Balance");

    public static final Identifier GUI_OPEN_PACKET = Identifier.of("eebalance:classic_gui_open");
    public static final Identifier TE_SYNC_PACKET = Identifier.of("eebalance:classic_te_sync");
    public static final Identifier GUI_ACTION_PACKET = Identifier.of("eebalance:classic_gui_action");

    /** Explicit mapping from client Gui internal name -> runtime Container class name (null = non-container screen). */
    private static final Map<String, String> GUI_TO_CONTAINER = new HashMap<>();

    /** Tracks each player's currently open bridged BlockEntity so we periodically sync live energy/progress NBT. */
    private static final Map<String, OpenSession> OPEN_SESSIONS = new ConcurrentHashMap<>();
    private static int syncTick = 0;

    static {
        // Wireless Redstone + addons
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessR", "net.minecraft.ContainerRedstoneWirelessR");
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessT", "net.minecraft.ContainerRedstoneWirelessT");
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessClocker", "net.minecraft.ContainerRedstoneWirelessClocker");
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessPowerDirector", null);
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessRemote", null);
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessSniffer", null);
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessTriangulator", null);

        // IndustrialCraft 2 v1.00 (21 GUIs)
        GUI_TO_CONTAINER.put("ic2/GuiElectricBlock", "ic2.ContainerElectricBlock");
        GUI_TO_CONTAINER.put("ic2/GuiGenerator", "ic2.ContainerBaseGenerator");
        GUI_TO_CONTAINER.put("ic2/GuiGeoGenerator", "ic2.ContainerBaseGenerator");
        GUI_TO_CONTAINER.put("ic2/GuiWaterGenerator", "ic2.ContainerWaterGenerator");
        GUI_TO_CONTAINER.put("ic2/GuiSolarGenerator", "ic2.ContainerSolarGenerator");
        GUI_TO_CONTAINER.put("ic2/GuiWindGenerator", "ic2.ContainerWindGenerator");
        GUI_TO_CONTAINER.put("ic2/GuiNuclearReactor", "ic2.ContainerNuclearReactor");
        GUI_TO_CONTAINER.put("ic2/GuiIronFurnace", "ic2.ContainerIronFurnace");
        GUI_TO_CONTAINER.put("ic2/GuiElecFurnace", "ic2.ContainerElectricMachine");
        GUI_TO_CONTAINER.put("ic2/GuiMacerator", "ic2.ContainerElectricMachine");
        GUI_TO_CONTAINER.put("ic2/GuiExtractor", "ic2.ContainerElectricMachine");
        GUI_TO_CONTAINER.put("ic2/GuiCompressor", "ic2.ContainerElectricMachine");
        GUI_TO_CONTAINER.put("ic2/GuiRecycler", "ic2.ContainerElectricMachine");
        GUI_TO_CONTAINER.put("ic2/GuiCanner", "ic2.ContainerCanner");
        GUI_TO_CONTAINER.put("ic2/GuiMiner", "ic2.ContainerMiner");
        GUI_TO_CONTAINER.put("ic2/GuiPump", "ic2.ContainerPump");
        GUI_TO_CONTAINER.put("ic2/GuiElectrolyzer", "ic2.ContainerElectrolyzer");
        GUI_TO_CONTAINER.put("ic2/GuiInduction", "ic2.ContainerInduction");
        GUI_TO_CONTAINER.put("ic2/GuiMatter", "ic2.ContainerMatter");
        GUI_TO_CONTAINER.put("ic2/GuiTradeOMatOpen", "ic2.ContainerTradeOMatOpen");
        GUI_TO_CONTAINER.put("ic2/GuiTradeOMatClosed", "ic2.ContainerTradeOMatClosed");

        // Advanced Machines (IC2 addon)
        GUI_TO_CONTAINER.put("GuiRotary", "net.minecraft.ContainerRotary");
        GUI_TO_CONTAINER.put("GuiSingularity", "net.minecraft.ContainerSingularity");

        // Equivalent Exchange 3.55
        GUI_TO_CONTAINER.put("GuiAggregator", "net.minecraft.ContainerAggregator");
        GUI_TO_CONTAINER.put("GuiAlchest", "net.minecraft.ContainerAlchest");
        GUI_TO_CONTAINER.put("GuiDarkMatterFurnace", "net.minecraft.CraftingInventoryDarkMatterFurnaceCB");
        GUI_TO_CONTAINER.put("GuiObsAgg", "net.minecraft.ContainerObsAgg");
        GUI_TO_CONTAINER.put("GuiLocus", "net.minecraft.ContainerLocus");
    }

    public static final class ClassicGuiSpec {
        public final String guiClass;
        public final Object[] args;

        public ClassicGuiSpec(String guiClass, Object[] args) {
            this.guiClass = guiClass;
            this.args = args == null ? new Object[0] : args;
        }
    }

    private static final class OpenSession {
        final int syncId;
        final BlockEntity blockEntity;
        final ScreenHandler handler;

        OpenSession(int syncId, BlockEntity blockEntity, ScreenHandler handler) {
            this.syncId = syncId;
            this.blockEntity = blockEntity;
            this.handler = handler;
        }
    }

    /** Called by transcompiled server mods in place of `new GuiX(args...)`. */
    public static Object createSpec(String guiClass, Object[] args) {
        return new ClassicGuiSpec(guiClass, args);
    }

    /** Called by transcompiled server mods in place of `ModLoader.OpenGUI(player, gui)`. */
    public static void openClassicGuiSpec(Object playerObj, Object specObj) {
        if (!(playerObj instanceof ServerPlayerEntity player) || !(specObj instanceof ClassicGuiSpec spec)) {
            return;
        }
        try {
            BlockEntity te = findBlockEntity(spec.args);
            int teX = te != null ? te.x : 0;
            int teY = te != null ? te.y : 0;
            int teZ = te != null ? te.z : 0;
            int hasTe = te != null ? 1 : 0;

            // Check if this GUI has a server-side Container (ScreenHandler)
            String containerClassName = resolveContainerClassName(spec.guiClass);
            int syncId = 0;
            ScreenHandler handler = null;
            if (containerClassName != null) {
                handler = instantiateContainer(containerClassName, player, te, spec.args);
                if (handler != null) {
                    ServerPlayerSyncIdAccessor acc = (ServerPlayerSyncIdAccessor) player;
                    acc.eebalance$incrementScreenHandlerSyncId();
                    syncId = acc.eebalance$getScreenHandlerSyncId();
                    handler.syncId = syncId;
                    player.currentScreenHandler = handler;
                    handler.addListener(player);
                    if (te != null) {
                        OPEN_SESSIONS.put(player.name, new OpenSession(syncId, te, handler));
                    }
                }
            }

            // Send initial TileEntity NBT snapshot first so client GUI has fresh energy/progress/frequency state
            if (te != null) {
                sendTileEntityNbt(player, te);
            }

            // Extract optional integer coordinates for item-based GUIs (e.g. WirelessRemote / Triangulator)
            int[] extraInts = extractTrailingInts(spec.args);
            MessagePacket pkt = new MessagePacket(GUI_OPEN_PACKET);
            pkt.strings = new String[]{ spec.guiClass };
            pkt.ints = new int[]{
                syncId, teX, teY, teZ, hasTe,
                extraInts.length > 0 ? extraInts[0] : (int) Math.floor(player.x),
                extraInts.length > 1 ? extraInts[1] : (int) Math.floor(player.y),
                extraInts.length > 2 ? extraInts[2] : (int) Math.floor(player.z)
            };
            PacketHelper.sendTo(player, pkt);
        } catch (Throwable t) {
            LOG.warn("ClassicGuiBridge failed opening {} for {}: {}", spec.guiClass, player.name, t.toString());
        }
    }

    /** Periodic server tick: syncs live TileEntity NBT to players who have a classic machine GUI open. */
    public static void serverTick(MinecraftServer server) {
        if (OPEN_SESSIONS.isEmpty() || server == null || server.playerManager == null) return;
        if ((++syncTick % 5) != 0) return;

        @SuppressWarnings("unchecked")
        List<ServerPlayerEntity> players = new ArrayList<>((List<ServerPlayerEntity>) server.playerManager.players);
        Map<String, ServerPlayerEntity> byName = new HashMap<>();
        for (ServerPlayerEntity p : players) {
            if (p != null) byName.put(p.name, p);
        }

        OPEN_SESSIONS.entrySet().removeIf(entry -> {
            ServerPlayerEntity p = byName.get(entry.getKey());
            OpenSession s = entry.getValue();
            if (p == null || p.dead || p.currentScreenHandler != s.handler || s.blockEntity.isRemoved()) {
                return true;
            }
            sendTileEntityNbt(p, s.blockEntity);
            return false;
        });
    }

    public static void sendTileEntityNbt(ServerPlayerEntity player, BlockEntity te) {
        if (player == null || te == null) return;
        try {
            NbtCompound nbt = new NbtCompound();
            te.writeNbt(nbt);
            ByteArrayOutputStream baos = new ByteArrayOutputStream(256);
            NbtIo.writeCompressed(nbt, baos);
            MessagePacket pkt = new MessagePacket(TE_SYNC_PACKET);
            pkt.ints = new int[]{ te.x, te.y, te.z };
            pkt.bytes = baos.toByteArray();
            PacketHelper.sendTo(player, pkt);
        } catch (Throwable ignored) {}
    }

    @EventListener
    public void registerMessages(MessageListenerRegistryEvent event) {
        Registry.register(event.registry, GUI_OPEN_PACKET, ClassicGuiBridge::onGuiOpenPacket);
        Registry.register(event.registry, TE_SYNC_PACKET, ClassicGuiBridge::onTeSyncPacket);
        Registry.register(event.registry, GUI_ACTION_PACKET, ClassicGuiBridge::onGuiActionPacket);
    }

    private static void onGuiOpenPacket(PlayerEntity player, MessagePacket pkt) {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT && pkt != null) {
            ClassicGuiClient.handleGuiOpen(pkt);
        }
    }

    private static void onTeSyncPacket(PlayerEntity player, MessagePacket pkt) {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT && pkt != null) {
            ClassicGuiClient.handleTeSync(pkt);
        }
    }

    private static void onGuiActionPacket(PlayerEntity player, MessagePacket pkt) {
        if (!(player instanceof ServerPlayerEntity sp) || pkt == null || pkt.strings == null || pkt.strings.length == 0) {
            return;
        }
        String action = pkt.strings[0];
        int[] ints = pkt.ints == null ? new int[0] : pkt.ints;
        try {
            if ("wr_freq".equals(action) && ints.length >= 4) {
                // Wireless Redstone frequency change on TileEntity at (x, y, z)
                BlockEntity te = sp.world.getBlockEntity(ints[0], ints[1], ints[2]);
                if (te != null) {
                    String freq = pkt.strings.length > 1 ? pkt.strings[1] : String.valueOf(ints[3]);
                    te.getClass().getMethod("setFreq", String.class).invoke(te, freq);
                    te.markDirty();
                    sendTileEntityNbt(sp, te);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static BlockEntity findBlockEntity(Object[] args) {
        for (Object a : args) {
            if (a instanceof BlockEntity be) return be;
        }
        return null;
    }

    private static int[] extractTrailingInts(Object[] args) {
        List<Integer> list = new ArrayList<>();
        for (Object a : args) {
            if (a instanceof Integer iv) list.add(iv);
        }
        int[] arr = new int[list.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = list.get(i);
        return arr;
    }

    private static String resolveContainerClassName(String guiClass) {
        if (GUI_TO_CONTAINER.containsKey(guiClass)) {
            return GUI_TO_CONTAINER.get(guiClass);
        }
        // Fallback convention: "pkg/GuiFoo" -> "pkg.ContainerFoo", "GuiFoo" -> "net.minecraft.ContainerFoo"
        int slash = guiClass.lastIndexOf('/');
        String pkg = slash > 0 ? guiClass.substring(0, slash).replace('/', '.') : "net.minecraft";
        String simple = slash > 0 ? guiClass.substring(slash + 1) : guiClass;
        if (simple.startsWith("Gui")) {
            return pkg + ".Container" + simple.substring(3);
        }
        return null;
    }

    private static ScreenHandler instantiateContainer(String className, ServerPlayerEntity player, BlockEntity te, Object[] specArgs) {
        try {
            Class<?> cls = Class.forName(className);
            // Try matching constructor against (player.inventory, te), then specArgs, then (Inventory, Inventory)
            Object[][] candidates = new Object[][]{
                specArgs,
                new Object[]{ player.inventory, te },
                new Object[]{ (Inventory) player.inventory, te },
                new Object[]{ player, te }
            };
            for (Object[] cArgs : candidates) {
                if (cArgs == null) continue;
                ScreenHandler sh = tryConstruct(cls, cArgs);
                if (sh != null) return sh;
            }
        } catch (Throwable t) {
            LOG.warn("ClassicGuiBridge could not instantiate container {}: {}", className, t.toString());
        }
        return null;
    }

    static ScreenHandler tryConstruct(Class<?> cls, Object[] args) {
        for (Constructor<?> ctor : cls.getConstructors()) {
            Class<?>[] pts = ctor.getParameterTypes();
            if (pts.length != args.length) continue;
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                if (args[i] == null) {
                    if (pts[i].isPrimitive()) { ok = false; break; }
                } else if (!isAssignable(pts[i], args[i].getClass())) {
                    ok = false; break;
                }
            }
            if (ok) {
                try {
                    Object obj = ctor.newInstance(args);
                    if (obj instanceof ScreenHandler sh) return sh;
                } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    static boolean isAssignable(Class<?> target, Class<?> actual) {
        if (target.isAssignableFrom(actual)) return true;
        if (target == int.class && actual == Integer.class) return true;
        if (target == boolean.class && actual == Boolean.class) return true;
        if (target == float.class && actual == Float.class) return true;
        if (target == double.class && actual == Double.class) return true;
        if (target == long.class && actual == Long.class) return true;
        if (target == byte.class && actual == Byte.class) return true;
        if (target == short.class && actual == Short.class) return true;
        return false;
    }
}
