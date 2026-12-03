package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.HeldLight;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The modpack's server commands (what the multiplayer test drives; handy by hand too):
 *   /pt heldlight      what the server sees where you stand: held light on/off, your item's light, the light here
 *                      with and without it, and whether monsters could spawn (anyone)
 *   /pt tp x y z       teleport yourself to a spot (ops; Beta's /tp only goes player to player)
 *   /pt dim name       go to a dimension: overworld, nether, aether, skylands, or a StationAPI id like
 *                      aether:the_aether; you land on the ground near the same x, z (ops)
 *   /pt give id        put one of an item in your first empty hotbar slot (ops; Beta's /give drops it at your feet)
 *   /pt take id        take one of that item back out of your hotbar (ops)
 *   /pt tps            server health: ticks a second, tick times, memory, lighting queues, loaded chunks (anyone)
 *   /pt setblock x y z id [meta]   put a block (ops; the multiplayer test's row of modded blocks)
 *   /pt weather rain|clear         start or stop the rain (ops)
 *   /pt go dx dz       move that far and land on the top block there (ops; times loading new ground)
 *   /pt summon id ...  put one of each entity (by its entity-list id, e.g. aether:Slider) in a row 10 blocks ahead,
 *                      staying put (ops; the multiplayer test checks players see them); /pt summon clear removes them
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPtCommandMixin {
    @Shadow private ServerPlayerEntity player;
    @Shadow private MinecraftServer server;
    @Shadow public abstract void sendMessage(String message);
    @Shadow public abstract void teleport(double x, double y, double z, float yaw, float pitch);

    private static final java.util.List<net.minecraft.entity.Entity> eebalance$summoned = new java.util.ArrayList<>();

    @Inject(method = "handleCommand", at = @At("HEAD"), cancellable = true)
    private void eebalance$pt(String command, CallbackInfo ci) {
        String[] a = command.trim().split("\\s+");
        if (a.length == 0 || !(a[0].equalsIgnoreCase("/pt") || a[0].equalsIgnoreCase("/heldlight"))) return;
        ci.cancel();
        String sub = a[0].equalsIgnoreCase("/heldlight") ? "heldlight" : a.length > 1 ? a[1].toLowerCase(java.util.Locale.ROOT) : "help";
        boolean op = server.playerManager.isOperator(player.name);
        try {
            switch (sub) {
                case "heldlight" -> heldLight();
                case "tp" -> {
                    if (!op) { sendMessage("pt: only ops can do that"); return; }
                    double x = Double.parseDouble(a[2]), y = Double.parseDouble(a[3]), z = Double.parseDouble(a[4]);
                    teleport(x, y, z, player.yaw, player.pitch);
                    sendMessage("pt tp: " + (int) x + " " + (int) y + " " + (int) z);
                }
                case "give", "take" -> {
                    if (!op) { sendMessage("pt: only ops can do that"); return; }
                    int id = Integer.parseInt(a[2]);
                    net.minecraft.item.ItemStack[] main = player.inventory.main;
                    if (sub.equals("give")) {
                        for (int i = 0; i < 9; i++) if (main[i] == null) { main[i] = new net.minecraft.item.ItemStack(id, 1, 0); sendMessage("pt give: " + id + " in slot " + i); return; }
                        sendMessage("pt give: hotbar full");
                    } else {
                        for (int i = 0; i < 9; i++) if (main[i] != null && main[i].itemId == id) {
                            if (--main[i].count <= 0) main[i] = null;
                            sendMessage("pt take: " + id + " from slot " + i); return;
                        }
                        sendMessage("pt take: no " + id + " in the hotbar");
                    }
                }
                case "tps" -> { for (String line : com.mrmcclean.eebalance.Watchdog.health(server).split("\n")) sendMessage(line); }
                case "setblock" -> {
                    if (!op) { sendMessage("pt: only ops can do that"); return; }
                    int x = Integer.parseInt(a[2]), y = Integer.parseInt(a[3]), z = Integer.parseInt(a[4]), id = Integer.parseInt(a[5]);
                    int meta = a.length > 6 ? Integer.parseInt(a[6]) : 0;
                    if (y < 0 || y > 127) { sendMessage("pt setblock: y must be 0 to 127"); return; }
                    if (id != 0 && (id >= net.minecraft.block.Block.BLOCKS.length || net.minecraft.block.Block.BLOCKS[id] == null)) {
                        sendMessage("pt setblock: no block " + id + " on this server"); return;
                    }
                    player.world.setBlock(x, y, z, id, meta);
                    sendMessage("pt setblock: " + x + " " + y + " " + z + " is " + player.world.getBlockId(x, y, z) + ":" + player.world.getBlockMeta(x, y, z));
                }
                case "summon" -> {
                    if (!op) { sendMessage("pt: only ops can do that"); return; }
                    if (a.length > 2 && a[2].equalsIgnoreCase("clear")) {
                        int n = 0;
                        for (net.minecraft.entity.Entity e : eebalance$summoned) if (!e.dead) { e.markDead(); n++; }
                        eebalance$summoned.clear();
                        sendMessage("pt summon: cleared " + n);
                        return;
                    }
                    StringBuilder out = new StringBuilder("pt summon:");
                    for (int i = 2; i < a.length; i++) {
                        net.minecraft.entity.Entity e = net.minecraft.entity.EntityRegistry.create(a[i], player.world);
                        if (e == null) { out.append(' ').append(a[i]).append(" (unknown)"); continue; }
                        double ex = Math.floor(player.x) + (i - 2) * 3 - 6 + 0.5, ez = Math.floor(player.z) + 10.5;
                        int ey = (int) Math.floor(player.y);
                        e.setPositionAndAngles(ex, ey + 1, ez, 180, 0);
                        e.velocityX = e.velocityY = e.velocityZ = 0;
                        player.world.spawnEntity(e);
                        eebalance$summoned.add(e);
                        out.append(' ').append(a[i]).append(" #").append(e.id);
                    }
                    sendMessage(out.toString());
                }
                case "weather" -> {
                    if (!op) { sendMessage("pt: only ops can do that"); return; }
                    boolean rain = a.length > 2 && a[2].equalsIgnoreCase("rain");
                    for (net.minecraft.world.ServerWorld w : server.worlds) {
                        if (w == null) continue;
                        w.getProperties().setRaining(rain);
                        w.getProperties().setRainTime(rain ? 6000 : 12000);
                    }
                    sendMessage("pt weather: " + (rain ? "rain" : "clear"));
                }
                case "go" -> {
                    if (!op) { sendMessage("pt: only ops can do that"); return; }
                    int x = (int) Math.floor(player.x) + Integer.parseInt(a[2]), z = (int) Math.floor(player.z) + Integer.parseInt(a[3]);
                    long t0 = System.nanoTime();
                    net.minecraft.world.World w = player.world;
                    // load (or make) that one chunk first: Beta's server reads an unloaded chunk as all air
                    if (w instanceof net.minecraft.world.ServerWorld sw) sw.chunkCache.loadChunk(x >> 4, z >> 4);
                    int y = 126;
                    if (w.dimension.hasCeiling) { // the Nether: up from the bottom to the first two air blocks over something
                        y = 4;
                        while (y < 120 && !(w.getBlockId(x, y, z) != 0 && w.getBlockId(x, y + 1, z) == 0 && w.getBlockId(x, y + 2, z) == 0)) y++;
                    } else while (y > 1 && w.getBlockId(x, y, z) == 0) y--;
                    teleport(x + 0.5, y + 1.01, z + 0.5, player.yaw, player.pitch);
                    sendMessage(String.format(java.util.Locale.ROOT, "pt go: %d %d %d (that chunk ready in %.0f ms)", x, y + 1, z, (System.nanoTime() - t0) / 1e6));
                }
                case "dim" -> {
                    if (!op) { sendMessage("pt: only ops can do that"); return; }
                    dim(a.length > 2 ? a[2] : "overworld");
                }
                default -> { // two lines: Beta's chat drops a client on a line over 119 characters
                    sendMessage("pt: /pt heldlight, /pt tps; ops: /pt tp x y z, /pt go dx dz, /pt dim overworld|nether|aether|<id>");
                    sendMessage("pt: ops: /pt give id, /pt take id, /pt setblock x y z id [meta], /pt weather rain|clear");
                }
            }
        } catch (Throwable t) {
            Throwable c = t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null ? t.getCause() : t;
            sendMessage("pt " + sub + " failed: " + c);
            com.mrmcclean.eebalance.EEBalance.LOG.warn("/pt {} failed", sub, c);
        }
    }

    /** StationAPI's id for the dimension the player is in, or null. */
    private Object currentDim() {
        try {
            Class<?> reg = Class.forName("net.modificationstation.stationapi.api.registry.DimensionRegistry");
            Object inst = reg.getField("INSTANCE").get(null);
            // the dimension's container by its number, then the registry's id for that container
            Object c = reg.getMethod("getByLegacyId", int.class).invoke(inst, player.dimensionId);
            if (c instanceof java.util.Optional<?> o) c = o.orElse(null);
            if (c == null) return null;
            for (java.lang.reflect.Method m : reg.getMethods())
                if (m.getName().equals("getId") && m.getParameterCount() == 1 && !m.getParameterTypes()[0].isPrimitive()) {
                    Object r = m.invoke(inst, c);
                    return r instanceof java.util.Optional<?> o2 ? o2.orElse(null) : r;
                }
        } catch (Throwable ignored) {}
        return null;
    }

    private void heldLight() {
        int x = (int) Math.floor(player.x), y = (int) Math.floor(player.boundingBox.minY), z = (int) Math.floor(player.z);
        int plain = player.world.getLightLevel(x, y, z);
        int seen;
        HeldLight.depth++;
        try { seen = player.world.getLightLevel(x, y, z); } finally { HeldLight.depth--; }
        sendMessage("pt heldlight: " + (HeldLight.enabled ? "on" : "off") + ", item " + HeldLight.luminance(player.getHand())
                + ", here " + plain + ", with held light " + seen + (seen > 7 ? ", no monsters can spawn here" : ", monsters could spawn here"));
    }

    private void dim(String name) throws Exception {
        String id = switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "overworld" -> "minecraft:overworld";
            case "nether" -> "minecraft:the_nether";
            case "aether" -> "aether:the_aether";
            case "skylands" -> "minecraft:skylands";
            default -> name;
        };
        Class<?> idc = Class.forName("net.modificationstation.stationapi.api.util.Identifier");
        Object ident = idc.getMethod("of", String.class).invoke(null, id);
        Object here = currentDim();
        if (here != null && here.toString().equals(ident.toString())) { sendMessage("pt dim: already in " + id); return; }
        Class<?> helper = Class.forName("net.modificationstation.stationapi.api.world.dimension.DimensionHelper");
        java.lang.reflect.Method sw = null;
        for (java.lang.reflect.Method m : helper.getMethods()) if (m.getName().equals("switchDimension") && m.getParameterCount() == 4) sw = m;
        if (sw == null) { sendMessage("pt dim: StationAPI can't switch dimensions here"); return; }
        net.minecraft.world.dimension.PortalForcer stay = new net.minecraft.world.dimension.PortalForcer() {
            @Override public void moveToPortal(net.minecraft.world.World w, net.minecraft.entity.Entity e) {} // no portal: stay put
        };
        int before = player.dimensionId;
        // StationAPI switches like a portal: from another dimension, that dimension's own id takes you back to the
        // overworld. So: back to the overworld first, then on to the one asked for.
        if (player.dimensionId != 0 && here != null) sw.invoke(null, player, here, 1.0, stay);
        if (!id.equals("minecraft:overworld")) sw.invoke(null, player, ident, 1.0, stay);
        // land on the ground: the first spot from y 120 down with two air blocks over something solid, spiralling out.
        // Only in chunks the server already has (besides the player's own): reading an unloaded one generates it on
        // the server thread, and a few dozen new Skylands chunks stalled a Raspberry Pi past the clients' timeout.
        net.minecraft.world.World w = player.world;
        net.minecraft.world.chunk.ChunkSource cs = w.getChunkSource();
        int x = (int) Math.floor(player.x), z = (int) Math.floor(player.z);
        for (int r = 0; r <= 48; r += 4)
            for (int dx = -r; dx <= r; dx += 4)
                for (int dz = -r; dz <= r; dz += 4) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    if (r > 0 && !cs.isChunkLoaded((x + dx) >> 4, (z + dz) >> 4)) continue;
                    for (int y = 120; y > 1; y--)
                        if (w.getBlockId(x + dx, y, z + dz) == 0 && w.getBlockId(x + dx, y + 1, z + dz) == 0 && w.getBlockId(x + dx, y - 1, z + dz) != 0) {
                            teleport(x + dx + 0.5, y + 0.01, z + dz + 0.5, player.yaw, player.pitch);
                            sendMessage("pt dim: " + id + " (from " + before + " to " + player.dimensionId + "), at " + (x + dx) + " " + y + " " + (z + dz));
                            return;
                        }
                }
        sendMessage("pt dim: " + id + " (from " + before + " to " + player.dimensionId + "), no ground near " + x + " " + z + " yet (try again)");
    }
}
