import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Writes the pack's copy of Inventory Tweaks 1.31 (MIT, Jimeo Wan) with two calls into EE Balance (the pack's own mod),
 * so its sorting works with the slots other mods add (see InvTweaksFix in EE Balance):
 *   ContainerManager's constructor ends with InvTweaksFix.fixSections(this)
 *   Obfuscation.isChestOrDispenser(screen) returns InvTweaksFix.chestOr(itsAnswer, screen)
 *   ContainerManager's slot lookups (indexToSlot, getSlot) go through InvTweaksFix.slotAt(list, index), which gives
 *   null for an index that isn't there: a shortcut that found no room (index -1) did nothing but print
 *   "Failed to trigger shortcut: Index -1 out of bounds for length 9" in chat
 * Run again on the pack's copy it adds only what isn't there yet.
 * Mixins can't do it: Apron loads classic mods where the mixin system doesn't see them.
 * Usage (ASM 9 on the classpath, e.g. the server's libraries):
 *   java -cp "server/libraries/*" pack-mod/tools/PatchInvTweaks.java InvTweaks-1.31_b173.zip InvTweaks-1.31-betapt.zip
 */
public class PatchInvTweaks {
    private static final String FIX = "com/mrmcclean/eebalance/InvTweaksFix";

    public static void main(String[] args) throws Exception {
        int patched = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(Path.of(args[0])));
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                if (e.getName().equals("net/invtweaks/library/ContainerManager.class")) { data = safeSlots(patch(data, "<init>", true)); patched++; }
                if (e.getName().equals("net/invtweaks/library/Obfuscation.class")) { data = patch(data, "isChestOrDispenser", false); patched++; }
                ZipEntry o = new ZipEntry(e.getName());
                o.setTime(e.getTime());
                out.putNextEntry(o);
                out.write(data);
                out.closeEntry();
            }
        }
        if (patched != 2) throw new IllegalStateException("expected 2 classes to patch, found " + patched);
        System.out.println("wrote " + args[1]);
    }

    private static byte[] safeSlots(byte[] data) {
        ClassNode cn = new ClassNode();
        new ClassReader(data).accept(cn, 0);
        int n = 0;
        for (MethodNode m : cn.methods) {
            if (!m.name.equals("indexToSlot") && !m.name.equals("getSlot")) continue;
            for (AbstractInsnNode insn : m.instructions.toArray())
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKEINTERFACE && mi.owner.equals("java/util/List") && mi.name.equals("get")) {
                    m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, FIX, "slotAt", "(Ljava/util/List;I)Ljava/lang/Object;", false));
                    n++;
                }
        }
        if (n == 0) return data; // done already
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cn.accept(cw);
        System.out.println("slot lookups made safe: " + n);
        return cw.toByteArray();
    }

    private static byte[] patch(byte[] data, String method, boolean constructor) {
        ClassNode cn = new ClassNode();
        new ClassReader(data).accept(cn, 0);
        int calls = 0;
        for (MethodNode m : cn.methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode insn : m.instructions.toArray())
                if (insn instanceof MethodInsnNode mi && mi.owner.equals(FIX)) return data; // the pack's copy: done already
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                InsnList call = new InsnList();
                if (constructor && insn.getOpcode() == Opcodes.RETURN) {
                    call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FIX, "fixSections", "(Ljava/lang/Object;)V", false));
                } else if (!constructor && insn.getOpcode() == Opcodes.IRETURN) {
                    call.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FIX, "chestOr", "(ZLjava/lang/Object;)Z", false));
                } else continue;
                m.instructions.insertBefore(insn, call);
                calls++;
            }
        }
        if (calls == 0) throw new IllegalStateException("no " + method + " in " + cn.name);
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); // only before returns: the stack frames stay as they are
        cn.accept(cw);
        return cw.toByteArray();
    }
}
