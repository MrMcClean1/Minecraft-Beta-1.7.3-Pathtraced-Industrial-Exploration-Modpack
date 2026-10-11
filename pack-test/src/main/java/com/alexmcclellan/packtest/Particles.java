package com.alexmcclellan.packtest;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.modificationstation.stationapi.api.block.BlockState;
import net.modificationstation.stationapi.api.client.StationRenderAPI;
import net.modificationstation.stationapi.api.client.block.StationRendererBlock;
import net.modificationstation.stationapi.api.client.model.block.BlockWorldModelProvider;
import net.modificationstation.stationapi.api.client.render.model.BakedModel;
import net.modificationstation.stationapi.api.client.render.model.BakedModelManager;
import net.modificationstation.stationapi.api.client.texture.MissingSprite;
import net.modificationstation.stationapi.api.client.texture.Sprite;
import net.modificationstation.stationapi.api.client.texture.atlas.Atlases;
import net.modificationstation.stationapi.api.util.Identifier;
import net.modificationstation.stationapi.api.world.BlockStateView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Which texture each block's breaking particles show. StationAPI (ArsenicDiggingParticle) first takes the block's
 * texture from its atlas, then the "particle" sprite of the block's model unless that model is a built-in one. A block
 * whose model or texture can't be found gets the missing texture: purple and black bits when it breaks.
 */
final class Particles {
    private Particles() {}

    static void run(Minecraft mc) { run(mc, false); run(mc, true); }

    static void run(Minecraft mc, boolean joined) {
        BakedModelManager models = StationRenderAPI.getBakedModelManager();
        var atlas = models.getAtlas(Atlases.GAME_ATLAS_TEXTURE);
        Identifier missing = MissingSprite.getMissingSpriteId();
        int[] p = PackTest.spot(mc);
        Map<String, List<String>> bad = new TreeMap<>(); // mod -> blocks
        int tested = 0;
        for (int id = 1; id < Block.BLOCKS.length; id++) {
            Block b = Block.BLOCKS[id];
            if (b == null) continue;
            for (int meta = 0; meta < 16; meta++) {
                if (meta > 0 && !realKind(id, meta)) continue;
                try {
                    mc.world.setBlockWithoutNotifyingNeighbors(p[0], p[1] - 1, p[2], 1, 0); // something to stand on
                    mc.world.setBlock(p[0], p[1], p[2], id, meta); // as placed in play: machines get their block entity
                    if (mc.world.getBlockId(p[0], p[1], p[2]) != id) continue; // it can't stay there (falls, needs a wall)
                    if (joined) { // the same block on both sides: pipes, cables and wires join up and look different
                        mc.world.setBlock(p[0] - 1, p[1], p[2], id, meta);
                        mc.world.setBlock(p[0] + 1, p[1], p[2], id, meta);
                    }
                    // breaking particles use face 0, the ones while you mine use the face you hit: every face, made the
                    // way Beta makes them (BlockParticle, then color(x, y, z), where StationAPI picks the texture)
                    for (int side = 0; side < 6; side++) {
                        Sprite sprite = particleSprite(mc, b, side, meta, p);
                        tested++;
                        if (sprite == null || missing.equals(sprite.getContents().getId())) {
                            String why = missingWhy(mc, models, atlas, missing, b, meta, side, p);
                            bad.computeIfAbsent(PackTest.modOf(b), k -> new ArrayList<>()).add(PackTest.name(id, meta) + " face " + side
                                    + (why != null ? " " + why : " (StationAPI alone would pick a real texture)"));
                            break;
                        }
                    }
                } catch (Throwable t) {
                    bad.computeIfAbsent(PackTest.modOf(b), k -> new ArrayList<>()).add(PackTest.name(id, meta) + " check threw " + t);
                } finally {
                    for (int dx = -1; dx <= 1; dx++) try { PackTest.clear(mc.world, p[0] + dx, p[1], p[2]); } catch (Throwable ignored) {} // a block's own removal code can throw
                    try { PackTest.clear(mc.world, p[0], p[1] - 1, p[2]); } catch (Throwable ignored) {}
                }
            }
        }
        int n = bad.values().stream().mapToInt(List::size).sum();
        PackTest.check(n == 0, (joined ? "between two of the same, " : "on their own, ") + tested + " block faces (every kind) break into their own texture, none into the missing one"
                + (n == 0 ? "" : ": " + n + " show the missing texture"));
        for (var e : bad.entrySet()) PackTest.note(e.getKey() + " (" + e.getValue().size() + "): " + e.getValue());
    }

