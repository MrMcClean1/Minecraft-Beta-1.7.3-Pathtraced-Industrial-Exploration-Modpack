import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Packages the official Beta 1.7.3 twilightforest_server.1p4_b173.zip for Babric + StationAPI + Apron servers:
 * 1. Strips vanilla overwrite classes dj.class (World) and os.class (WorldProvider).
 * 2. Fixes WorldProviderTwilightForest.a() (initBiomeSource) so this.g (dimension id) stays 7 instead of 0.
 * 3. Emits a minimal server mod_TwilightForest (extends BaseMod) so Apron's ApronRemapper discovers and remaps
 *    all 26 serverOfficial classes into net.minecraft.* and registers the 3 Twilight Forest mobs.
 *
 * Usage:
 *   java -cp "server/libraries/*" pack-mod/tools/BuildTwilightServerZip.java twilightforest_server.1p4_b173.zip server/mods/twilightforest-server-1.4.zip
 */
public final class BuildTwilightServerZip {
    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: BuildTwilightServerZip <input_zip> <output_zip>");
            System.exit(1);
        }
        Path inPath = Path.of(args[0]);
        Path outPath = Path.of(args[1]);
        Files.createDirectories(outPath.toAbsolutePath().getParent());

        int copied = 0;
        boolean patchedProvider = false;
        try (ZipFile zin = new ZipFile(inPath.toFile());
             ZipOutputStream zout = new ZipOutputStream(Files.newOutputStream(outPath))) {
            for (ZipEntry e : Collections.list(zin.entries())) {
                String name = e.getName();
                if (e.isDirectory() || name.equals("dj.class") || name.equals("os.class")) continue;
                byte[] data = zin.getInputStream(e).readAllBytes();
                if (name.equals("WorldProviderTwilightForest.class")) {
                    data = patchWorldProvider(data);
                    patchedProvider = true;
                }
                zout.putNextEntry(new ZipEntry(name));
                zout.write(data);
                zout.closeEntry();
                copied++;
            }
            // Add minimal BaseMod entry so Apron discovers & remaps this zip as a classic server mod
            byte[] modCls = emitModTwilightForestServer();
            zout.putNextEntry(new ZipEntry("mod_TwilightForest.class"));
            zout.write(modCls);
            zout.closeEntry();
        }
        System.out.println("Wrote " + outPath + ": " + copied + " classes copied, WorldProvider patched=" + patchedProvider + ", + mod_TwilightForest.class");
    }

    /** In WorldProviderTwilightForest.a(), replace `this.g = 0` (iconst_0; putfield g) with `this.g = 7` (bipush 7). */
    private static byte[] patchWorldProvider(byte[] raw) {
        ClassNode cn = new ClassNode();
        new ClassReader(raw).accept(cn, 0);
        for (MethodNode m : cn.methods) {
            if (m.name.equals("a") && m.desc.equals("()V")) {
                for (AbstractInsnNode ins : m.instructions) {
                    if (ins instanceof FieldInsnNode fi
                            && fi.getOpcode() == Opcodes.PUTFIELD
                            && fi.name.equals("g")
                            && fi.desc.equals("I")
                            && ins.getPrevious() != null
                            && ins.getPrevious().getOpcode() == Opcodes.ICONST_0) {
                        m.instructions.set(ins.getPrevious(), new IntInsnNode(Opcodes.BIPUSH, 7));
                    }
                }
            }
        }
        ClassWriter cw = new ClassWriter(0);
        cn.accept(cw);
        return cw.toByteArray();
    }

    /** Emits: public class mod_TwilightForest extends BaseModMp with matching client Version() and hasClientSide()=false. */
    private static byte[] emitModTwilightForestServer() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "mod_TwilightForest", null, "BaseModMp", null);

        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "BaseModMp", "<init>", "()V", false);
        registerEntity(init, "EntityTwilightBoar", "Wild Boar");
        registerEntity(init, "EntityTwilightBighorn", "Bighorn Sheep");
        registerEntity(init, "EntityTwilightDeer", "Wild Deer");
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(3, 1);
        init.visitEnd();

        MethodVisitor ver = cw.visitMethod(Opcodes.ACC_PUBLIC, "Version", "()Ljava/lang/String;", null, null);
        ver.visitCode();
        ver.visitLdcInsn("0.01p3");
        ver.visitInsn(Opcodes.ARETURN);
        ver.visitMaxs(1, 1);
        ver.visitEnd();

        MethodVisitor hc = cw.visitMethod(Opcodes.ACC_PUBLIC, "hasClientSide", "()Z", null, null);
        hc.visitCode();
        hc.visitInsn(Opcodes.ICONST_0);
        hc.visitInsn(Opcodes.IRETURN);
        hc.visitMaxs(1, 1);
        hc.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void registerEntity(MethodVisitor mv, String clsInternal, String entityName) {
        mv.visitLdcInsn(Type.getObjectType(clsInternal));
        mv.visitLdcInsn(entityName);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "getUniqueEntityId", "()I", false);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "RegisterEntityID", "(Ljava/lang/Class;Ljava/lang/String;I)V", false);
    }
}
