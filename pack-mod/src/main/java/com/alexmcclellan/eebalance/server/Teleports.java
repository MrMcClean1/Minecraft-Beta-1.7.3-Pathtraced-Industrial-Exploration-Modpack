package com.alexmcclellan.eebalance.server;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.world.World;
import net.minecraft.world.dimension.PortalForcer;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Moving players for the server features (homes, spawn, warps, /back, /tpa), in any dimension. */
public final class Teleports {
    private Teleports() {}

    /** A place: dimension number, position and facing. */
    public record Spot(int dim, double x, double y, double z, float yaw, float pitch) {
        public static Spot of(ServerPlayerEntity p) { return new Spot(p.dimensionId, p.x, p.y, p.z, p.yaw, p.pitch); }
        public String save() { return String.format(Locale.ROOT, "%d,%.2f,%.2f,%.2f,%.1f,%.1f", dim, x, y, z, yaw, pitch); }
        public static Spot load(String s) {
            String[] f = s.split(",");
            return new Spot(Integer.parseInt(f[0]), Double.parseDouble(f[1]), Double.parseDouble(f[2]), Double.parseDouble(f[3]),
                    Float.parseFloat(f[4]), Float.parseFloat(f[5]));
        }
        public String describe() {
            return String.format(Locale.ROOT, "%d %d %d%s", (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), dim == 0 ? "" : " (" + dimName(dim) + ")");
        }
    }

    /** Where each player was before their last teleport or death (/back). */
    public static final Map<String, Spot> back = new HashMap<>();

    public static String dimName(int dim) {
        return switch (dim) { case 0 -> "overworld"; case -1 -> "Nether"; default -> "dimension " + dim; };
    }

    /** Moves the player there (switching dimension first if needed). False if the dimension can't be reached. */
    public static boolean to(ServerPlayerEntity p, Spot s) {
        back.put(p.name.toLowerCase(Locale.ROOT), Spot.of(p));
        AntiCheat.grace(p);
        if (p.dimensionId != s.dim() && !switchTo(p, s.dim())) return false;
        if (p.world instanceof net.minecraft.world.ServerWorld sw) sw.chunkCache.loadChunk((int) Math.floor(s.x()) >> 4, (int) Math.floor(s.z()) >> 4);
        p.networkHandler.teleport(s.x(), s.y(), s.z(), s.yaw(), s.pitch());
        AntiCheat.grace(p);
        return true;
    }

    /** StationAPI switches like a portal does: from elsewhere, a dimension's own id goes back to the overworld. */
    private static boolean switchTo(ServerPlayerEntity p, int dim) {
        try {
            Class<?> reg = Class.forName("net.modificationstation.stationapi.api.registry.DimensionRegistry");
            Object inst = reg.getField("INSTANCE").get(null);
            Class<?> helper = Class.forName("net.modificationstation.stationapi.api.world.dimension.DimensionHelper");
            Method sw = null;
            for (Method m : helper.getMethods()) if (m.getName().equals("switchDimension") && m.getParameterCount() == 4) sw = m;
            if (sw == null) return false;
            PortalForcer stay = new PortalForcer() { @Override public void moveToPortal(World w, Entity e) {} };
            if (p.dimensionId != 0) sw.invoke(null, p, idOf(reg, inst, p.dimensionId), 1.0, stay);
            if (dim != 0) {
                Object id = idOf(reg, inst, dim);
                if (id == null) return false;
                sw.invoke(null, p, id, 1.0, stay);
            }
            return p.dimensionId == dim;
        } catch (Throwable t) {
            Chat.LOG.warning("[EE Balance] Couldn't move " + p.name + " to dimension " + dim + ": " + t);
            return false;
        }
    }

    private static Object idOf(Class<?> reg, Object inst, int dim) throws Exception {
        Object c = reg.getMethod("getByLegacyId", int.class).invoke(inst, dim);
        if (c instanceof java.util.Optional<?> o) c = o.orElse(null);
        if (c == null) return null;
        for (Method m : reg.getMethods())
            if (m.getName().equals("getId") && m.getParameterCount() == 1 && !m.getParameterTypes()[0].isPrimitive()) {
                Object r = m.invoke(inst, c);
                return r instanceof java.util.Optional<?> o2 ? o2.orElse(null) : r;
            }
        return null;
    }
}