    /**
     * What you see: every modded block kind broken in rows in front of the camera, a screenshot each row while the bits
     * fly (packtest/shots/particles-NN.png, taken by the input driver). The shots are checked for the missing
     * texture's magenta afterwards (pack-test/check-shots.py); the blocks in each shot are listed in the report.
     */
    static void visual(Minecraft mc) {
        List<int[]> kinds = new ArrayList<>();
        for (int id = 256; id < Block.BLOCKS.length; id++) {
            if (Block.BLOCKS[id] == null) continue;
            for (int meta = 0; meta < 16; meta++) if (meta == 0 || realKind(id, meta)) kinds.add(new int[]{id, meta});
        }
        int only = Integer.getInteger("packtest.particleFrom", 0), upto = Integer.getInteger("packtest.particleTo", Integer.MAX_VALUE);
        kinds.removeIf(k -> k[0] < only || k[0] > upto);
        double px = Math.floor(mc.player.x) + 0.5, pz = Math.floor(mc.player.z) + 0.5;
        int y = 110, bx = (int) Math.floor(px), bz = (int) Math.floor(pz) + 2;
        List<String> notPlaced = new ArrayList<>();
        for (int k = 0; k < kinds.size(); k++) {
            int id = kinds.get(k)[0], meta = kinds.get(k)[1], n = k;
            PackTest.add(m -> {
                m.player.setPositionAndAngles(px, y + 1.62, pz, 0f, 20f); // facing +z, looking a little down at it
                m.player.velocityX = m.player.velocityY = m.player.velocityZ = 0;
                String what = PackTest.name(id, meta);
                net.minecraft.item.Item it0 = null;
                try { it0 = ((net.modificationstation.stationapi.api.block.StationFlatteningBlock) Block.BLOCKS[id]).asItem(); } catch (Throwable ignored) {}
                net.minecraft.item.Item item = it0;
                int slot = m.player.inventory.selectedSlot;
                net.minecraft.item.ItemStack saved = m.player.inventory.main[slot];
                try {
                    // as a player builds it: on stone, with the same block either side (pipes, cables and wires join up)
                    for (int dx = -1; dx <= 1; dx++) {
                        m.world.setBlock(bx + dx, y - 1, bz, 1, 0);
                        net.minecraft.item.ItemStack st = item == null ? null : new net.minecraft.item.ItemStack(item.id, 1, meta);
                        m.player.inventory.main[slot] = st;
                        if (item != null) item.useOnBlock(st, m.player, m.world, bx + dx, y - 1, bz, 1);
                    }
                    if (m.world.getBlockId(bx, y, bz) != id) {
                        // its item doesn't place it here (classic mods' items under StationAPI, flowers on stone): the block
                        // itself, with its block entity and what placing it by hand does (facing the player)
                        for (int dx = -1; dx <= 1; dx++) {
                            m.world.setBlock(bx + dx, y, bz, id, meta);
                            try { Block.BLOCKS[id].onPlaced(m.world, bx + dx, y, bz, m.player); } catch (Throwable ignored) {}
                        }
                        if (m.world.getBlockId(bx, y, bz) != id) { notPlaced.add(what + " (can't stay there)"); return; }
                        what += " (placed directly)";
                    }
                    m.interactionManager.breakBlock(bx, y, bz, 1); // the bits come from here, as when you mine it
                    PackTest.note("particles-" + String.format("%03d", n) + ": " + what);
                    Input.request("shot particles-" + String.format("%03d", n));
                } catch (Throwable t) {
                    notPlaced.add(what + " (threw " + t + ")");
                } finally {
                    m.player.inventory.main[slot] = saved;
                }
            });
            PackTest.add(m -> { // tidy up once the shot is taken: the neighbours, the stone, the drops
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 0; dy++)
                    try { m.world.setBlockWithoutNotifyingNeighbors(bx + dx, y + dy, bz, 0, 0); } catch (Throwable ignored) {}
                for (Object e : new ArrayList<>(m.world.entities)) if (e instanceof net.minecraft.entity.ItemEntity ie) ie.markDead();
            });
        }
        PackTest.add(m -> { if (!notPlaced.isEmpty()) PackTest.note("not placed by their item (not in the shots): " + notPlaced); });
    }

    /** The texture a real breaking particle of this block face gets (StationAPI's ArsenicDiggingParticle, and any fix on it). */
    static Sprite particleSprite(Minecraft mc, Block b, int side, int meta, int[] p) throws Exception {
        var particle = new net.minecraft.client.particle.BlockParticle(mc.world, p[0] + 0.5, p[1] + 0.5, p[2] + 0.5, 0, 0, 0, b, side, meta)
                .color(p[0], p[1], p[2]);
        java.lang.reflect.Field f = net.minecraft.client.particle.BlockParticle.class.getDeclaredField("stationapi$arsenicDiggingParticle");
        f.setAccessible(true);
        Object arsenic = f.get(particle);
        return (Sprite) arsenic.getClass().getMethod("getTexture").invoke(arsenic);
    }

    /** The sprite StationAPI's ArsenicDiggingParticle ends up with for this face; null if fine, else where the missing one came from. */
    static String missingWhy(Minecraft mc, BakedModelManager models, net.modificationstation.stationapi.api.client.texture.SpriteAtlasTexture atlas,
                             Identifier missing, Block b, int meta, int side, int[] p) {
        int tex = b.getTexture(side, meta);
        Sprite sprite = atlas.getSprite(((StationRendererBlock) b).getAtlas().getTexture(tex).getId());
        String from = "atlas texture " + tex;
        if (b instanceof BlockWorldModelProvider provider) {
            sprite = provider.getCustomWorldModel(mc.world, p[0], p[1], p[2]).getBaked().getSprite();
            from = "its world model";
        } else {
            BlockState state = ((BlockStateView) mc.world).getBlockState(p[0], p[1], p[2]);
            BakedModel model = models.getBlockModels().getModel(state);
            if (!model.isBuiltin()) { sprite = model.getSprite(); from = "model " + net.modificationstation.stationapi.api.client.render.block.BlockModels.getModelId(state); }
        }
        return sprite == null || missing.equals(sprite.getContents().getId()) ? "(from " + from + ")" : null;
    }

    /** A kind (metadata) the block really has: Beta's crops grow 0-7; modded kinds have an item with a real name. */
    private static boolean realKind(int id, int meta) {
        if (id == 59) return meta <= 7;
        if (id == 29 || id == 33 || id == 34) return (meta & 7) <= 5; // pistons face one of 6 ways
        if (id < 256) { // Beta's own: only the kinds the block itself knows (pistons face 0-5, so 6 and 7 aren't real)
            try { for (int side = 0; side < 6; side++) Block.BLOCKS[id].getTexture(side, meta); return true; } catch (Throwable t) { return false; }
        }
        try {
            String key = new net.minecraft.item.ItemStack(id, 1, meta).getItem().getTranslationKey(new net.minecraft.item.ItemStack(id, 1, meta));
            return key != null && !key.startsWith("null") && !key.endsWith(".null") && hasSubtypes(id);
        } catch (Throwable t) { return false; }
    }

    private static boolean hasSubtypes(int id) {
        try { return net.minecraft.item.Item.ITEMS[id] != null && net.minecraft.item.Item.ITEMS[id].hasSubtypes(); } catch (Throwable t) { return false; }
    }
}
