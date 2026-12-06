import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Universal ASM 9 Beta 1.7.3 clientOfficial -> serverOfficial ModLoader/Forge transcompiler.
 *
 * Key properties:
 *  1. Collision-free client-only sentinel: every client-only vanilla class and every dropped
 *     client-only mod class is remapped to "__CLIENT_ONLY__/<name>", preventing any collision
 *     with unrelated 1-2 letter serverOfficial classes (e.g. client bw=Render vs server bw).
 *  2. Universal ClassicGuiSpec bridge: every instantiation of a dropped GuiScreen subclass
 *     (new GuiX(args...)) becomes ClassicGuiBridge.createSpec("GuiX", new Object[]{ args... }),
 *     ModLoader.OpenGUI(player, gui) becomes ClassicGuiBridge.openClassicGuiSpec(player, gui),
 *     and getGui(...)LGuiScreen; methods rewrite their return type to Object so IC2 BlockMultiID
 *     and zAdvanced_Machines work seamlessly on dedicated servers.
 *  3. Full client hierarchy resolution for field/method remapping, TileEntity.getBlock() swap,
 *     Keyboard.isKeyDown() bridge, 3-arg RegisterTileEntity -> 2-arg rewrite, and strict
 *     post-transcompile bytecode verification against minecraft_server.jar + Apron.
 */
public class TranscompileClassicServer {
    private static final String CLIENT_ONLY_PREFIX = "__CLIENT_ONLY__/";
    private static final String GUI_BRIDGE = "com/mrmcclean/eebalance/smp/ClassicGuiBridge";
    private static final String INPUT_BRIDGE = "com/mrmcclean/eebalance/smp/ClassicInputBridge";

    // Mapping tables
    private final Map<String, String> intermToClientClass = new HashMap<>();
    private final Map<String, String> intermToServerClass = new HashMap<>();
    private final Map<String, String> clientToIntermClass = new HashMap<>();
    private final Map<String, String> clientToServerClass = new HashMap<>();

    // (clientOwner + "#" + clientName) -> serverName
    private final Map<String, String> clientFieldToServer = new HashMap<>();
    // (clientOwner + "#" + clientName + clientDesc) -> serverName
    private final Map<String, String> clientMethodToServer = new HashMap<>();

    // Hierarchy & member tables
    private final Map<String, ClassInfo> clientVanilla = new HashMap<>();
    private final Map<String, ClassInfo> serverVanilla = new HashMap<>();
    private final Map<String, ClassInfo> apronClasses = new HashMap<>();
    private final Map<String, ClassInfo> modClassesClient = new HashMap<>();
    private final Map<String, ClassInfo> depClassesClient = new HashMap<>();
    private final Map<String, ClassInfo> depClassesServer = new HashMap<>();

    // Client-only classification (in clientOfficial namespace!)
    private final Set<String> clientOnlyVanilla = new HashSet<>();
    private final Set<String> droppedModClasses = new HashSet<>();
    private final Set<String> droppedGuiClasses = new HashSet<>();

    // Special vanilla symbols (in clientOfficial)
    private String cTileEntity, cWorld, cBlock, cPlayer, cGuiScreen, cMinecraft, cTileEntityRenderer;
    private String cTileEntityGetBlock, cTileEntityWorld, cTileEntityX, cTileEntityY, cTileEntityZ;
    private String cWorldGetBlockId, cWorldIsRemote, cBlockList;

    // Stats
    private int guiSpecRewrites = 0;
    private int openGuiRewrites = 0;
    private int getBlockRewrites = 0;
    private int keyDownRewrites = 0;
    private int regTeRewrites = 0;
    private int stubbedMethods = 0;
    private int cutInsns = 0;
    private final Set<String> guiClassesBridged = new LinkedHashSet<>();

    static final class ClassInfo {
        final String name;
        final String superName;
        final List<String> interfaces;
        final Set<String> fields = new HashSet<>();
        final Set<String> methods = new HashSet<>();
        boolean envClientOnly = false;
        final Set<String> envClientFields = new HashSet<>();
        final Set<String> envClientMethods = new HashSet<>(); // name + "#" + arity or name

        ClassInfo(String name, String superName, String[] interfaces) {
            this.name = name;
            this.superName = superName;
            this.interfaces = interfaces == null ? List.of() : Arrays.asList(interfaces);
        }
    }

