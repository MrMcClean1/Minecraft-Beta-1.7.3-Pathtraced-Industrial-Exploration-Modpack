package com.mrmcclean.eebalance;

import net.mine_diver.spasm.api.transform.ClassTransformer;
import net.mine_diver.spasm.api.transform.TransformationResult;
import org.jetbrains.annotations.NotNull;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * World amounts for the mods' own world generation (the Aether's ores and dungeons, the Twilight Forest's hollow
 * hills, wells, huts and stone circles...). Their features can't take a mixin (the classic mods' classes appear only
 * after Apron remaps them), so every place a mod asks a feature to generate (Feature.generate, method_1142 at run
 * time) is pointed at WorldGenHook.generate, which makes it 0, 1 or more times. Beta's own classes are left alone:
 * Beta's ores, dungeons and lakes have their mixin (FeatureAmountsMixin). No Minecraft classes here: this runs while
 * classes load.
 */
public class FeatureCallTransformer implements ClassTransformer {
    private static final String GENERATE = "method_1142", DESC = "(Lnet/minecraft/class_18;Ljava/util/Random;III)Z";
    private static final String HOOK = "com/mrmcclean/eebalance/WorldGenHook";
    private static final String HOOK_DESC = "(Ljava/lang/Object;Lnet/minecraft/class_18;Ljava/util/Random;III)Z";

    @Override
    public @NotNull TransformationResult transform(@NotNull ClassLoader loader, @NotNull ClassNode node) {
        String n = node.name;
        if (n.startsWith("net/minecraft/class_") || n.startsWith("java/") || n.startsWith("org/") || n.startsWith("net/fabricmc/")
                || n.startsWith("com/google/") || n.startsWith(HOOK) || n.startsWith("net/mine_diver/spasm/")) return TransformationResult.PASS;
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions) {
                if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL || !(insn instanceof MethodInsnNode call)) continue;
                if (!GENERATE.equals(call.name) || !DESC.equals(call.desc)) continue;
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "generate", HOOK_DESC, false));
                changed = true;
            }
        }
        return changed ? TransformationResult.SUCCESS : TransformationResult.PASS;
    }
}
