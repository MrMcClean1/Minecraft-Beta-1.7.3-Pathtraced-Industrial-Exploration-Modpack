package com.mrmcclean.eebalance.endgame;

import net.minecraft.client.Minecraft;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.ScreenScaler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Optional Adventure & Hardcore HUD overlays (both toggleable in Options > Pack Options > End game):
 *  - Pinned Next Goal line (subtle corner tracker so you don't need to open K constantly)
 *  - Boss Health Bar (top-center bar when fighting Battle Tower Golem, Aether bosses, or Twilight bosses)
 */
public final class AdventureHud extends DrawContext {
    private static final AdventureHud CTX = new AdventureHud();
    private AdventureHud() {}

    private static final WeakHashMap<LivingEntity, Integer> maxHpSeen = new WeakHashMap<>();

    public static void render(Minecraft mc, DrawContext ctx) {
        if (mc == null || mc.world == null || mc.player == null || mc.currentScreen != null) return;
        if (mc.options != null && mc.options.debugHud) return;
        ScreenScaler sc = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight);
        int sw = sc.getScaledWidth();
        int sh = sc.getScaledHeight();
        TextRenderer tr = mc.textRenderer;

        if (EndGame.bossBar) drawBossBar(mc, tr, sw);
        if (EndGame.goals && EndGame.goalsHud && !mc.world.isRemote) drawNextGoal(mc, tr, sw, sh);
    }

    private static void drawNextGoal(Minecraft mc, TextRenderer tr, int sw, int sh) {
        if (Goals.ALL.isEmpty() || mc.player.name == null) return;
        Map<String, Long> mine = Goals.reached(mc.world, mc.player.name);
        List<Goals.Goal> next = Goals.next(mine, 1);
        String text = next.isEmpty()
                ? "Goals complete (" + mine.size() + "/" + Goals.ALL.size() + ")"
                : "Goal (" + mine.size() + "/" + Goals.ALL.size() + "): " + next.get(0).title() + " [K]";
        int w = tr.getWidth(text);
        int x = 4;
        int y = sh - 12;
        if (x + w + 8 < sw / 2 - 95) {
            CTX.fill(x - 2, y - 2, x + w + 2, y + 10, 0x70000000);
            CTX.drawTextWithShadow(tr, text, x, y, next.isEmpty() ? 0x55FF55 : 0xFFE888);
        }
    }

    private static void drawBossBar(Minecraft mc, TextRenderer tr, int sw) {
        LivingEntity best = null;
        double bestD2 = 64.0 * 64.0;
        for (Object o : mc.world.entities) {
            if (!(o instanceof LivingEntity le) || le == mc.player || le.dead || le.health <= 0) continue;
            if (!isBoss(le)) continue;
            double dx = le.x - mc.player.x, dy = le.y - mc.player.y, dz = le.z - mc.player.z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 < bestD2) { bestD2 = d2; best = le; }
        }
        if (best == null) return;
        int hp = Math.max(0, best.health);
        int max = Math.max(hp, maxHpSeen.getOrDefault(best, Math.max(hp, defaultBossMax(best))));
        maxHpSeen.put(best, max);
        String label = bossName(best) + "  " + hp + "/" + max;
        int barW = Math.min(182, sw - 40);
        int x0 = sw / 2 - barW / 2;
        int y0 = 18;
        int fillW = max > 0 ? Math.max(0, Math.min(barW - 2, (int) Math.round((barW - 2) * (hp / (double) max)))) : 0;
        CTX.drawCenteredTextWithShadow(tr, label, sw / 2, y0 - 10, 0xFFDD55);
        CTX.fill(x0, y0, x0 + barW, y0 + 6, 0xB0000000);
        if (fillW > 0) CTX.fill(x0 + 1, y0 + 1, x0 + 1 + fillW, y0 + 5, 0xFFE03030);
    }

    public static boolean isBoss(Entity e) {
        if (!(e instanceof LivingEntity le)) return false;
        String n = e.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        if (n.contains("slider") || n.contains("valkyrie") || n.contains("firemonster") || n.contains("towergolem")
                || n.contains("lich") || n.contains("naga") || n.contains("hydra") || n.contains("boss")) return true;
        return le.health >= 100;
    }

    private static int defaultBossMax(LivingEntity e) {
        String n = e.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        if (n.contains("slider") || n.contains("firemonster") || n.contains("valkyrie")) return 500;
        if (n.contains("towergolem")) return 300;
        return Math.max(e.health, 100);
    }

    private static String bossName(LivingEntity e) {
        String n = e.getClass().getSimpleName();
        String low = n.toLowerCase(Locale.ROOT);
        if (low.contains("slider")) return "The Slider";
        if (low.contains("valkyrie")) return "Valkyrie Queen";
        if (low.contains("firemonster")) return "Sun Spirit";
        if (low.contains("towergolem")) return "Battle Tower Golem";
        if (low.contains("lich")) return "Twilight Lich";
        if (low.contains("naga")) return "Twilight Naga";
        return n.replace("Entity", "");
    }
}
