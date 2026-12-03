import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Writes a server copy of a client-and-server mod that reaches into client-only game code (It's Not Copper Tools makes
 * particles in its geyser blocks; Aether Expansion asks the client's Minecraft about the player in a block-drop patch).
 * A dedicated server hasn't those classes, so it couldn't start, or crashed the first time the code ran.
 *
 * In the copy, every method that uses a game class the server doesn't have (found by comparing with the server's
 * game jar) or LWJGL becomes an empty one returning nothing, zero or null: on a server those are drawing and sound
 * (particles, the screen), which a server doesn't do. Mixins named after the jars (by their name in the mod's mixin
 * list) are left out: ones that patch client-only code the server hasn't. A method named with keep: (Class.method)
 * that does real work and only makes a particle on the way (It's Not Copper Tools' ash slime when it lands) keeps its
 * body: just the client-only lines go (the object made becomes null, the call that uses it is skipped).
 * Game methods and fields only the client has (Beta's game classes are on both sides, but some of their members
 * are client-only) count the same as client-only classes. One of those has a server equivalent and is swapped for it:
 * a block entity asking for its block (method_1075) looks up the block at its own position instead (It's Not Copper
 * Tools' geyser checks that it is still a geyser every tick: without this the server crashed the first time one ticked).
 * Nothing else changes.
 * Usage (ASM 9 on the classpath, e.g. the server's libraries):
 *   java -cp "server/libraries/*" pack-mod/tools/PatchServerCopy.java mod.jar mod-server.jar server-intermediary.jar [mixin | keep:Class.method ...]
 */
public class PatchServerCopy {
    /** Classes of the server's game jar and of the mod, for finding which members a game class has on the server. */
    private static final Map<String, ClassNode> SERVER = new HashMap<>(), MOD = new HashMap<>();

    public static void main(String[] args) throws Exception {
        Set<String> serverClasses = new HashSet<>();
        try (ZipFile z = new ZipFile(args[2])) {
            for (ZipEntry e : Collections.list(z.entries())) {
                if (!e.getName().endsWith(".class")) continue;
                String n = e.getName().substring(0, e.getName().length() - 6);
                serverClasses.add(n);
                if (!n.startsWith("net/minecraft/")) continue;
                ClassNode cn = new ClassNode();
                new ClassReader(z.getInputStream(e).readAllBytes()).accept(cn, ClassReader.SKIP_CODE);
                SERVER.put(n, cn);
            }
        }
        try (ZipFile z = new ZipFile(args[0])) {
            for (ZipEntry e : Collections.list(z.entries())) {
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF")) continue;
                ClassNode cn = new ClassNode();
                new ClassReader(z.getInputStream(e).readAllBytes()).accept(cn, ClassReader.SKIP_CODE);
                MOD.put(cn.name, cn);
            }
        }
        Set<String> drop = new HashSet<>(), keep = new HashSet<>();
        for (String a : Arrays.asList(args).subList(3, args.length)) (a.startsWith("keep:") ? keep : drop).add(a.startsWith("keep:") ? a.substring(5) : a);
        int stubbed = 0, dropped = 0;
        List<String> what = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(Path.of(args[0])));
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                String name = e.getName();
                if (name.endsWith(".class") && !name.startsWith("META-INF")) {
                    ClassNode cn = new ClassNode();
                    new ClassReader(data).accept(cn, 0);
                    boolean changed = swapBlockLookup(cn);
                    if (changed) what.add(cn.name.substring(cn.name.lastIndexOf('/') + 1) + " (block entity's block looked up)");
                    for (MethodNode m : new ArrayList<>(cn.methods)) {
                        if (m.instructions.size() == 0 || !usesClientOnly(m, serverClasses)) continue;
                        String simple = cn.name.substring(cn.name.lastIndexOf('/') + 1) + "." + m.name;
                        if (keep.contains(simple)) { cut(m, serverClasses); what.add(simple + " (client lines cut)"); changed = true; continue; }
                        stub(m);
                        changed = true;
                        stubbed++;
                        what.add(cn.name.substring(cn.name.lastIndexOf('/') + 1) + "." + m.name);
                    }
                    if (changed) {
                        ClassWriter w = new ClassWriter(0);
                        cn.accept(w);
                        data = w.toByteArray();
                    }
                } else if (name.endsWith(".mixins.json") && !drop.isEmpty()) {
                    String json = new String(data, StandardCharsets.UTF_8);
                    for (String d : drop) {
                        String before = json;
                        json = json.replaceAll("\\s*\"" + java.util.regex.Pattern.quote(d) + "\",?", "");
                        if (!json.equals(before)) dropped++;
                    }
                    data = json.replaceAll(",(\\s*])", "$1").getBytes(StandardCharsets.UTF_8);
                }
                out.putNextEntry(new ZipEntry(name));
                out.write(data);
                out.closeEntry();
            }
        }
        System.out.println("Wrote " + args[1] + ": " + stubbed + " client-only method(s) emptied " + what + ", " + dropped + " mixin(s) left out");
    }

    /** A game class the server's jar hasn't, or LWJGL (the window, sound, input). */
    private static boolean clientOnly(String internal, Set<String> server) {
        if (internal == null) return false;
        while (internal.startsWith("[")) internal = internal.substring(1);
        if (internal.startsWith("L") && internal.endsWith(";")) internal = internal.substring(1, internal.length() - 1);
        if (internal.startsWith("org/lwjgl/") || internal.startsWith("paulscode/")) return true;
        return internal.startsWith("net/minecraft/") && !server.contains(internal);
    }

    private static boolean descUsesClientOnly(String desc, Set<String> server) {
        if (desc == null) return false;
        Type t = Type.getType(desc);
        if (t.getSort() == Type.METHOD) {
            if (typeClientOnly(t.getReturnType(), server)) return true;
            for (Type a : t.getArgumentTypes()) if (typeClientOnly(a, server)) return true;
            return false;
        }
        return typeClientOnly(t, server);
    }

    private static boolean typeClientOnly(Type t, Set<String> server) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        return t.getSort() == Type.OBJECT && clientOnly(t.getInternalName(), server);
    }

    private static boolean usesClientOnly(MethodNode m, Set<String> server) {
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof TypeInsnNode t && clientOnly(t.desc, server)) return true;
            if (i instanceof MethodInsnNode mi && (clientOnly(mi.owner, server) || descUsesClientOnly(mi.desc, server) || missingOnServer(mi.owner, mi.name, mi.desc))) return true;
            if (i instanceof FieldInsnNode fi && (clientOnly(fi.owner, server) || descUsesClientOnly(fi.desc, server) || missingOnServer(fi.owner, fi.name, fi.desc))) return true;
            if (i instanceof LdcInsnNode l && l.cst instanceof Type ty && typeClientOnly(ty, server)) return true;
            if (i instanceof InvokeDynamicInsnNode d && descUsesClientOnly(d.desc, server)) return true;
            if (i instanceof FrameNode f) {
                for (List<Object> l : Arrays.asList(f.local, f.stack))
                    if (l != null) for (Object o : l) if (o instanceof String s && clientOnly(s, server)) return true;
            }
        }
        return false;
    }

    /**
     * Keeps the method, cutting only its client-only lines: a client-only object made (new X(...)) becomes null, a call
     * on or with one is skipped (its arguments dropped, a default result pushed), and stack-map frames name Object.
     */
    private static void cut(MethodNode m, Set<String> server) {
        InsnList l = m.instructions;
        for (AbstractInsnNode i = l.getFirst(); i != null; ) {
            AbstractInsnNode next = i.getNext();
            if (i instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && clientOnly(t.desc, server)) {
                if (next != null && next.getOpcode() == Opcodes.DUP) { AbstractInsnNode n2 = next.getNext(); l.remove(next); next = n2; }
                l.remove(i);
            } else if (i instanceof MethodInsnNode mi && (clientOnly(mi.owner, server) || descUsesClientOnly(mi.desc, server) || missingOnServer(mi.owner, mi.name, mi.desc))) {
                InsnList rep = new InsnList();
                Type[] argTypes = Type.getArgumentTypes(mi.desc);
                for (int k = argTypes.length - 1; k >= 0; k--) rep.add(new InsnNode(argTypes[k].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
                boolean ctor = mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>");
                if (mi.getOpcode() != Opcodes.INVOKESTATIC && !ctor) rep.add(new InsnNode(Opcodes.POP));
                Type r = ctor ? Type.getObjectType(mi.owner) : Type.getReturnType(mi.desc);
                switch (r.getSort()) {
                    case Type.VOID -> {}
                    case Type.LONG -> rep.add(new InsnNode(Opcodes.LCONST_0));
                    case Type.FLOAT -> rep.add(new InsnNode(Opcodes.FCONST_0));
                    case Type.DOUBLE -> rep.add(new InsnNode(Opcodes.DCONST_0));
                    case Type.OBJECT, Type.ARRAY -> rep.add(new InsnNode(Opcodes.ACONST_NULL));
                    default -> rep.add(new InsnNode(Opcodes.ICONST_0));
                }
                l.insert(i, rep);
                l.remove(i);
            } else if (i instanceof FrameNode f) {
                for (List<Object> fl : Arrays.asList(f.local, f.stack))
                    if (fl != null) for (int k = 0; k < fl.size(); k++) if (fl.get(k) instanceof String s && clientOnly(s, server)) fl.set(k, "java/lang/Object");
            }
            i = next;
        }
        m.localVariables = null;
    }

    /**
     * A game member (intermediary name, method_N or field_N) that the class it's used on, or the game class it comes
     * from, hasn't on the server: Beta's client-only members. Names that aren't intermediary are other mods' additions
     * (StationAPI's getBlockState on the world), not in the jar on disk, and count as there.
     */
    private static boolean missingOnServer(String owner, String name, String desc) {
        if (!name.matches("(method|field)_\\d+")) return false;
        boolean method = name.startsWith("method_"), game = false;
        for (String c = owner; c != null; ) {
            ClassNode n = MOD.get(c);
            if (n == null) { n = SERVER.get(c); if (n != null) game = true; }
            if (n == null) return false; // a library class (Java, StationAPI): not ours to judge
            if (method ? n.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc))
                       : n.fields.stream().anyMatch(f -> f.name.equals(name))) return false;
            for (String itf : n.interfaces) if (method && hasIn(itf, name, desc)) return false;
            c = n.superName;
        }
        return game;
    }

    private static boolean hasIn(String c, String name, String desc) {
        ClassNode n = SERVER.containsKey(c) ? SERVER.get(c) : MOD.get(c);
        return n != null && n.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc));
    }

    /**
     * A block entity's method_1075 (its block) is client-only; on the server the same answer is the block at the
     * entity's position. Each call becomes a call to a helper added to the class doing that.
     */
    private static boolean swapBlockLookup(ClassNode cn) {
        String helper = "eebalance$block", hdesc = "(Lnet/minecraft/class_55;)Lnet/minecraft/class_17;";
        boolean any = false;
        for (MethodNode m : cn.methods)
            for (AbstractInsnNode i : m.instructions)
                if (i instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKEVIRTUAL && mi.name.equals("method_1075")
                        && mi.desc.equals("()Lnet/minecraft/class_17;") && isBlockEntity(mi.owner)) {
                    m.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, cn.name, helper, hdesc, false));
                    any = true;
                }
        if (!any) return false;
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, helper, hdesc, null, null);
        InsnList l = h.instructions;
        String be = "net/minecraft/class_55", world = "net/minecraft/class_18";
        l.add(new VarInsnNode(Opcodes.ALOAD, 0));
        l.add(new FieldInsnNode(Opcodes.GETFIELD, be, "field_1238", "L" + world + ";"));
        for (String f : new String[]{"field_1239", "field_1240", "field_1241"}) {
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, be, f, "I"));
        }
        l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, world, "getBlockState", "(III)Lnet/modificationstation/stationapi/api/block/BlockState;", false));
        l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/modificationstation/stationapi/api/block/BlockState", "getBlock", "()Lnet/minecraft/class_17;", false));
        l.add(new InsnNode(Opcodes.ARETURN));
        h.maxStack = 4;
        h.maxLocals = 1;
        cn.methods.add(h);
        return true;
    }

    private static boolean isBlockEntity(String c) {
        for (; c != null; ) {
            if (c.equals("net/minecraft/class_55")) return true;
            ClassNode n = MOD.containsKey(c) ? MOD.get(c) : SERVER.get(c);
            c = n == null ? null : n.superName;
        }
        return false;
    }

    /** The method body becomes "return nothing / 0 / false / null". */
    private static void stub(MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        m.localVariables = null;
        m.visibleLocalVariableAnnotations = null;
        m.invisibleLocalVariableAnnotations = null;
        Type r = Type.getReturnType(m.desc);
        switch (r.getSort()) {
            case Type.VOID -> m.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.BOOLEAN, Type.CHAR, Type.BYTE, Type.SHORT, Type.INT -> { m.instructions.add(new InsnNode(Opcodes.ICONST_0)); m.instructions.add(new InsnNode(Opcodes.IRETURN)); }
            case Type.LONG -> { m.instructions.add(new InsnNode(Opcodes.LCONST_0)); m.instructions.add(new InsnNode(Opcodes.LRETURN)); }
            case Type.FLOAT -> { m.instructions.add(new InsnNode(Opcodes.FCONST_0)); m.instructions.add(new InsnNode(Opcodes.FRETURN)); }
            case Type.DOUBLE -> { m.instructions.add(new InsnNode(Opcodes.DCONST_0)); m.instructions.add(new InsnNode(Opcodes.DRETURN)); }
            default -> { m.instructions.add(new InsnNode(Opcodes.ACONST_NULL)); m.instructions.add(new InsnNode(Opcodes.ARETURN)); }
        }
        m.maxStack = 2;
        m.maxLocals = (Type.getArgumentsAndReturnSizes(m.desc) >> 2) + ((m.access & Opcodes.ACC_STATIC) != 0 ? -1 : 0) + 1;
    }
}
