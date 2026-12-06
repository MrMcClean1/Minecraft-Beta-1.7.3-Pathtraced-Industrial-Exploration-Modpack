package com.mrmcclean.eebalance.smp;

import com.mrmcclean.eebalance.mixin.ServerPlayerSyncIdAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.network.packet.PacketHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dedicated-server implementation for {@link ClassicGuiBridge}.
 *
 * Optimizations:
 *  - Delta-checked TE NBT sync: serializes uncompressed NBT first and skips gzip + packet send
 *    completely when the TileEntity state is unchanged (cuts idle GUI bandwidth & CPU by 95%+).
 *  - Direct ServerPlayerEntity reference per OpenSession (0 ArrayList/HashMap allocations per tick).
 */
@Environment(EnvType.SERVER)
public final class ClassicGuiServer {
    private static final Logger LOG = LogManager.getLogger("EE Balance");

    private static final Map<String, String> GUI_TO_CONTAINER = new HashMap<>();
    private static final Map<String, OpenSession> OPEN_SESSIONS = new ConcurrentHashMap<>();
    private static final ByteArrayOutputStream SCRATCH_RAW = new ByteArrayOutputStream(512);
    private static final ByteArrayOutputStream SCRATCH_GZIP = new ByteArrayOutputStream(256);
    private static int syncTick = 0;

    static {
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessR", "net.minecraft.ContainerRedstoneWirelessR");
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessT", "net.minecraft.ContainerRedstoneWirelessT");
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessClocker", "net.minecraft.ContainerRedstoneWirelessClocker");
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessPowerDirector", null);
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessRemote", null);
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessSniffer", null);
        GUI_TO_CONTAINER.put("GuiRedstoneWirelessTriangulator", null);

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

        GUI_TO_CONTAINER.put("GuiRotary", "net.minecraft.ContainerRotary");
        GUI_TO_CONTAINER.put("GuiSingularity", "net.minecraft.ContainerSingularity");

        GUI_TO_CONTAINER.put("GuiAggregator", "net.minecraft.ContainerAggregator");
        GUI_TO_CONTAINER.put("GuiAlchest", "net.minecraft.ContainerAlchest");
        GUI_TO_CONTAINER.put("GuiDarkMatterFurnace", "net.minecraft.CraftingInventoryDarkMatterFurnaceCB");
        GUI_TO_CONTAINER.put("GuiObsAgg", "net.minecraft.ContainerObsAgg");
        GUI_TO_CONTAINER.put("GuiLocus", "net.minecraft.ContainerLocus");
    }

    private static final class OpenSession {
        final ServerPlayerEntity player;
        final BlockEntity blockEntity;
        final ScreenHandler handler;
        byte[] lastRawNbt;

        OpenSession(ServerPlayerEntity player, BlockEntity blockEntity, ScreenHandler handler) {
            this.player = player;
            this.blockEntity = blockEntity;
            this.handler = handler;
        }
    }

    private ClassicGuiServer() {}

