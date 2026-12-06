import org.objectweb.asm.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/**
 * Promotes the 42 server-safe IC2 and Equivalent Exchange StationAPI flattening mixins inside
 * Apron's bundled `forge-stapi-compat-*.jar` from "client" to common "mixins" and strips their
 * `@Environment(EnvType.CLIENT)` class annotation so Fabric loads them cleanly on dedicated servers.
 */
public class PatchApronServerMixins {
    private static final Set<String> KEEP_CLIENT_ONLY = Set.of(
        "client.ic2.RenderExplosiveBlockMixin",
        "client.ic2.RenderInventoryBlockMixin"
    );

    /** Client-only texture methods inside client.eqex.mod_EEMixin to drop so its 9 farmland-cancel hooks work on server. */
    private static final Set<String> MOD_EE_CLIENT_METHODS = Set.of(
        "apron$redirectBindTextureCalls",
        "apron$redirectGetTextureCalls",
        "stapi$fixTexture"
    );

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            throw new IllegalArgumentException("Usage: PatchApronServerMixins <in-apron.jar> <out-apron.jar>");
        }
        Path inPath = Path.of(args[0]);
        Path outPath = Path.of(args[1]);

        byte[] outerBytes = Files.readAllBytes(inPath);
        ByteArrayOutputStream outBuf = new ByteArrayOutputStream(outerBytes.length);
        int promotedCount = 0;

        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(outerBytes));
             ZipOutputStream zout = new ZipOutputStream(outBuf)) {
            for (ZipEntry e; (e = zin.getNextEntry()) != null; ) {
                byte[] content = zin.readAllBytes();
                String name = e.getName();
                if (name.startsWith("META-INF/jars/forge-stapi-compat-") && name.endsWith(".jar")) {
                    Result res = patchForgeStapiCompat(content);
                    content = res.jarBytes;
                    promotedCount = res.promoted;
                }
                zout.putNextEntry(new ZipEntry(name));
                zout.write(content);
                zout.closeEntry();
            }
        }
        Files.write(outPath, outBuf.toByteArray());
        System.out.println("Patched " + outPath + ": promoted " + promotedCount + " server-safe IC2/EE mixins in forge-stapi-compat");
    }

    private record Result(byte[] jarBytes, int promoted) {}

    private static Result patchForgeStapiCompat(byte[] innerJarBytes) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(innerJarBytes))) {
            for (ZipEntry e; (e = zin.getNextEntry()) != null; ) {
                if (!e.isDirectory()) entries.put(e.getName(), zin.readAllBytes());
            }
        }

        byte[] jsonBytes = entries.get("forge-stapi-compat.mixins.json");
        if (jsonBytes == null) return new Result(innerJarBytes, 0);

        String json = new String(jsonBytes, StandardCharsets.UTF_8);
        // Parse the "client" and "mixins" string arrays cleanly
        List<String> clientMixins = extractArray(json, "client");
        List<String> commonMixins = extractArray(json, "mixins");
        Set<String> promotedPaths = new HashSet<>();
        List<String> remainingClient = new ArrayList<>();

        for (String m : clientMixins) {
            if ((m.startsWith("client.ic2.") || m.startsWith("client.eqex.")) && !KEEP_CLIENT_ONLY.contains(m)) {
                if (!commonMixins.contains(m)) commonMixins.add(m);
                promotedPaths.add("io/github/fabriccompatibilitylayers/forge/stapi/compat/mixin/" + m.replace('.', '/') + ".class");
            } else {
                remainingClient.add(m);
            }
        }

        // Also catch any already-promoted ones in commonMixins so we strip @Environment from them too
        for (String m : commonMixins) {
            if ((m.startsWith("client.ic2.") || m.startsWith("client.eqex.")) && !KEEP_CLIENT_ONLY.contains(m)) {
                promotedPaths.add("io/github/fabriccompatibilitylayers/forge/stapi/compat/mixin/" + m.replace('.', '/') + ".class");
            }
        }

        String updatedJson = replaceArray(json, "mixins", commonMixins);
        updatedJson = replaceArray(updatedJson, "client", remainingClient);
        entries.put("forge-stapi-compat.mixins.json", updatedJson.getBytes(StandardCharsets.UTF_8));

        // Strip @Environment(EnvType.CLIENT) from the promoted mixin classes (and any inner classes of them)
        int stripped = 0;
        for (String path : new ArrayList<>(entries.keySet())) {
            if (!path.endsWith(".class")) continue;
            String base = path.contains("$") ? path.substring(0, path.indexOf('$')) + ".class" : path;
            if (promotedPaths.contains(path) || promotedPaths.contains(base)) {
                boolean isModEe = path.endsWith("/mod_EEMixin.class");
                entries.put(path, stripClientEnvironmentAnnotation(entries.get(path), isModEe));
                stripped++;
            }
        }

        ByteArrayOutputStream outBuf = new ByteArrayOutputStream(innerJarBytes.length);
        try (ZipOutputStream zout = new ZipOutputStream(outBuf)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zout.putNextEntry(new ZipEntry(entry.getKey()));
                zout.write(entry.getValue());
                zout.closeEntry();
            }
        }
        return new Result(outBuf.toByteArray(), stripped);
    }

    private static byte[] stripClientEnvironmentAnnotation(byte[] classBytes, boolean stripModEeClientMethods) {
        ClassReader cr = new ClassReader(classBytes);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if ("Lnet/fabricmc/api/Environment;".equals(descriptor)) {
                    return null;
                }
                return super.visitAnnotation(descriptor, visible);
            }
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                FieldVisitor fv = super.visitField(access, name, descriptor, signature, value);
                return new FieldVisitor(Opcodes.ASM9, fv) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                        if ("Lnet/fabricmc/api/Environment;".equals(desc)) return null;
                        return super.visitAnnotation(desc, visible);
                    }
                };
            }
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (stripModEeClientMethods && MOD_EE_CLIENT_METHODS.contains(name)) {
                    return null;
                }
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                        if ("Lnet/fabricmc/api/Environment;".equals(desc)) return null;
                        return super.visitAnnotation(desc, visible);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }

    private static List<String> extractArray(String json, String key) {
        Pattern p = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL);
        Matcher m = p.matcher(json);
        List<String> list = new ArrayList<>();
        if (m.find()) {
            Matcher item = Pattern.compile("\"([^\"]+)\"").matcher(m.group(1));
            while (item.find()) list.add(item.group(1));
        }
        return list;
    }

    private static String replaceArray(String json, String key, List<String> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("\"").append(key).append("\": [");
        if (!items.isEmpty()) {
            sb.append("\n");
            for (int i = 0; i < items.size(); i++) {
                sb.append("    \"").append(items.get(i)).append("\"");
                if (i + 1 < items.size()) sb.append(",");
                sb.append("\n");
            }
            sb.append("  ");
        }
        sb.append("]");
        Pattern p = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL);
        return p.matcher(json).replaceFirst(Matcher.quoteReplacement(sb.toString()));
    }
}
