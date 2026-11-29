package com.mrmcclean.eebalance.blocks;

import com.mrmcclean.eebalance.EEBalance;
import com.mrmcclean.eebalance.server.ServerSettings;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Quarries and pumps keep their own chunks loaded, single player and servers, so they work with nobody near (and on
 * a server their chunks aren't dropped): BuildCraft's quarry, pump and mining well, IndustrialCraft's pump and miner.
 * Found when their chunk is loaded (placed, or visited once), remembered in the world (data/eebalance-machines.dat,
 * "dimension x y z radius"), forgotten when gone. keep-machines-loaded=false in server.properties, keepMachines=false
 * in config/eebalance.properties (single player).
 */
public final class MachineKeep {
    private MachineKeep() {}

    /** Machine class name -> chunks kept each side of its own (a quarry digs up to 3 away from where it stands). */
    private static final Map<String, Integer> MACHINES = Map.of("QuarryBlockEntity", 3, "PumpBlockEntity", 2,
            "MiningWellBlockEntity", 1, "TileEntityPump", 1, "TileEntityMiner", 1);

    // by dimension, not by World (a server's dimensions came out as one key): x y z -> radius
    private static final Map<Integer, Map<List<Integer>, Integer>> machines = new HashMap<>();
    private static final Map<Integer, Long> lastRun = new HashMap<>();
    private static World current;
    private static Boolean on;

    private static boolean on() {
        if (on == null) {
            boolean v = true;
            try {
                if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
                    ServerSettings.addDefaults("Quarries and pumps keep their chunks loaded", "keep-machines-loaded=true");
                    v = ServerSettings.bool("keep-machines-loaded", true);
                } else {
                    Path f = FabricLoader.getInstance().getConfigDir().resolve("eebalance.properties");
                    Properties p = new Properties();
                    if (Files.exists(f)) try (Reader r = Files.newBufferedReader(f)) { p.load(r); }
                    v = !"false".equalsIgnoreCase(p.getProperty("keepMachines", "true").trim());
                }
            } catch (Exception e) { EEBalance.LOG.warn("Machine chunk loading setting: {}", e.toString()); }
            on = v;
            EEBalance.LOG.info("Quarries and pumps keep their chunks loaded: {}", v ? "yes" : "no");
        }
        return on;
    }

    private static int dim(World w) { try { return w.dimension.id; } catch (Throwable t) { return 0; } }

    private static File file(World w) {
        try {
            File f = ((com.mrmcclean.eebalance.mixin.WorldStorageAccessor) w).eebalance$storage().getWorldPropertiesFile("eebalance-machines-" + dim(w));
            if (f != null && f.getParentFile() != null) f.getParentFile().mkdirs();
            return f;
        } catch (Throwable t) { return null; }
    }

    private static Map<List<Integer>, Integer> load(World w) {
        Map<List<Integer>, Integer> m = new LinkedHashMap<>();
        File f = file(w);
        if (f == null || !f.isFile()) return m;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] p = line.trim().split("\\s+");
                if (p.length != 4 || line.startsWith("#")) continue;
                m.put(List.of(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])), Integer.parseInt(p[3]));
            }
        } catch (Exception e) { EEBalance.LOG.warn("Machine chunk loading: couldn't read {}: {}", f, e.toString()); }
        return m;
    }

    private static void save(World w, Map<List<Integer>, Integer> m) {
        File f = file(w);
        if (f == null) return;
        try (Writer out = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            out.write("# Quarries and pumps kept loaded (EE Balance): x y z radius\n");
            for (Map.Entry<List<Integer>, Integer> e : m.entrySet())
                out.write(e.getKey().get(0) + " " + e.getKey().get(1) + " " + e.getKey().get(2) + " " + e.getValue() + "\n");
        } catch (Exception e) { EEBalance.LOG.warn("Machine chunk loading: couldn't save {}: {}", f, e.toString()); }
    }

    private static Integer radius(BlockEntity be) { return be == null ? null : MACHINES.get(be.getClass().getSimpleName()); }

    /** Every 5 s: new machines among the loaded ones are noted, gone ones forgotten, their chunks loaded. */
    public static void tick(World w) {
        if (w == null || w.isRemote || !on()) return;
        int d = dim(w);
        if (w != current && d == 0 && current != null && dim(current) == 0) synchronized (MachineKeep.class) { machines.clear(); lastRun.clear(); } // another world opened
        current = w;
        long now = w.getTime();
        Long last = lastRun.get(d);
        if (last != null && now - last < 100 && now >= last) return;
        lastRun.put(d, now);
        Map<List<Integer>, Integer> m;
        synchronized (MachineKeep.class) { m = machines.computeIfAbsent(d, k -> load(w)); }
        boolean changed = false;
        for (Object o : new ArrayList<>(w.blockEntities)) {
            BlockEntity be = (BlockEntity) o;
            Integer r = radius(be);
            if (r == null) continue;
            List<Integer> pos = List.of(be.x, be.y, be.z);
            synchronized (MachineKeep.class) { if (!r.equals(m.put(pos, r))) changed = true; }
        }
        List<List<Integer>> all;
        synchronized (MachineKeep.class) { all = new ArrayList<>(m.keySet()); }
        for (List<Integer> p : all) {
            int r = m.get(p), cx = p.get(0) >> 4, cz = p.get(2) >> 4;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++)
                LoadChunk.at(w, cx + dx, cz + dz);
            if (w.isPosLoaded(p.get(0), p.get(1), p.get(2)) && radius(w.getBlockEntity(p.get(0), p.get(1), p.get(2))) == null) {
                synchronized (MachineKeep.class) { m.remove(p); }
                changed = true;
            }
        }
        if (changed) synchronized (MachineKeep.class) { save(w, m); }
    }

    /** Is chunk (cx, cz) held by a machine? (A server doesn't drop it.) */
    public static synchronized boolean held(World w, int cx, int cz) {
        Map<List<Integer>, Integer> m = w == null ? null : machines.get(dim(w));
        if (m == null) return false;
        for (Map.Entry<List<Integer>, Integer> e : m.entrySet())
            if (Math.abs((e.getKey().get(0) >> 4) - cx) <= e.getValue() && Math.abs((e.getKey().get(2) >> 4) - cz) <= e.getValue()) return true;
        return false;
    }
}
