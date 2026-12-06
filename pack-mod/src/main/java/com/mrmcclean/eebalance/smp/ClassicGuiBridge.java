package com.mrmcclean.eebalance.smp;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.mine_diver.unsafeevents.listener.EventListener;
import net.minecraft.entity.player.PlayerEntity;
import net.modificationstation.stationapi.api.event.registry.MessageListenerRegistryEvent;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.registry.Registry;
import net.modificationstation.stationapi.api.util.Identifier;

/**
 * Common (client + server) StationAPI packet registration & transcompiler call target
 * for classic ModLoader/Forge GUIs. Server-only types live in {@link ClassicGuiServer}
 * and client-only types live in {@link ClassicGuiClient}.
 */
public final class ClassicGuiBridge {
    public static final Identifier GUI_OPEN_PACKET = Identifier.of("eebalance:classic_gui_open");
    public static final Identifier TE_SYNC_PACKET = Identifier.of("eebalance:classic_te_sync");
    public static final Identifier GUI_ACTION_PACKET = Identifier.of("eebalance:classic_gui_action");

    public static final class ClassicGuiSpec {
        public final String guiClass;
        public final Object[] args;

        public ClassicGuiSpec(String guiClass, Object[] args) {
            this.guiClass = guiClass;
            this.args = args == null ? new Object[0] : args;
        }
    }

    /** Called by transcompiled server mods in place of `new GuiX(args...)`. */
    public static Object createSpec(String guiClass, Object[] args) {
        return new ClassicGuiSpec(guiClass, args);
    }

    /** Called by transcompiled server mods in place of `ModLoader.OpenGUI(player, gui)`. */
    public static void openClassicGuiSpec(Object playerObj, Object specObj) {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
            ClassicGuiServer.openClassicGuiSpec(playerObj, specObj);
        }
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
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER && pkt != null) {
            ClassicGuiServer.onGuiActionPacket(player, pkt);
        }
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
