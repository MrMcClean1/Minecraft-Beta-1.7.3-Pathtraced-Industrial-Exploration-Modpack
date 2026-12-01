import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Writes the pack's copy of It's Not Copper Tools 2.1.0 (MIT, GlacialSkyfarer; source:
 * https://codeberg.org/GlacialSkyfarer/notcoppertools). Its patch adding music discs to dungeon chests
 * (world.gen.feature.DungeonFeatureMixin) patches the same spot in Beta's dungeon code as Apron, and the game crashed
 * opening a world; this copy leaves that one patch out of notcoppertools.mixins.json (EE Balance puts the discs in
 * dungeon chests instead: PackModFixes.nctDungeonDiscs). Nothing else changes.
 * Usage: java pack-mod/tools/PatchNotCopperTools.java notcoppertools-v2.1.0.jar notcoppertools-v2.1.0-betapt.jar
 */
public class PatchNotCopperTools {
    public static void main(String[] args) throws Exception {
        boolean done = false;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(Path.of(args[0])));
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                if (e.getName().equals("notcoppertools.mixins.json")) {
                    String json = new String(data, StandardCharsets.UTF_8);
                    String patched = json.replaceAll("\\s*\"world\\.gen\\.feature\\.DungeonFeatureMixin\",?", "").replaceAll(",(\\s*])", "$1");
                    done = !patched.equals(json);
                    data = patched.getBytes(StandardCharsets.UTF_8);
                }
                out.putNextEntry(new ZipEntry(e.getName()));
                out.write(data);
                out.closeEntry();
            }
        }
        System.out.println(done ? "Wrote " + args[1] + " without the dungeon patch" : "The dungeon patch wasn't there: " + args[1] + " is a plain copy");
    }
}
