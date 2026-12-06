package com.mrmcclean.eebalance.smp;

import net.mine_diver.spasm.api.transform.ClassTransformer;
import net.mine_diver.spasm.api.transform.TransformationResult;
import org.jetbrains.annotations.NotNull;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.Map;

/**
 * Load-time ASM transformer (via SPASM) for classic ModLoader/Forge classes that appear only after
 * Apron remapping and therefore cannot be targeted by standard early Fabric mixins.
 *
 * Responsibilities:
 *  1. Implement StationAPI's MobSpawnDataProvider on classic mob entities (Twilight Forest deer,
 *     boar, bighorn) so EntityTrackerEntry uses StationAPI custom mob spawn packets in SMP.
 *  2. Implement StationAPI's EntitySpawnDataProvider on classic non-mob entities (Elevator,
 *     WeaponMod projectiles, IC2 explosives/laser, EE projectiles/explosives) so EntityTrackerEntry
 *     uses StationAPI custom entity spawn packets in SMP.
 *  3. Guard single-player-only client tick methods (e.g., mod_TwilightForest.OnTickInGame / OnTickInGUI)
 *     against running while connected to a multiplayer server (world.isRemote == true).
 */
public class ClassicSmpTransformer implements ClassTransformer {
    private static final String MOB_SPAWN_PROVIDER = "net/modificationstation/stationapi/api/server/entity/MobSpawnDataProvider";
    private static final String ENTITY_SPAWN_PROVIDER = "net/modificationstation/stationapi/api/server/entity/EntitySpawnDataProvider";
    private static final String IDENTIFIER_DESC = "Lnet/modificationstation/stationapi/api/util/Identifier;";
    private static final String HOOKS = "com/mrmcclean/eebalance/smp/ClassicSmpHooks";

    private static final Map<String, String> CLASSIC_MOB_IDS = Map.of(
        "net/minecraft/EntityTwilightDeer", "eebalance:tf_deer",
        "net/minecraft/EntityTwilightBoar", "eebalance:tf_boar",
        "net/minecraft/EntityTwilightBighorn", "eebalance:tf_bighorn"
    );

    @Override
    public @NotNull TransformationResult transform(@NotNull ClassLoader loader, @NotNull ClassNode node) {
        String name = node.name;

        String mobId = CLASSIC_MOB_IDS.get(name);
        if (mobId != null) {
            return addSpawnProvider(node, MOB_SPAWN_PROVIDER, mobId);
        }

        String entityId = ClassicEntityBridge.CLASSIC_ENTITY_IDS.get(name);
        if (entityId != null) {
            return addSpawnProvider(node, ENTITY_SPAWN_PROVIDER, entityId);
        }

        if ("net/minecraft/mod_TwilightForest".equals(name)) {
            return guardTwilightClientTicks(node);
        }

        if ("net/minecraft/TileEntityRedstoneWireless".equals(name)) {
            return hookWirelessSetFreq(node);
        }

        return TransformationResult.PASS;
    }

    private TransformationResult hookWirelessSetFreq(ClassNode node) {
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if ("setFreq".equals(m.name) && "(Ljava/lang/String;)V".equals(m.desc)
                    && m.instructions != null && m.instructions.size() > 0) {
                InsnList prefix = new InsnList();
                prefix.add(new VarInsnNode(Opcodes.ALOAD, 0));
                prefix.add(new VarInsnNode(Opcodes.ALOAD, 1));
                prefix.add(new MethodInsnNode(
                    Opcodes.INVOKESTATIC, HOOKS, "onWirelessFreqChanged",
                    "(Ljava/lang/Object;Ljava/lang/String;)V", false
                ));
                m.instructions.insert(prefix);
                changed = true;
            }
        }
        return changed ? TransformationResult.SUCCESS : TransformationResult.PASS;
    }

    private TransformationResult addSpawnProvider(ClassNode node, String iface, String idString) {
        if (!node.interfaces.contains(iface)) {
            node.interfaces.add(iface);
        }
        for (MethodNode m : node.methods) {
            if ("getHandlerIdentifier".equals(m.name) && ("()" + IDENTIFIER_DESC).equals(m.desc)) {
                return TransformationResult.SUCCESS;
            }
        }
        MethodNode mn = new MethodNode(Opcodes.ACC_PUBLIC, "getHandlerIdentifier", "()" + IDENTIFIER_DESC, null, null);
        mn.instructions.add(new LdcInsnNode(idString));
        mn.instructions.add(new MethodInsnNode(
            Opcodes.INVOKESTATIC, HOOKS, "identifierOf", "(Ljava/lang/String;)" + IDENTIFIER_DESC, false
        ));
        mn.instructions.add(new InsnNode(Opcodes.ARETURN));
        mn.maxStack = 2;
        mn.maxLocals = 1;
        node.methods.add(mn);
        return TransformationResult.SUCCESS;
    }

    private TransformationResult guardTwilightClientTicks(ClassNode node) {
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if (("OnTickInGame".equals(m.name) || "OnTickInGUI".equals(m.name))
                    && m.desc.endsWith(")Z") && m.instructions != null && m.instructions.size() > 0) {
                InsnList prefix = new InsnList();
                LabelNode cont = new LabelNode();
                prefix.add(new VarInsnNode(Opcodes.ALOAD, 1));
                prefix.add(new MethodInsnNode(
                    Opcodes.INVOKESTATIC, HOOKS, "isClientRemoteWorld", "(Ljava/lang/Object;)Z", false
                ));
                prefix.add(new JumpInsnNode(Opcodes.IFEQ, cont));
                prefix.add(new InsnNode(Opcodes.ICONST_1));
                prefix.add(new InsnNode(Opcodes.IRETURN));
                prefix.add(cont);
                m.instructions.insert(prefix);
                changed = true;
            }
        }
        return changed ? TransformationResult.SUCCESS : TransformationResult.PASS;
    }
}