    public static void main(String[] args) throws Exception {
        Path mappingsPath = null, clientJar = null, serverJar = null, apronJar = null, inZip = null, outZip = null;
        List<Path> depZips = new ArrayList<>();
        List<Path> serverDepZips = new ArrayList<>();
        boolean verbose = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--mappings" -> mappingsPath = Path.of(args[++i]);
                case "--client-jar" -> clientJar = Path.of(args[++i]);
                case "--server-jar" -> serverJar = Path.of(args[++i]);
                case "--apron-jar" -> apronJar = Path.of(args[++i]);
                case "--in" -> inZip = Path.of(args[++i]);
                case "--out" -> outZip = Path.of(args[++i]);
                case "--dep" -> depZips.add(Path.of(args[++i]));
                case "--server-dep" -> serverDepZips.add(Path.of(args[++i]));
                case "--verbose" -> verbose = true;
                default -> throw new IllegalArgumentException("Unknown arg: " + args[i]);
            }
        }
        if (mappingsPath == null || clientJar == null || serverJar == null || inZip == null || outZip == null) {
            throw new IllegalArgumentException("Required: --mappings --client-jar --server-jar --in --out");
        }

        TranscompileClassicServer tc = new TranscompileClassicServer();
        tc.loadJarHeaders(clientJar, tc.clientVanilla);
        tc.loadJarHeaders(serverJar, tc.serverVanilla);
        if (apronJar != null) {
            tc.loadApronHeaders(apronJar);
        }
        tc.loadMappings(mappingsPath);
        for (Path dep : depZips) {
            tc.loadJarHeaders(dep, tc.depClassesClient);
        }
        for (Path sdep : serverDepZips) {
            tc.loadJarHeaders(sdep, tc.depClassesServer);
        }
        tc.transcompile(inZip, outZip, verbose);
    }

    private void loadJarHeaders(Path jarPath, Map<String, ClassInfo> target) throws IOException {
        try (ZipFile zf = new ZipFile(jarPath.toFile())) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                ClassInfo info = readClassInfo(zf.getInputStream(e).readAllBytes());
                target.put(info.name, info);
            }
        }
    }

    private void loadApronHeaders(Path apronJar) throws IOException {
        try (ZipFile outer = new ZipFile(apronJar.toFile())) {
            Enumeration<? extends ZipEntry> entries = outer.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String n = e.getName();
                if (n.endsWith(".class")) {
                    ClassInfo info = readClassInfo(outer.getInputStream(e).readAllBytes());
                    apronClasses.put(info.name, info);
                } else if (n.startsWith("META-INF/jars/") && n.endsWith(".jar")) {
                    byte[] jarBytes = outer.getInputStream(e).readAllBytes();
                    try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(jarBytes))) {
                        for (ZipEntry ie; (ie = zis.getNextEntry()) != null; ) {
                            if (ie.getName().endsWith(".class") && !ie.getName().startsWith("META-INF/")) {
                                ClassInfo info = readClassInfo(zis.readAllBytes());
                                apronClasses.put(info.name, info);
                            }
                        }
                    }
                }
            }
        }
    }

    private ClassInfo readClassInfo(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        final ClassInfo[] holder = new ClassInfo[1];
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                holder[0] = new ClassInfo(name, superName, interfaces);
            }
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if ("Lnet/fabricmc/api/Environment;".equals(descriptor)) {
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitEnum(String name, String desc, String value) {
                            if ("CLIENT".equals(value)) holder[0].envClientOnly = true;
                        }
                    };
                }
                return null;
            }
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                holder[0].fields.add(name);
                return new FieldVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                        if ("Lnet/fabricmc/api/Environment;".equals(desc)) {
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitEnum(String aname, String adesc, String avalue) {
                                    if ("CLIENT".equals(avalue)) holder[0].envClientFields.add(name);
                                }
                            };
                        }
                        return null;
                    }
                };
            }
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                holder[0].methods.add(name + descriptor);
                int argCount = Type.getArgumentTypes(descriptor).length;
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                        if ("Lnet/fabricmc/api/Environment;".equals(desc)) {
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitEnum(String aname, String adesc, String avalue) {
                                    if ("CLIENT".equals(avalue)) {
                                        holder[0].envClientMethods.add(name + "#" + argCount);
                                    }
                                }
                            };
                        }
                        return null;
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return holder[0];
    }

    private void loadMappings(Path tinyPath) throws IOException {
        List<String> lines = Files.readAllLines(tinyPath, StandardCharsets.UTF_8);
        if (lines.isEmpty() || !lines.get(0).startsWith("tiny\t2\t0\t")) {
            throw new IOException("Expected Tiny v2 mappings: " + tinyPath);
        }
        String[] header = lines.get(0).split("\t");
        int iInterm = -1, iClient = -1, iServer = -1;
        for (int i = 3; i < header.length; i++) {
            switch (header[i]) {
                case "intermediary" -> iInterm = i - 3;
                case "clientOfficial" -> iClient = i - 3;
                case "serverOfficial" -> iServer = i - 3;
            }
        }
        if (iInterm != 0 || iClient < 0 || iServer < 0) {
            throw new IOException("Missing required namespaces in " + lines.get(0));
        }

        // Pass 1: classes
        for (int idx = 1; idx < lines.size(); idx++) {
            String line = lines.get(idx);
            if (!line.startsWith("c\t")) continue;
            String[] p = line.split("\t", -1);
            String interm = p[1 + iInterm];
            String client = p[1 + iClient];
            String server = p[1 + iServer];
            if (!client.isEmpty()) {
                intermToClientClass.put(interm, client);
                clientToIntermClass.put(client, interm);
            }
            if (!server.isEmpty() && serverVanilla.containsKey(server)) {
                intermToServerClass.put(interm, server);
            }
            // Only map client -> server when the serverOfficial entry is an actual class in minecraft-server.jar!
            if (!client.isEmpty() && !server.isEmpty() && serverVanilla.containsKey(server)) {
                clientToServerClass.put(client, server);
            }
        }

        // CRITICAL: Every class in minecraft-client.jar NOT in clientToServerClass is client-only!
        // Never check serverVanilla.containsKey(clientName) because client & server reuse the same 1-2 letter names!
        for (String cName : clientVanilla.keySet()) {
            if (!clientToServerClass.containsKey(cName)) {
                clientOnlyVanilla.add(cName);
            }
        }
        clientOnlyVanilla.add("ModTextureStatic");
        clientOnlyVanilla.add("ModTextureAnimation");
        clientOnlyVanilla.add("EntityRendererProxy");

        // Resolve special vanilla class names in clientOfficial
        cTileEntity = intermToClientClass.get("net/minecraft/class_55");
        cWorld = intermToClientClass.get("net/minecraft/class_18");
        cBlock = intermToClientClass.get("net/minecraft/class_17");
        cPlayer = intermToClientClass.get("net/minecraft/class_54");
        cGuiScreen = intermToClientClass.get("net/minecraft/class_32");
        cMinecraft = intermToClientClass.getOrDefault("net/minecraft/client/Minecraft", "net/minecraft/client/Minecraft");
        cTileEntityRenderer = intermToClientClass.get("net/minecraft/class_330");

        // Pass 2: fields and methods
        String curInterm = null, curClient = null, curServer = null;
        for (int idx = 1; idx < lines.size(); idx++) {
            String line = lines.get(idx);
            if (line.startsWith("c\t")) {
                String[] p = line.split("\t", -1);
                curInterm = p[1 + iInterm];
                curClient = p[1 + iClient];
                curServer = p[1 + iServer];
            } else if (line.startsWith("\tf\t") && curClient != null && !curClient.isEmpty()) {
                String[] p = line.split("\t", -1);
                // Tiny v2 field line: "" \t "f" \t <desc> \t <ns0> \t <ns1> \t <ns2> ...
                String intermName = p[3 + iInterm];
                String clientName = p[3 + iClient];
                String serverName = p[3 + iServer];
                if (!clientName.isEmpty() && !serverName.isEmpty() && curServer != null && serverVanilla.containsKey(curServer)) {
                    clientFieldToServer.put(curClient + "#" + clientName, serverName);
                }
                if ("net/minecraft/class_55".equals(curInterm)) {
                    if ("field_1238".equals(intermName)) cTileEntityWorld = clientName;
                    if ("field_1239".equals(intermName)) cTileEntityX = clientName;
                    if ("field_1240".equals(intermName)) cTileEntityY = clientName;
                    if ("field_1241".equals(intermName)) cTileEntityZ = clientName;
                } else if ("net/minecraft/class_18".equals(curInterm)) {
                    if ("field_214".equals(intermName)) cWorldIsRemote = clientName;
                } else if ("net/minecraft/class_17".equals(curInterm)) {
                    if ("field_1924".equals(intermName)) cBlockList = clientName;
                }
            } else if (line.startsWith("\tm\t") && curClient != null && !curClient.isEmpty()) {
                String[] p = line.split("\t", -1);
                // Tiny v2 method line: "" \t "m" \t <desc> \t <ns0> \t <ns1> \t <ns2> ...
                String intermDesc = p[2];
                String intermName = p[3 + iInterm];
                String clientName = p[3 + iClient];
                String serverName = p[3 + iServer];
                String clientDesc = remapDesc(intermDesc, intermToClientClass);
                if (!clientName.isEmpty() && !serverName.isEmpty() && curServer != null && serverVanilla.containsKey(curServer)) {
                    clientMethodToServer.put(curClient + "#" + clientName + clientDesc, serverName);
                }
                if ("net/minecraft/class_55".equals(curInterm) && "method_1075".equals(intermName)) {
                    cTileEntityGetBlock = clientName;
                } else if ("net/minecraft/class_18".equals(curInterm) && "method_1776".equals(intermName)) {
                    cWorldGetBlockId = clientName;
                }
            }
        }
    }

    private String remapDesc(String desc, Map<String, String> classMap) {
        StringBuilder sb = new StringBuilder(desc.length());
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            if (c == 'L') {
                int semi = desc.indexOf(';', i);
                String cls = desc.substring(i + 1, semi);
                String mapped = classMap.getOrDefault(cls, cls);
                sb.append('L').append(mapped).append(';');
                i = semi + 1;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    private void transcompile(Path inZip, Path outZip, boolean verbose) throws IOException {
        Map<String, byte[]> rawEntries = new LinkedHashMap<>();
        try (ZipFile zf = new ZipFile(inZip.toFile())) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory()) continue;
                byte[] data = zf.getInputStream(e).readAllBytes();
                rawEntries.put(e.getName(), data);
                if (e.getName().endsWith(".class") && !e.getName().startsWith("META-INF/")) {
                    ClassInfo info = readClassInfo(data);
                    modClassesClient.put(info.name, info);
                }
            }
        }

        // Step 1: Classify dropped client-only mod classes (and separately track GuiScreen subclasses!)
        for (String cls : modClassesClient.keySet()) {
            if (isClientSubclassOf(cls, cGuiScreen)) {
                droppedGuiClasses.add(cls);
                droppedModClasses.add(cls);
            } else if (isClientOnlyModClass(cls, new HashSet<>())) {
                droppedModClasses.add(cls);
            }
        }
        // Drop inner classes of dropped classes
        boolean addedInner = true;
        while (addedInner) {
            addedInner = false;
            for (String cls : modClassesClient.keySet()) {
                if (droppedModClasses.contains(cls)) continue;
                int dollar = cls.indexOf('$');
                if (dollar > 0 && droppedModClasses.contains(cls.substring(0, dollar))) {
                    droppedModClasses.add(cls);
                    addedInner = true;
                }
            }
        }
        // Also classify dep classes
        Set<String> droppedDepClasses = new HashSet<>();
        for (String cls : depClassesClient.keySet()) {
            if (isClientSubclassOf(cls, cGuiScreen)) {
                droppedGuiClasses.add(cls);
                droppedDepClasses.add(cls);
            } else if (isClientOnlyModClass(cls, new HashSet<>())) {
                droppedDepClasses.add(cls);
            }
        }
        droppedModClasses.addAll(droppedDepClasses);

        // Step 2: Transform & remap every kept class
        Remapper remapper = new HierarchyRemapper();
        Map<String, byte[]> outputEntries = new LinkedHashMap<>();
        Map<String, ClassInfo> outputClassInfos = new HashMap<>();

        int keptCount = 0;
        for (Map.Entry<String, byte[]> entry : rawEntries.entrySet()) {
            String name = entry.getKey();
            byte[] data = entry.getValue();
            if (!name.endsWith(".class") || name.startsWith("META-INF/")) {
                if (name.endsWith(".png") || name.endsWith(".ogg") || name.endsWith(".wav") || name.endsWith(".gif")) {
                    continue;
                }
                outputEntries.put(name, data);
                continue;
            }

            String internalName = name.substring(0, name.length() - 6);
            if (droppedModClasses.contains(internalName)) continue;
            if (clientVanilla.containsKey(internalName)) continue;

            ClassNode cn = new ClassNode();
            new ClassReader(data).accept(cn, ClassReader.EXPAND_FRAMES);

            // Pre-remap transforms (in clientOfficial space)
            upgradeBaseModToBaseModMp(cn);
            rewriteGuiInstantiationsAndOpenGui(cn);
            rewriteTileEntityGetBlock(cn);
            rewriteKeyboardCalls(cn);
            rewriteRegisterTileEntity3Arg(cn);
            rewriteClientIsRemoteShortcut(cn);
            rewriteMinecraftDirCalls(cn);

            // Remap clientOfficial -> serverOfficial (with __CLIENT_ONLY__/ sentinel for client-only classes!)
            ClassNode remapped = new ClassNode();
            ClassRemapper cr = new ClassRemapper(remapped, remapper);
            cn.accept(cr);

            // Post-remap server cleanup (in serverOfficial space)
            cleanServerClass(remapped);

            if ((remapped.version & 0xFFFF) >= Opcodes.V1_7) {
                remapped.version = Opcodes.V1_6;
            }
            stripFrames(remapped);
            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            remapped.accept(cw);
            byte[] outBytes = cw.toByteArray();

            outputEntries.put(remapped.name + ".class", outBytes);
            outputClassInfos.put(remapped.name, readClassInfo(outBytes));
            keptCount++;
        }

        // Write output zip
        Files.createDirectories(outZip.toAbsolutePath().getParent());
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(outZip))) {
            for (Map.Entry<String, byte[]> entry : outputEntries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(entry.getValue());
                zos.closeEntry();
            }
        }

        // Step 3: Strict bytecode verification pass
        List<String> missingRefs = verifyOutput(outputEntries, outputClassInfos);

        System.out.printf("Transcompiled %s -> %s: kept=%d dropped=%d guiSpecs=%d openGui=%d getBlock=%d keyDown=%d regTE=%d stubbed=%d cut=%d missingRefs=%d%n",
            inZip.getFileName(), outZip.getFileName(), keptCount, droppedModClasses.size() - droppedDepClasses.size(),
            guiSpecRewrites, openGuiRewrites, getBlockRewrites, keyDownRewrites, regTeRewrites, stubbedMethods, cutInsns, missingRefs.size());
        if (!guiClassesBridged.isEmpty()) {
            System.out.println("  Bridged GUIs (" + guiClassesBridged.size() + "): " + guiClassesBridged);
        }
        if (!missingRefs.isEmpty()) {
            int limit = verbose ? missingRefs.size() : Math.min(25, missingRefs.size());
            for (int i = 0; i < limit; i++) {
                System.out.println("  [MISSING] " + missingRefs.get(i));
            }
            if (missingRefs.size() > limit) {
                System.out.println("  ... and " + (missingRefs.size() - limit) + " more");
            }
        }
    }

    private boolean isClientOnlyModClass(String cls, Set<String> visited) {
        if (cls == null || !visited.add(cls)) return false;
        if (isClientOnlyClassPreRemap(cls)) return true;
        ClassInfo info = lookupClientClass(cls);
        if (info == null) return false;
        return info.superName != null && isClientOnlyModClass(info.superName, visited);
    }

    private boolean isClientOnlyClassPreRemap(String internal) {
        if (internal == null) return false;
        while (internal.startsWith("[")) internal = internal.substring(1);
        if (internal.startsWith("L") && internal.endsWith(";")) internal = internal.substring(1, internal.length() - 1);
        if (internal.startsWith("org/lwjgl/") || internal.startsWith("paulscode/") || internal.startsWith("com/jcraft/")) {
            return true;
        }
        return clientOnlyVanilla.contains(internal) || droppedModClasses.contains(internal);
    }

    /**
     * Universal GUI bridge rewrite (in clientOfficial space):
     *  1. Replaces every `NEW <GuiClass>; DUP; <args...>; INVOKESPECIAL <GuiClass>.<init>(...)V`
     *     (where GuiClass extends GuiScreen) with `ClassicGuiBridge.createSpec("<GuiClass>", new Object[]{ args... })`.
     *  2. Replaces every `ModLoader.OpenGUI(player, gui)` with `ClassicGuiBridge.openClassicGuiSpec(player, gui)`.
     *  3. Rewrites `getGui(...)L<GuiScreen>;` method declarations and call sites to return `Ljava/lang/Object;`
     *     so IC2 BlockMultiID / zAdvanced_Machines GUI dispatch works natively on the server!
     */
    /**
     * Apron's ModLoaderMp.handleModCheckResponse unconditionally casts every loaded server mod
     * in ModLoader.getLoadedMods() to BaseModMp. Upgrading BaseMod -> BaseModMp prevents
     * ClassCastException on player login while keeping all BaseMod hooks intact.
     */
    private void upgradeBaseModToBaseModMp(ClassNode cn) {
        if (!"BaseMod".equals(cn.superName)) return;
        cn.superName = "BaseModMp";
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL
                        && "BaseMod".equals(mi.owner)) {
                    mi.owner = "BaseModMp";
                }
            }
        }
    }

    private void rewriteGuiInstantiationsAndOpenGui(ClassNode cn) {
        String guiScreenDesc = "L" + cGuiScreen + ";";
        String openGuiDesc = "(L" + cPlayer + ";" + guiScreenDesc + ")V";

        for (MethodNode m : cn.methods) {
            // Rewrite getGui(...)LGuiScreen; method signature to return Object
            if ("getGui".equals(m.name) && m.desc.endsWith(")" + guiScreenDesc)) {
                m.desc = m.desc.substring(0, m.desc.length() - guiScreenDesc.length()) + "Ljava/lang/Object;";
            }
            if (m.instructions == null || m.instructions.size() == 0) continue;

            // Pass A: Rewrite `NEW <GuiClass>; [DUP]; <args>; INVOKESPECIAL <GuiClass>.<init>(...)V`
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode initCall && initCall.getOpcode() == Opcodes.INVOKESPECIAL
                        && "<init>".equals(initCall.name) && droppedGuiClasses.contains(initCall.owner)) {
                    if (rewriteGuiCtorToSpec(m, initCall)) {
                        guiSpecRewrites++;
                        guiClassesBridged.add(initCall.owner);
                    }
                }
            }

            // Pass B: Rewrite `ModLoader.OpenGUI(player, gui)` and `getGui(...)LGuiScreen;` call sites
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi) {
                    if (mi.getOpcode() == Opcodes.INVOKESTATIC && "ModLoader".equals(mi.owner)
                            && "OpenGUI".equals(mi.name) && openGuiDesc.equals(mi.desc)) {
                        m.instructions.set(mi, new MethodInsnNode(
                            Opcodes.INVOKESTATIC, GUI_BRIDGE, "openClassicGuiSpec",
                            "(Ljava/lang/Object;Ljava/lang/Object;)V", false
                        ));
                        openGuiRewrites++;
                    } else if ("getGui".equals(mi.name) && mi.desc.endsWith(")" + guiScreenDesc)) {
                        mi.desc = mi.desc.substring(0, mi.desc.length() - guiScreenDesc.length()) + "Ljava/lang/Object;";
                    }
                }
            }
        }
    }

    private boolean rewriteGuiCtorToSpec(MethodNode m, MethodInsnNode initCall) {
        String guiClass = initCall.owner;
        String ctorDesc = initCall.desc;

        TypeInsnNode newInsn = null;
        int depth = 0;
        for (AbstractInsnNode p = initCall.getPrevious(); p != null; p = p.getPrevious()) {
            if (p instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL
                    && "<init>".equals(mi.name) && guiClass.equals(mi.owner)) {
                depth++;
            } else if (p instanceof TypeInsnNode ti && ti.getOpcode() == Opcodes.NEW && guiClass.equals(ti.desc)) {
                if (depth == 0) {
                    newInsn = ti;
                    break;
                }
                depth--;
            }
        }
        if (newInsn == null) return false;
        AbstractInsnNode afterNew = nextRealInsn(newInsn);
        boolean hadDup = afterNew != null && afterNew.getOpcode() == Opcodes.DUP;
        if (hadDup) m.instructions.remove(afterNew);
        m.instructions.remove(newInsn);

        Type[] argTypes = Type.getArgumentTypes(ctorDesc);
        int baseLocal = Math.max(m.maxLocals, (Type.getArgumentsAndReturnSizes(m.desc) >> 2) + 2);
        int[] argLocals = new int[argTypes.length];
        int curLocal = baseLocal;
        for (int i = 0; i < argTypes.length; i++) {
            argLocals[i] = curLocal;
            curLocal += argTypes[i].getSize();
        }
        m.maxLocals = curLocal + 2;

        InsnList pack = new InsnList();
        for (int i = argTypes.length - 1; i >= 0; i--) {
            pack.add(new VarInsnNode(argTypes[i].getOpcode(Opcodes.ISTORE), argLocals[i]));
        }
        pack.add(new LdcInsnNode(guiClass));
        pushInt(pack, argTypes.length);
        pack.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        for (int i = 0; i < argTypes.length; i++) {
            pack.add(new InsnNode(Opcodes.DUP));
            pushInt(pack, i);
            pack.add(new VarInsnNode(argTypes[i].getOpcode(Opcodes.ILOAD), argLocals[i]));
            boxIfPrimitive(pack, argTypes[i]);
            pack.add(new InsnNode(Opcodes.AASTORE));
        }
        pack.add(new MethodInsnNode(
            Opcodes.INVOKESTATIC, GUI_BRIDGE, "createSpec",
            "(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;", false
        ));
        if (!hadDup) {
            pack.add(new InsnNode(Opcodes.POP));
        }
        m.instructions.insertBefore(initCall, pack);
        m.instructions.remove(initCall);
        return true;
    }

    private void rewriteTileEntityGetBlock(ClassNode cn) {
        if (cTileEntity == null || cTileEntityGetBlock == null || cBlock == null) return;
        String targetDesc = "()L" + cBlock + ";";
        String helperName = "eebalance$getBlock";
        String helperDesc = "(L" + cTileEntity + ";)L" + cBlock + ";";
        boolean any = false;
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKEVIRTUAL
                        && cTileEntityGetBlock.equals(mi.name) && targetDesc.equals(mi.desc)
                        && isClientSubclassOf(mi.owner, cTileEntity)) {
                    m.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, cn.name, helperName, helperDesc, false));
                    any = true;
                    getBlockRewrites++;
                }
            }
        }
        if (any) {
            MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                helperName, helperDesc, null, null);
            InsnList l = h.instructions;
            LabelNode isNull = new LabelNode();
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new JumpInsnNode(Opcodes.IFNULL, isNull));
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, cTileEntity, cTileEntityWorld, "L" + cWorld + ";"));
            l.add(new JumpInsnNode(Opcodes.IFNULL, isNull));
            l.add(new FieldInsnNode(Opcodes.GETSTATIC, cBlock, cBlockList, "[L" + cBlock + ";"));
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, cTileEntity, cTileEntityWorld, "L" + cWorld + ";"));
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, cTileEntity, cTileEntityX, "I"));
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, cTileEntity, cTileEntityY, "I"));
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, cTileEntity, cTileEntityZ, "I"));
            l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, cWorld, cWorldGetBlockId, "(III)I", false));
            l.add(new InsnNode(Opcodes.AALOAD));
            l.add(new InsnNode(Opcodes.ARETURN));
            l.add(isNull);
            l.add(new InsnNode(Opcodes.ACONST_NULL));
            l.add(new InsnNode(Opcodes.ARETURN));
            cn.methods.add(h);
        }
    }

    private void rewriteKeyboardCalls(ClassNode cn) {
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESTATIC
                        && "org/lwjgl/input/Keyboard".equals(mi.owner)
                        && "isKeyDown".equals(mi.name) && "(I)Z".equals(mi.desc)) {
                    m.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, INPUT_BRIDGE, "isKeyDown", "(I)Z", false));
                    keyDownRewrites++;
                }
            }
        }
    }

    private void rewriteRegisterTileEntity3Arg(ClassNode cn) {
        if (cTileEntityRenderer == null) return;
        String desc3 = "(Ljava/lang/Class;Ljava/lang/String;L" + cTileEntityRenderer + ";)V";
        String desc2 = "(Ljava/lang/Class;Ljava/lang/String;)V";
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESTATIC
                        && "ModLoader".equals(mi.owner) && "RegisterTileEntity".equals(mi.name)
                        && desc3.equals(mi.desc)) {
                    m.instructions.insertBefore(mi, new InsnNode(Opcodes.POP));
                    mi.desc = desc2;
                    regTeRewrites++;
                }
            }
        }
    }

    private void rewriteMinecraftDirCalls(ClassNode cn) {
        if (cMinecraft == null) return;
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESTATIC
                        && cMinecraft.equals(mi.owner)) {
                    if ("()Ljava/io/File;".equals(mi.desc)) {
                        m.instructions.set(mi, new MethodInsnNode(
                            Opcodes.INVOKESTATIC, "com/mrmcclean/eebalance/smp/ClassicSmpHooks",
                            "getServerDir", "()Ljava/io/File;", false
                        ));
                    } else if ("(Ljava/lang/String;)Ljava/io/File;".equals(mi.desc)) {
                        m.instructions.set(mi, new MethodInsnNode(
                            Opcodes.INVOKESTATIC, "com/mrmcclean/eebalance/smp/ClassicSmpHooks",
                            "getServerDir", "(Ljava/lang/String;)Ljava/io/File;", false
                        ));
                    }
                }
            }
        }
    }

    private void rewriteClientIsRemoteShortcut(ClassNode cn) {
        if (cMinecraft == null || cWorld == null || cWorldIsRemote == null) return;
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; ) {
                AbstractInsnNode next = insn.getNext();
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESTATIC
                        && "ModLoader".equals(mi.owner) && "getMinecraftInstance".equals(mi.name)) {
                    AbstractInsnNode n1 = nextRealInsn(mi);
                    AbstractInsnNode n2 = n1 == null ? null : nextRealInsn(n1);
                    if (n1 instanceof FieldInsnNode f1 && f1.getOpcode() == Opcodes.GETFIELD
                            && f1.desc.equals("L" + cWorld + ";")
                            && n2 instanceof FieldInsnNode f2 && f2.getOpcode() == Opcodes.GETFIELD
                            && cWorld.equals(f2.owner) && cWorldIsRemote.equals(f2.name)) {
                        next = n2.getNext();
                        m.instructions.insertBefore(mi, new InsnNode(Opcodes.ICONST_0));
                        m.instructions.remove(mi);
                        m.instructions.remove(n1);
                        m.instructions.remove(n2);
                    }
                }
                insn = next;
            }
        }
    }

    private boolean isClientSubclassOf(String cls, String target) {
        if (target == null) return false;
        String cur = cls;
        Set<String> seen = new HashSet<>();
        while (cur != null && seen.add(cur)) {
            if (cur.equals(target)) return true;
            ClassInfo info = lookupClientClass(cur);
            cur = info == null ? null : info.superName;
        }
        return false;
    }

    private ClassInfo lookupClientClass(String cls) {
        ClassInfo info = modClassesClient.get(cls);
        if (info != null) return info;
        info = depClassesClient.get(cls);
        if (info != null) return info;
        return clientVanilla.get(cls);
    }

    /**
     * Remapper translating clientOfficial -> serverOfficial with collision-free __CLIENT_ONLY__/ sentinels.
     */
    private final class HierarchyRemapper extends Remapper {
        @Override
        public String map(String internalName) {
            String mapped = clientToServerClass.get(internalName);
            if (mapped != null) return mapped;
            if (isClientOnlyClassPreRemap(internalName)) {
                return CLIENT_ONLY_PREFIX + internalName;
            }
            return internalName;
        }

        @Override
        public String mapFieldName(String owner, String name, String descriptor) {
            String resolved = resolveFieldInHierarchy(owner, name, new HashSet<>());
            return resolved != null ? resolved : name;
        }

        @Override
        public String mapMethodName(String owner, String name, String descriptor) {
            if ("<init>".equals(name) || "<clinit>".equals(name)) return name;
            String resolved = resolveMethodInHierarchy(owner, name, descriptor, new HashSet<>());
            return resolved != null ? resolved : name;
        }

        private String resolveFieldInHierarchy(String owner, String name, Set<String> visited) {
            if (owner == null || !visited.add(owner)) return null;
            String direct = clientFieldToServer.get(owner + "#" + name);
            if (direct != null) return direct;
            ClassInfo info = lookupClientClass(owner);
            if (info == null) return null;
            if (info.superName != null) {
                String sup = resolveFieldInHierarchy(info.superName, name, visited);
                if (sup != null) return sup;
            }
            for (String itf : info.interfaces) {
                String r = resolveFieldInHierarchy(itf, name, visited);
                if (r != null) return r;
            }
            return null;
        }

        private String resolveMethodInHierarchy(String owner, String name, String desc, Set<String> visited) {
            if (owner == null || !visited.add(owner)) return null;
            String direct = clientMethodToServer.get(owner + "#" + name + desc);
            if (direct != null) return direct;
            ClassInfo info = lookupClientClass(owner);
            if (info == null) return null;
            if (info.superName != null) {
                String sup = resolveMethodInHierarchy(info.superName, name, desc, visited);
                if (sup != null) return sup;
            }
            for (String itf : info.interfaces) {
                String r = resolveMethodInHierarchy(itf, name, desc, visited);
                if (r != null) return r;
            }
            return null;
        }
    }

    private String eraseClientOnlyFieldDesc(String desc) {
        if (!descIsClientOnlyServer(desc)) return desc;
        Type t = Type.getType(desc);
        if (t.getSort() == Type.ARRAY) {
            return "[".repeat(t.getDimensions()) + "Ljava/lang/Object;";
        }
        return "Ljava/lang/Object;";
    }

    private void cleanServerClass(ClassNode cn) {
        // Rewrite client-only field types (e.g. KeyBinding, KeyBinding[]) to Object / Object[] instead of
        // deleting them so array initializers like `keys = new KeyBinding[5]; keys[0] = null;` never NPE!
        Map<String, String> erasedFields = new HashMap<>();
        for (FieldNode f : cn.fields) {
            if (descIsClientOnlyServer(f.desc)) {
                String newDesc = eraseClientOnlyFieldDesc(f.desc);
                erasedFields.put(f.name, newDesc);
                f.desc = newDesc;
                f.signature = null;
            }
        }

        cn.interfaces.removeIf(this::isClientOnlyServerClass);

        Iterator<MethodNode> it = cn.methods.iterator();
        while (it.hasNext()) {
            MethodNode m = it.next();
            if (descIsClientOnlyServer(m.desc)) {
                it.remove();
                continue;
            }
            if (isPurelyVisualMethod(m.name)) {
                stubMethod(m);
                stubbedMethods++;
                continue;
            }
            if (m.instructions != null && m.instructions.size() > 0) {
                cutClientOnlyInstructions(cn, m, erasedFields);
            }
        }
    }

    private boolean isPurelyVisualMethod(String name) {
        return "AddRenderer".equals(name)
            || "RenderInvBlock".equals(name)
            || "RenderWorldBlock".equals(name)
            || "OnTickInGUI".equals(name)
            || "KeyboardEvent".equals(name)
            || "RegisterAnimation".equals(name);
    }

    private boolean isClientOnlyServerClass(String internal) {
        if (internal == null) return false;
        while (internal.startsWith("[")) internal = internal.substring(1);
        if (internal.startsWith("L") && internal.endsWith(";")) internal = internal.substring(1, internal.length() - 1);
        return internal.startsWith(CLIENT_ONLY_PREFIX)
            || internal.startsWith("org/lwjgl/")
            || internal.startsWith("paulscode/")
            || internal.startsWith("com/jcraft/");
    }

    private boolean descIsClientOnlyServer(String desc) {
        if (desc == null) return false;
        Type t = Type.getType(desc);
        if (t.getSort() == Type.METHOD) {
            if (typeIsClientOnlyServer(t.getReturnType())) return true;
            for (Type a : t.getArgumentTypes()) {
                if (typeIsClientOnlyServer(a)) return true;
            }
            return false;
        }
        return typeIsClientOnlyServer(t);
    }

    private boolean typeIsClientOnlyServer(Type t) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        return t.getSort() == Type.OBJECT && isClientOnlyServerClass(t.getInternalName());
    }

    private ClassInfo lookupApronClass(String owner) {
        ClassInfo info = apronClasses.get(owner);
        if (info != null) return info;
        if ("ModLoader".equals(owner)) return apronClasses.get("modloader/ModLoader");
        if ("BaseMod".equals(owner)) return apronClasses.get("modloader/BaseMod");
        if ("ModLoaderMp".equals(owner)) return apronClasses.get("modloadermp/ModLoaderMp");
        if ("BaseModMp".equals(owner)) return apronClasses.get("modloadermp/BaseModMp");
        if ("Packet230ModLoader".equals(owner)) return apronClasses.get("modloadermp/Packet230ModLoader");
        return null;
    }

    private boolean isMissingServerVanillaMember(String owner, String name, String desc, boolean isMethod) {
        if (owner == null || owner.startsWith("[")) return false;
        if (isClientOnlyServerClass(owner)) return true;

        // Automatically detect @Environment(EnvType.CLIENT) classes/methods/fields in Apron (ModLoader, ModLoaderMp, Forge)
        ClassInfo apronInfo = lookupApronClass(owner);
        if (apronInfo != null) {
            if (apronInfo.envClientOnly) return true;
            if (isMethod) {
                int argCount = Type.getArgumentTypes(desc).length;
                if (apronInfo.envClientMethods.contains(name + "#" + argCount)) return true;
            } else {
                if (apronInfo.envClientFields.contains(name)) return true;
            }
            if ("ModLoader".equals(owner) && isMethod) {
                return "getMinecraftInstance".equals(name) || "addAnimation".equals(name)
                    || "RegisterKey".equals(name) || "loadImage".equals(name)
                    || "SetInGUIHook".equals(name) || "isGUIOpen".equals(name)
                    || "addOverride".equals(name) || "getUniqueSpriteIndex".equals(name)
                    || "getUniqueBlockModelID".equals(name) || "RegisterAllTextureOverrides".equals(name)
                    || "RenderInvBlock".equals(name) || "RenderWorldBlock".equals(name)
                    || "RenderBlockIsItemFull3D".equals(name);
            }
            if ("forge/MinecraftForgeClient".equals(owner)) {
                return true;
            }
            return false;
        }
        if (!serverVanilla.containsKey(owner)) {
            if (!modClassesClient.containsKey(owner) && !depClassesServer.containsKey(owner)) {
                return false;
            }
            return !existsInServerHierarchy(owner, name, desc, isMethod, new HashSet<>())
                && isVanillaClientMemberOnModHierarchy(owner, name, desc, isMethod);
        }
        return !existsInServerHierarchy(owner, name, desc, isMethod, new HashSet<>());
    }

    private boolean isVanillaClientMemberOnModHierarchy(String owner, String name, String desc, boolean isMethod) {
        String cur = owner;
        Set<String> seen = new HashSet<>();
        while (cur != null && seen.add(cur)) {
            if (serverVanilla.containsKey(cur)) {
                return !existsInServerHierarchy(cur, name, desc, isMethod, new HashSet<>());
            }
            ClassInfo modInfo = modClassesClient.get(cur);
            if (modInfo == null) modInfo = depClassesClient.get(cur);
            if (modInfo == null) return false;
            if (!isMethod && modInfo.fields.contains(name)) return false;
            if (isMethod) {
                for (String sig : modInfo.methods) {
                    if (sig.startsWith(name + "(")) return false;
                }
            }
            cur = clientToServerClass.getOrDefault(modInfo.superName, modInfo.superName);
        }
        return false;
    }

    private boolean existsInServerHierarchy(String owner, String name, String desc, boolean isMethod, Set<String> visited) {
        if (owner == null || !visited.add(owner)) return false;
        if (isMethod && isApronOrForgeInjectedMethod(name)) return true;
        if (!isMethod && isKnownInjectedField(name)) return true;

        ClassInfo info = serverVanilla.get(owner);
        if (info == null) info = depClassesServer.get(owner);
        if (info == null) info = apronClasses.get(owner);
        if (info == null) return false;

        if (isMethod) {
            if (info.methods.contains(name + desc)) return true;
        } else {
            if (info.fields.contains(name)) return true;
        }
        if (info.superName != null && existsInServerHierarchy(info.superName, name, desc, isMethod, visited)) {
            return true;
        }
        for (String itf : info.interfaces) {
            if (existsInServerHierarchy(itf, name, desc, isMethod, visited)) return true;
        }
        return false;
    }

    private boolean isApronOrForgeInjectedMethod(String name) {
        return name.equals("isBlockSolidOnSide") || name.equals("isBlockNormalCube")
            || name.equals("isBlockReplaceable") || name.equals("isBlockBurning")
            || name.equals("isAirBlock") || name.equals("blockStrength")
            || name.equals("canHarvestBlock") || name.equals("getHardness")
            || name.equals("getCurrentPlayerStrVsBlock") || name.equals("onBlockRemoval")
            || name.equals("getTextureFile") || name.equals("setTextureFile")
            || name.equals("getBlockExplosionResistance") || name.equals("getLightValue")
            || name.equals("isLadder") || name.equals("isFireSource") || name.equals("getFlammability")
            || name.equals("getFireSpreadSpeed") || name.equals("isFlammable")
            || name.equals("onItemUseFirst") || name.equals("getStrVsBlock")
            || name.equals("useItem") || name.equals("getIconIndex")
            || name.equals("hasTileEntity") || name.equals("getBlockEntity");
    }

    private boolean isKnownInjectedField(String name) {
        return name.equals("fKnockBack") || name.equals("sickness");
    }

    private void cutClientOnlyInstructions(ClassNode cn, MethodNode m, Map<String, String> erasedFields) {
        InsnList l = m.instructions;
        for (AbstractInsnNode i = l.getFirst(); i != null; ) {
            AbstractInsnNode next = i.getNext();
            if (i instanceof TypeInsnNode t && isClientOnlyServerClass(t.desc)) {
                if (t.getOpcode() == Opcodes.NEW) {
                    if (next != null && next.getOpcode() == Opcodes.DUP) {
                        AbstractInsnNode n2 = next.getNext();
                        l.remove(next);
                        next = n2;
                    }
                    l.remove(i);
                    cutInsns++;
                } else if (t.getOpcode() == Opcodes.CHECKCAST) {
                    l.remove(i);
                    cutInsns++;
                } else if (t.getOpcode() == Opcodes.INSTANCEOF) {
                    InsnList rep = new InsnList();
                    rep.add(new InsnNode(Opcodes.POP));
                    rep.add(new InsnNode(Opcodes.ICONST_0));
                    l.insert(i, rep);
                    l.remove(i);
                    cutInsns++;
                } else if (t.getOpcode() == Opcodes.ANEWARRAY) {
                    t.desc = "java/lang/Object";
                    cutInsns++;
                }
            } else if (i instanceof MethodInsnNode mi && (isClientOnlyServerClass(mi.owner)
                    || descIsClientOnlyServer(mi.desc)
                    || isMissingServerVanillaMember(mi.owner, mi.name, mi.desc, true))) {
                InsnList rep = new InsnList();
                Type[] argTypes = Type.getArgumentTypes(mi.desc);
                for (int k = argTypes.length - 1; k >= 0; k--) {
                    rep.add(new InsnNode(argTypes[k].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
                }
                boolean ctor = mi.getOpcode() == Opcodes.INVOKESPECIAL && "<init>".equals(mi.name);
                if (mi.getOpcode() != Opcodes.INVOKESTATIC && !ctor) {
                    rep.add(new InsnNode(Opcodes.POP));
                }
                Type r = ctor ? Type.getObjectType(mi.owner) : Type.getReturnType(mi.desc);
                pushDefaultValue(rep, r);
                l.insert(i, rep);
                l.remove(i);
                cutInsns++;
            } else if (i instanceof FieldInsnNode fi) {
                if (cn.name.equals(fi.owner) && erasedFields.containsKey(fi.name)) {
                    fi.desc = erasedFields.get(fi.name);
                } else if (!isClientOnlyServerClass(fi.owner) && descIsClientOnlyServer(fi.desc)
                        && (modClassesClient.containsKey(fi.owner) || depClassesServer.containsKey(fi.owner))) {
                    // Cross-class access to another kept mod class's erased client-only field
                    fi.desc = eraseClientOnlyFieldDesc(fi.desc);
                } else if (isClientOnlyServerClass(fi.owner)
                        || descIsClientOnlyServer(fi.desc)
                        || isMissingServerVanillaMember(fi.owner, fi.name, fi.desc, false)) {
                    InsnList rep = new InsnList();
                    Type ft = Type.getType(fi.desc);
                    switch (fi.getOpcode()) {
                        case Opcodes.GETSTATIC -> pushDefaultValue(rep, ft);
                        case Opcodes.GETFIELD -> {
                            rep.add(new InsnNode(Opcodes.POP));
                            pushDefaultValue(rep, ft);
                        }
                        case Opcodes.PUTSTATIC -> rep.add(new InsnNode(ft.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
                        case Opcodes.PUTFIELD -> {
                            rep.add(new InsnNode(ft.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
                            rep.add(new InsnNode(Opcodes.POP));
                        }
                    }
                    l.insert(i, rep);
                    l.remove(i);
                    cutInsns++;
                }
            } else if (i instanceof LdcInsnNode ldc && ldc.cst instanceof Type ty && typeIsClientOnlyServer(ty)) {
                l.set(i, new InsnNode(Opcodes.ACONST_NULL));
                cutInsns++;
            }
            i = next;
        }
        m.localVariables = null;
        if (m.tryCatchBlocks != null) {
            m.tryCatchBlocks.removeIf(tc -> tc.type != null && isClientOnlyServerClass(tc.type));
        }
    }

    private void stripFrames(ClassNode cn) {
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i instanceof FrameNode) {
                    m.instructions.remove(i);
                }
            }
        }
    }

    private List<String> verifyOutput(Map<String, byte[]> outputEntries, Map<String, ClassInfo> outClasses) {
        List<String> issues = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : outputEntries.entrySet()) {
            if (!entry.getKey().endsWith(".class")) continue;
            ClassNode cn = new ClassNode();
            new ClassReader(entry.getValue()).accept(cn, 0);
            checkServerClassKnown(cn.name, "super", cn.superName, outClasses, issues);
            for (String itf : cn.interfaces) checkServerClassKnown(cn.name, "itf", itf, outClasses, issues);
            for (FieldNode f : cn.fields) checkDescKnown(cn.name + "." + f.name, f.desc, outClasses, issues);
            for (MethodNode m : cn.methods) {
                checkDescKnown(cn.name + "." + m.name, m.desc, outClasses, issues);
                if (m.instructions == null) continue;
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof TypeInsnNode ti) {
                        checkServerClassKnown(cn.name + "." + m.name, "type", ti.desc, outClasses, issues);
                    } else if (insn instanceof FieldInsnNode fi) {
                        checkServerClassKnown(cn.name + "." + m.name, "fieldOwner", fi.owner, outClasses, issues);
                        checkDescKnown(cn.name + "." + m.name, fi.desc, outClasses, issues);
                    } else if (insn instanceof MethodInsnNode mi) {
                        checkServerClassKnown(cn.name + "." + m.name, "methodOwner", mi.owner, outClasses, issues);
                        checkDescKnown(cn.name + "." + m.name, mi.desc, outClasses, issues);
                    }
                }
            }
        }
        return issues;
    }

    private void checkDescKnown(String site, String desc, Map<String, ClassInfo> outClasses, List<String> issues) {
        Type t = Type.getType(desc);
        if (t.getSort() == Type.METHOD) {
            checkTypeKnown(site, t.getReturnType(), outClasses, issues);
            for (Type a : t.getArgumentTypes()) checkTypeKnown(site, a, outClasses, issues);
        } else {
            checkTypeKnown(site, t, outClasses, issues);
        }
    }

    private void checkTypeKnown(String site, Type t, Map<String, ClassInfo> outClasses, List<String> issues) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        if (t.getSort() == Type.OBJECT) checkServerClassKnown(site, "desc", t.getInternalName(), outClasses, issues);
    }

    private void checkServerClassKnown(String site, String kind, String cls, Map<String, ClassInfo> outClasses, List<String> issues) {
        if (cls == null || cls.startsWith("[")) return;
        if (cls.startsWith(CLIENT_ONLY_PREFIX) || cls.startsWith("org/lwjgl/")) {
            issues.add(site + " (" + kind + ") -> " + cls);
            return;
        }
        if (cls.startsWith("java/") || cls.startsWith("javax/") || cls.startsWith("sun/")
                || cls.startsWith("com/mrmcclean/eebalance/")
                || cls.startsWith("net/modificationstation/")
                || cls.startsWith("org/")) {
            return;
        }
        if (cls.equals("ModLoader") || cls.equals("BaseMod") || cls.equals("ModLoaderMp")
                || cls.equals("BaseModMp") || cls.equals("Packet230ModLoader")
                || cls.equals("ISpawnable") || cls.equals("MLProp")
                || cls.startsWith("forge/") || cls.startsWith("modloader/") || cls.startsWith("modloadermp/")) {
            return;
        }
        if (serverVanilla.containsKey(cls) || outClasses.containsKey(cls)
                || depClassesServer.containsKey(cls) || apronClasses.containsKey(cls)) {
            return;
        }
        issues.add(site + " (" + kind + ") -> " + cls);
    }

    private static AbstractInsnNode nextRealInsn(AbstractInsnNode n) {
        for (AbstractInsnNode p = n.getNext(); p != null; p = p.getNext()) {
            if (p.getOpcode() >= 0) return p;
        }
        return null;
    }

    private static void pushInt(InsnList list, int val) {
        if (val >= -1 && val <= 5) list.add(new InsnNode(Opcodes.ICONST_0 + val));
        else if (val >= Byte.MIN_VALUE && val <= Byte.MAX_VALUE) list.add(new IntInsnNode(Opcodes.BIPUSH, val));
        else if (val >= Short.MIN_VALUE && val <= Short.MAX_VALUE) list.add(new IntInsnNode(Opcodes.SIPUSH, val));
        else list.add(new LdcInsnNode(val));
    }

    private static void boxIfPrimitive(InsnList list, Type t) {
        switch (t.getSort()) {
            case Type.BOOLEAN -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Boolean", "valueOf", "(Z)Ljava/lang/Boolean;", false));
            case Type.BYTE -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Byte", "valueOf", "(B)Ljava/lang/Byte;", false));
            case Type.CHAR -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Character", "valueOf", "(C)Ljava/lang/Character;", false));
            case Type.SHORT -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Short", "valueOf", "(S)Ljava/lang/Short;", false));
            case Type.INT -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false));
            case Type.LONG -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Long", "valueOf", "(J)Ljava/lang/Long;", false));
            case Type.FLOAT -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Float", "valueOf", "(F)Ljava/lang/Float;", false));
            case Type.DOUBLE -> list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Double", "valueOf", "(D)Ljava/lang/Double;", false));
        }
    }

    private static void pushDefaultValue(InsnList list, Type r) {
        switch (r.getSort()) {
            case Type.VOID -> {}
            case Type.LONG -> list.add(new InsnNode(Opcodes.LCONST_0));
            case Type.FLOAT -> list.add(new InsnNode(Opcodes.FCONST_0));
            case Type.DOUBLE -> list.add(new InsnNode(Opcodes.DCONST_0));
            case Type.OBJECT, Type.ARRAY -> list.add(new InsnNode(Opcodes.ACONST_NULL));
            default -> list.add(new InsnNode(Opcodes.ICONST_0));
        }
    }

    private static void stubMethod(MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        m.localVariables = null;
        m.visibleLocalVariableAnnotations = null;
        m.invisibleLocalVariableAnnotations = null;
        Type r = Type.getReturnType(m.desc);
        switch (r.getSort()) {
            case Type.VOID -> m.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.BOOLEAN, Type.CHAR, Type.BYTE, Type.SHORT, Type.INT -> {
                m.instructions.add(new InsnNode(Opcodes.ICONST_0));
                m.instructions.add(new InsnNode(Opcodes.IRETURN));
            }
            case Type.LONG -> {
                m.instructions.add(new InsnNode(Opcodes.LCONST_0));
                m.instructions.add(new InsnNode(Opcodes.LRETURN));
            }
            case Type.FLOAT -> {
                m.instructions.add(new InsnNode(Opcodes.FCONST_0));
                m.instructions.add(new InsnNode(Opcodes.FRETURN));
            }
            case Type.DOUBLE -> {
                m.instructions.add(new InsnNode(Opcodes.DCONST_0));
                m.instructions.add(new InsnNode(Opcodes.DRETURN));
            }
            default -> {
                m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
                m.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
        }
    }
}