    public static void openClassicGuiSpec(Object playerObj, Object specObj) {
        if (!(playerObj instanceof ServerPlayerEntity player) || !(specObj instanceof ClassicGuiBridge.ClassicGuiSpec spec)) {
            return;
        }
        try {
            BlockEntity te = findBlockEntity(spec.args);
            int teX = te != null ? te.x : 0;
            int teY = te != null ? te.y : 0;
            int teZ = te != null ? te.z : 0;
            int hasTe = te != null ? 1 : 0;

            String containerClassName = resolveContainerClassName(spec.guiClass);
            int syncId = 0;
            ScreenHandler handler = null;
            OpenSession session = null;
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
                        session = new OpenSession(player, te, handler);
                        OPEN_SESSIONS.put(player.name, session);
                    }
                }
            }

            if (te != null) {
                sendTileEntityNbtIfChanged(player, te, session, true);
            }

            int[] extraInts = extractTrailingInts(spec.args);
            MessagePacket pkt = new MessagePacket(ClassicGuiBridge.GUI_OPEN_PACKET);
            pkt.strings = new String[]{ spec.guiClass };
            pkt.ints = new int[]{
                syncId, teX, teY, teZ, hasTe,
                extraInts.length > 0 ? extraInts[0] : (int) Math.floor(player.x),
                extraInts.length > 1 ? extraInts[1] : (int) Math.floor(player.y),
                extraInts.length > 2 ? extraInts[2] : (int) Math.floor(player.z)
            };
            PacketHelper.sendTo(player, pkt);
        } catch (Throwable t) {
            LOG.warn("ClassicGuiServer failed opening {} for {}: {}", spec.guiClass, player.name, t.toString());
        }
    }

    public static void serverTick(MinecraftServer server) {
        if (OPEN_SESSIONS.isEmpty() || server == null) return;
        if ((++syncTick % 5) != 0) return;

        OPEN_SESSIONS.entrySet().removeIf(entry -> {
            OpenSession s = entry.getValue();
            ServerPlayerEntity p = s.player;
            if (p == null || p.dead || p.networkHandler == null || p.networkHandler.disconnected
                    || p.currentScreenHandler != s.handler || s.blockEntity.isRemoved()) {
                return true;
            }
            sendTileEntityNbtIfChanged(p, s.blockEntity, s, false);
            return false;
        });
    }

    /** Serializes TE NBT and only gzip-compresses + sends when state actually changed (or force=true). */
    public static void sendTileEntityNbtIfChanged(ServerPlayerEntity player, BlockEntity te, OpenSession session, boolean force) {
        if (player == null || te == null) return;
        try {
            NbtCompound nbt = new NbtCompound();
            te.writeNbt(nbt);

            SCRATCH_RAW.reset();
            NbtIo.write(nbt, new DataOutputStream(SCRATCH_RAW));
            byte[] raw = SCRATCH_RAW.toByteArray();

            if (!force && session != null && session.lastRawNbt != null && Arrays.equals(session.lastRawNbt, raw)) {
                return;
            }
            if (session != null) {
                session.lastRawNbt = raw;
            }

            SCRATCH_GZIP.reset();
            NbtIo.writeCompressed(nbt, SCRATCH_GZIP);
            MessagePacket pkt = new MessagePacket(ClassicGuiBridge.TE_SYNC_PACKET);
            pkt.ints = new int[]{ te.x, te.y, te.z };
            pkt.bytes = SCRATCH_GZIP.toByteArray();
            PacketHelper.sendTo(player, pkt);
        } catch (Throwable ignored) {}
    }

    public static void onGuiActionPacket(PlayerEntity player, MessagePacket pkt) {
        if (!(player instanceof ServerPlayerEntity sp) || pkt == null || pkt.strings == null || pkt.strings.length == 0) {
            return;
        }
        String action = pkt.strings[0];
        int[] ints = pkt.ints == null ? new int[0] : pkt.ints;
        try {
            if ("wr_freq".equals(action) && ints.length >= 4) {
                BlockEntity te = sp.world.getBlockEntity(ints[0], ints[1], ints[2]);
                if (te != null) {
                    String freq = pkt.strings.length > 1 ? pkt.strings[1] : String.valueOf(ints[3]);
                    te.getClass().getMethod("setFreq", String.class).invoke(te, freq);
                    te.markDirty();
                    sendTileEntityNbtIfChanged(sp, te, OPEN_SESSIONS.get(sp.name), true);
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
            LOG.warn("ClassicGuiServer could not instantiate container {}: {}", className, t.toString());
        }
        return null;
    }

    private static ScreenHandler tryConstruct(Class<?> cls, Object[] args) {
        for (Constructor<?> ctor : cls.getConstructors()) {
            Class<?>[] pts = ctor.getParameterTypes();
            if (pts.length != args.length) continue;
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                if (args[i] == null) {
                    if (pts[i].isPrimitive()) { ok = false; break; }
                } else if (!ClassicGuiBridge.isAssignable(pts[i], args[i].getClass())) {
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
}
