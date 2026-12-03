package com.mrmcclean.eebalance.server;

import com.mrmcclean.eebalance.mixin.EntityTrackerAccessor;
import com.mrmcclean.eebalance.mixin.EntityTrackerEntryInvoker;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.EntityTracker;
import net.minecraft.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.block.Block;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Multiplayer check for every entity the mods have: with a file named entityaudit next to the server, the first tick
 * finds every entity class in the mods folder's jars (read as files, not loaded), makes one of each, gives it to a
 * scratch entity tracker (not the world's) and asks for the packet that tells players about it, the step where It's
 * Not Copper Tools' falling block crashed the server. Writes entityaudit-result.txt: the ones that would crash a
 * server, the ones players would never see (not tracked), and the ones it couldn't make. Classes that can't get into
 * a world are listed apart: base classes not registered (only their subclasses are made) and classes no code makes.
 * The file is used up.
 */
public final class EntityAudit {
    private EntityAudit() {}

    private static boolean checked;

    public static void tick(MinecraftServer server) {
        if (checked) return;
        checked = true;
        Path trigger = Path.of("entityaudit");
        if (!Files.exists(trigger)) return;
        StringBuilder r = new StringBuilder();
        try { run(server, r); } catch (Throwable t) { r.append("failed: ").append(t).append('\n'); }
        try { Files.writeString(Path.of("entityaudit-result.txt"), r.toString()); Files.deleteIfExists(trigger); } catch (Exception ignored) {}
        System.out.println("[EE Balance] entityaudit: written to entityaudit-result.txt");
    }

    private static final Map<String, String> supers = new HashMap<>();
    private static final Map<String, Boolean> concrete = new HashMap<>();
    private static final Set<String> mixins = new HashSet<>();
    /** Every class some mod code makes with new (or names as X.class), and every class some mod class extends. */
    private static final Set<String> made = new HashSet<>(), extended = new HashSet<>();

    private static void run(MinecraftServer server, StringBuilder r) throws Exception {
        ClassLoader loader = EntityAudit.class.getClassLoader();
        String entity = Entity.class.getName().replace('.', '/');
        Map<String, String> jarOf = new TreeMap<>();
        try (Stream<Path> jars = Files.list(Path.of("mods"))) {
            for (Path jar : jars.filter(p -> p.toString().endsWith(".jar")).sorted().toList()) {
                try (ZipFile z = new ZipFile(jar.toFile())) {
                    for (ZipEntry e : Collections.list(z.entries())) {
                        String n = e.getName();
                        if (!n.endsWith(".class") || n.startsWith("META-INF")) continue;
                        try (InputStream in = z.getInputStream(e)) { ClassReader cr = new ClassReader(in.readAllBytes()); remember(cr); scanNews(cr); extended.add(cr.getSuperName()); }
                        jarOf.put(n.substring(0, n.length() - 6), jar.getFileName().toString());
                    }
                }
            }
        }
        ServerWorld w = server.getWorld(0);
        EntityTracker scratch = new EntityTracker(server, 0);
        Set<Class<?>> registered = registeredClasses();
        List<String> crash = new ArrayList<>(), unseen = new ArrayList<>(), unmade = new ArrayList<>(), never = new ArrayList<>();
        int ok = 0, total = 0;
        for (Map.Entry<String, String> c : jarOf.entrySet()) {
            String name = c.getKey();
            if (mixins.contains(name) || !Boolean.TRUE.equals(concrete.get(name)) || !isEntity(name, entity, loader)) continue;
            total++;
            String what = name.replace('/', '.') + " (" + c.getValue() + ")";
            Class<?> cls;
            try { cls = Class.forName(name.replace('/', '.'), false, loader); }
            catch (Throwable t) { unmade.add(what + ": " + root(t)); continue; }
            if (!registered.contains(cls)) {
                if (extended.contains(name)) { never.add(what + ": a base class, not registered; its subclasses are what's made"); continue; }
                if (!made.contains(name)) { never.add(what + ": not registered and no mod code makes one"); continue; }
            }
            Entity e;
            try { e = make(cls, w); }
            catch (Throwable t) { unmade.add(what + ": " + root(t)); continue; }
            if (e == null) { unmade.add(what + ": no constructor taking a world"); continue; }
            if (e instanceof ItemEntity item && item.stack == null) item.stack = new ItemStack(Block.STONE); // made bare; in a world it carries an item
            Set<?> entries = ((EntityTrackerAccessor) scratch).eebalance$entries();
            entries.clear();
            try { scratch.onEntityAdded(e); scratch.tick(); } // a tick: some are tracked then (ServerEntityTrackingMixin)
            catch (Throwable t) { crash.add(what + ": when tracked: " + root(t)); continue; }
            if (entries.isEmpty()) { unseen.add(what); continue; }
            try {
                for (Object entry : entries) ((EntityTrackerEntryInvoker) entry).eebalance$createAddEntityPacket();
                ok++;
            } catch (Throwable t) { crash.add(what + ": " + root(t)); }
        }
        r.append(String.format(Locale.ROOT, "%d entity classes in the mods: %d fine, %d would crash a server, %d not shown to players, %d couldn't be made, %d never in a world by themselves%n%n",
                total, ok, crash.size(), unseen.size(), unmade.size(), never.size()));
        r.append("Would crash a server when a player is near one:\n");
        for (String s : crash) r.append("  ").append(s).append('\n');
        r.append("\nNot shown to players (the server never tells clients about them; fine for effects a client makes itself):\n");
        for (String s : unseen) r.append("  ").append(s).append('\n');
        r.append("\nCouldn't be made here:\n");
        for (String s : unmade) r.append("  ").append(s).append('\n');
        r.append("\nNever in a world by themselves (not checked):\n");
        for (String s : never) r.append("  ").append(s).append('\n');
    }

    private static String root(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) c = c.getCause();
        return c.toString();
    }

    private static void scanNews(ClassReader cr) {
        String className = cr.getClassName();
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(desc)) mixins.add(className);
                return null;
            }
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override public void visitTypeInsn(int op, String type) { if (op == Opcodes.NEW) made.add(type); }
                    // X.class: made by reflection (entity registries, spawn lists)
                    @Override public void visitLdcInsn(Object v) { if (v instanceof org.objectweb.asm.Type t) made.add(t.getInternalName()); }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    /** The entity classes in the game's entity list (vanilla and every mod that registers its entities). */
    private static Set<Class<?>> registeredClasses() throws Exception {
        Set<Class<?>> out = new HashSet<>();
        for (var f : net.minecraft.entity.EntityRegistry.class.getDeclaredFields()) {
            if (!Map.class.isAssignableFrom(f.getType())) continue;
            f.setAccessible(true);
            for (Map.Entry<?, ?> e : ((Map<?, ?>) f.get(null)).entrySet()) {
                if (e.getKey() instanceof Class<?> c) out.add(c);
                if (e.getValue() instanceof Class<?> c) out.add(c);
            }
        }
        return out;
    }

    private static void remember(ClassReader cr) {
        supers.put(cr.getClassName(), cr.getSuperName());
        concrete.put(cr.getClassName(), (cr.getAccess() & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) == 0);
    }

    /** Whether the class extends the game's Entity, following superclasses through the mods and the game itself. */
    private static boolean isEntity(String name, String entity, ClassLoader loader) {
        for (String c = name; c != null; ) {
            if (c.equals(entity)) return true;
            if (!supers.containsKey(c)) {
                try (InputStream in = loader.getResourceAsStream(c + ".class")) {
                    if (in == null) return false;
                    remember(new ClassReader(in.readAllBytes()));
                } catch (Exception ex) { return false; }
            }
            c = supers.get(c);
        }
        return false;
    }

    private static Entity make(Class<?> c, World w) throws Exception {
        try { return (Entity) c.getConstructor(World.class).newInstance(w); } catch (NoSuchMethodException ignored) {}
        try { return (Entity) c.getConstructor(World.class, double.class, double.class, double.class).newInstance(w, 0.0, 200.0, 0.0); } catch (NoSuchMethodException ignored) {}
        for (var k : c.getDeclaredConstructors()) {
            if (k.getParameterCount() != 1 || k.getParameterTypes()[0] != World.class) continue;
            k.setAccessible(true);
            return (Entity) k.newInstance(w);
        }
        return null;
    }
}
