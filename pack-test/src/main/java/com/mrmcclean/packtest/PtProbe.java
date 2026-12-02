package com.mrmcclean.packtest;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;

import static com.mrmcclean.packtest.PackTest.note;

/**
 * What Beta PT's block capture sees for some blocks (part ptprobe): render type, texture numbers, the tile they map
 * to, and what capturing Beta's own drawing of it gives. For finding why a block is traced with the wrong picture.
 */
final class PtProbe {
    private PtProbe() {}

    static void run(Minecraft mc) {
        String[] names = {"crocosmia", "palm_sapling", "palm_leaves", "coconut", "oak_sapling", "oak_leaves", "wild", "tomato", "pineapple", "iris"};
        try {
            Class<?> view = Class.forName("com.mrmcclean.betapt.render.SingleBlockView");
            var ctor = view.getDeclaredConstructor(); ctor.setAccessible(true);
            Class<?> cap = Class.forName("com.mrmcclean.betapt.render.BlockCapture");
            java.lang.reflect.Method capture = null;
            for (var m : cap.getDeclaredMethods()) if (m.getName().equals("capture")) capture = m;
            capture.setAccessible(true);
            var failure = cap.getDeclaredField("lastFailure"); failure.setAccessible(true);
            var idF = view.getDeclaredField("id"); idF.setAccessible(true);
            var metaF = view.getDeclaredField("meta"); metaF.setAccessible(true);
            Class<?> sc = Class.forName("com.mrmcclean.betapt.render.StationCompat");
            var terrainTile = sc.getMethod("terrainTile", Object.class, int.class);
            int shown = 0;
            for (int id = 97; id < Block.BLOCKS.length && shown < 24; id++) {
                Block b = Block.BLOCKS[id];
                if (b == null) continue;
                String k = String.valueOf(b.getTranslationKey()).toLowerCase();
                boolean want = false;
                for (String n : names) if (k.contains(n)) want = true;
                if (!want) continue;
                shown++;
                Object v = ctor.newInstance(); idF.setInt(v, id); metaF.setInt(v, 0);
                int raw = -1, tile = -1;
                try { raw = b.getTexture(2, 0); tile = (Integer) terrainTile.invoke(null, b, raw) & 0xFFFF; } catch (Throwable ignored) {}
                Object r = null;
                try { r = capture.invoke(null, b, v); } catch (Throwable t) { note("capture " + id + " threw " + t); }
                String rs = "nothing (" + failure.get(null) + ")";
                if (r != null) {
                    int[] ft = (int[]) r.getClass().getMethod("faceTile").invoke(r);
                    int quads = (Integer) r.getClass().getMethod("quads").invoke(r);
                    rs = quads + " quads, face tiles " + java.util.Arrays.toString(ft);
                }
                note(id + " " + k + " [" + b.getClass().getSimpleName() + "] render " + b.getRenderType() + ", texture " + raw + " -> tile " + tile + "; capture: " + rs);
            }
        } catch (Throwable t) { note("probe: " + t); }
    }
}
