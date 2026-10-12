import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Writes the server's copy of Iron Chests 0.6.0 (GPL-3.0-or-later, Zekromaster; source: https://git.sr.ht/~zekromaster/iron-chest).
 * The original crashes a dedicated server at start: its main event listener also registers the chest screens, and
 * one of those lambdas returns a client Screen, a class a server doesn't have, so StationAPI can't read the listener.
 * This copy leaves out IronChests.registerGUIs and its two lambdas (the screens open on the client, which has the
 * original jar); nothing else changes.
 * Usage (ASM 9 on the classpath, e.g. the server's libraries):
 *   java -cp "server/libraries/*" pack-mod/tools/PatchIronChestServer.java iron-chest-0.6.0.jar iron-chest-0.6.0-server.jar
 */
public class PatchIronChestServer {
    public static void main(String[] args) throws Exception {
        int removed = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(Path.of(args[0])));
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                if (e.getName().equals("net/zekromaster/minecraft/ironchests/IronChests.class")) {
                    ClassNode cn = new ClassNode();
                    new ClassReader(data).accept(cn, 0);
                    int before = cn.methods.size();
                    cn.methods.removeIf(m -> m.name.equals("registerGUIs") || m.name.startsWith("lambda$registerGUIs$"));
                    removed = before - cn.methods.size();
                    ClassWriter cw = new ClassWriter(0);
                    cn.accept(cw);
                    data = cw.toByteArray();
                }
                ZipEntry o = new ZipEntry(e.getName());
                o.setTime(e.getTime());
                out.putNextEntry(o);
                out.write(data);
                out.closeEntry();
            }
        }
        if (removed != 3) throw new IllegalStateException("expected to remove 3 methods, removed " + removed);
        System.out.println("Wrote " + args[1] + " (removed registerGUIs and its lambdas)");
    }
}
