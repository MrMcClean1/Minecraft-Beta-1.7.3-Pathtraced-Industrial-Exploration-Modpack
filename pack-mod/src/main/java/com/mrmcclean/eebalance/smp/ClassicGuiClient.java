package com.mrmcclean.eebalance.smp;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.network.packet.PacketHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Constructor;

/**
 * Client-side counterpart to {@link ClassicGuiBridge}.
 * Receives `eebalance:classic_gui_open` and `eebalance:classic_te_sync`, updates client-side
 * BlockEntity NBT, instantiates the real original classic GuiScreen, and binds its ScreenHandler syncId.
 */
@Environment(EnvType.CLIENT)
public final class ClassicGuiClient {
    private static final Logger LOG = LogManager.getLogger("EE Balance");

    private ClassicGuiClient() {}

    @SuppressWarnings("deprecation")
    private static Minecraft mc() {
        return (Minecraft) FabricLoader.getInstance().getGameInstance();
    }

    public static void handleTeSync(MessagePacket pkt) {
        if (pkt == null || pkt.ints == null || pkt.ints.length < 3 || pkt.bytes == null || pkt.bytes.length == 0) {
            return;
        }
        Minecraft mc = mc();
        if (mc == null || mc.world == null) return;
        try {
            BlockEntity te = mc.world.getBlockEntity(pkt.ints[0], pkt.ints[1], pkt.ints[2]);
            if (te == null) return;
            NbtCompound nbt = NbtIo.readCompressed(new ByteArrayInputStream(pkt.bytes));
            if (nbt != null) {
                te.readNbt(nbt);
            }
        } catch (Throwable ignored) {}
    }

    public static void handleGuiOpen(MessagePacket pkt) {
        if (pkt == null || pkt.strings == null || pkt.strings.length == 0 || pkt.ints == null || pkt.ints.length < 8) {
            return;
        }
        Minecraft mc = mc();
        if (mc == null || mc.player == null || mc.world == null) return;

        String guiInternal = pkt.strings[0];
        int syncId = pkt.ints[0];
        int teX = pkt.ints[1], teY = pkt.ints[2], teZ = pkt.ints[3];
        boolean hasTe = pkt.ints[4] != 0;
        int ex = pkt.ints[5], ey = pkt.ints[6], ez = pkt.ints[7];

        try {
            String fullClassName = guiInternal.indexOf('/') >= 0
                ? guiInternal.replace('/', '.')
                : "net.minecraft." + guiInternal;
            Class<?> guiClass = Class.forName(fullClassName);
            BlockEntity te = hasTe ? mc.world.getBlockEntity(teX, teY, teZ) : null;
            ItemStack held = mc.player.getHand();

            Object[][] candidates = new Object[][]{
                new Object[]{ mc.player.inventory, te },
                new Object[]{ te },
                new Object[]{ held, mc.world, mc.player, ex, ey, ez },
                new Object[]{ mc.player.inventory, mc.world, ex, ey, ez },
                new Object[]{}
            };

            Screen screen = null;
            for (Object[] args : candidates) {
                screen = tryConstructScreen(guiClass, args);
                if (screen != null) break;
            }
            if (screen == null) {
                LOG.warn("ClassicGuiClient could not match constructor for {}", fullClassName);
                return;
            }

            mc.setScreen(screen);
            if (syncId != 0 && mc.player.currentScreenHandler != null) {
                mc.player.currentScreenHandler.syncId = syncId;
            }
        } catch (Throwable t) {
            LOG.warn("ClassicGuiClient failed opening {}: {}", guiInternal, t.toString());
        }
    }

    public static void sendWirelessFreq(Object teObj, String freq) {
        if (!(teObj instanceof BlockEntity te) || freq == null) return;
        Minecraft mc = mc();
        if (mc == null || mc.world == null || !mc.world.isRemote) return;
        try {
            MessagePacket pkt = new MessagePacket(ClassicGuiBridge.GUI_ACTION_PACKET);
            pkt.strings = new String[]{ "wr_freq", freq };
            pkt.ints = new int[]{ te.x, te.y, te.z, 0 };
            PacketHelper.send(pkt);
        } catch (Throwable ignored) {}
    }

    private static Screen tryConstructScreen(Class<?> cls, Object[] args) {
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
                    if (obj instanceof Screen s) return s;
                } catch (Throwable ignored) {}
            }
        }
        return null;
    }
}
