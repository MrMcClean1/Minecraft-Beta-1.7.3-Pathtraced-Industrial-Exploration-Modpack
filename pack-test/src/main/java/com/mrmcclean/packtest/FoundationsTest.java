package com.mrmcclean.packtest;

import com.mrmcclean.eebalance.Extras;
import com.mrmcclean.eebalance.bots.BotConfig;
import com.mrmcclean.eebalance.bots.BotEntity;
import com.mrmcclean.eebalance.bots.BotRoster;
import com.mrmcclean.eebalance.bots.Bots;
import com.mrmcclean.eebalance.endgame.EndGame;
import com.mrmcclean.eebalance.endgame.Goals;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static com.mrmcclean.packtest.PackTest.check;
import static com.mrmcclean.packtest.PackTest.note;

/**
 * Shared foundations for multi-pack releases and Through the Ages:
 * - Data-driven goals (adventure.json, hardcore.json, export/reload round-trip)
 * - Goal kinds beyond item: kill, dimension, height, town
 * - Cross-version BotRoster export/import round-trip (name, keepsake, diary)
 * - Farn's Name Tag loaded, optional Hardcore Mode disabled by default
 */
final class FoundationsTest {
    private FoundationsTest() {}

    static void run(Minecraft mc) {
        check(FabricLoader.getInstance().isModLoaded("farn_name_tag") || hasModMatching("name_tag", "nametag"),
                "Farn's Name Tag is loaded");
        check(!FabricLoader.getInstance().isModLoaded("hardcore"),
                "Hardcore Mode is disabled by default");

        // 1. Goals preset loading and JSON export round-trip
        List<Goals.Goal> savedAll = Goals.ALL;
        String savedSource = Goals.activeSource;
        try {
            Goals.load(null, "adventure");
            check(Goals.ALL.size() == 20 && "preset:adventure".equals(Goals.activeSource),
                    "Adventure preset loads 20 goals (" + Goals.ALL.size() + ", " + Goals.activeSource + ")");

            Goals.load(null, "hardcore");
            check(Goals.ALL.size() == 12 && "preset:hardcore".equals(Goals.activeSource),
                    "Hardcore preset loads 12 goals (" + Goals.ALL.size() + ", " + Goals.activeSource + ")");

            Path tmpDir = Files.createTempDirectory("eebalance-goals-test");
            Path custom = tmpDir.resolve("eebalance-goals.json");
            Goals.exportJson(custom);
            Goals.load(tmpDir, "default");
            check(Goals.ALL.size() == 12 && "eebalance-goals.json".equals(Goals.activeSource),
                    "custom config/eebalance-goals.json overrides built-in list (" + Goals.ALL.size() + ")");

            // 2. Test new goal kinds (height, dimension, kill, town)
            String testJson = "["
                    + "{\"id\":\"t_dim\",\"title\":\"Overworld\",\"kind\":\"dimension\",\"targets\":[\"0\",\"overworld\"],\"stage\":\"Early\"},"
                    + "{\"id\":\"t_height\",\"title\":\"Above 1\",\"kind\":\"height\",\"targets\":[\">=1\"],\"stage\":\"Early\"},"
                    + "{\"id\":\"t_kill\",\"title\":\"Slay zombie\",\"kind\":\"kill\",\"targets\":[\"ZombieEntity\"],\"count\":1,\"stage\":\"Early\"}"
                    + "]";
            Files.writeString(custom, testJson);
            Goals.load(tmpDir, "default");
            boolean wasGoals = EndGame.goals;
            EndGame.goals = true;
            try {
                Goals.check(mc.world, mc.player);
                Map<String, Long> reached = Goals.reached(mc.world, mc.player.name);
                check(reached.containsKey("t_dim"), "dimension goal triggers in Overworld");
                check(reached.containsKey("t_height"), "height goal (>=1) triggers");
                check(!reached.containsKey("t_kill"), "kill goal does not trigger before kill");

                ZombieEntity z = new ZombieEntity(mc.world);
                Goals.onKill(mc.player, z);
                reached = Goals.reached(mc.world, mc.player.name);
                check(reached.containsKey("t_kill"), "kill goal triggers via Goals.onKill");
            } finally {
                EndGame.goals = wasGoals;
            }
            Files.deleteIfExists(custom);
            Files.deleteIfExists(tmpDir);
        } catch (Exception e) {
            check(false, "goals foundation test threw: " + e);
        } finally {
            Goals.ALL = savedAll;
            Goals.activeSource = savedSource;
        }

        // 3. BotRoster export/import round-trip (using an isolated temp roster file)
        String prevRoster = BotConfig.rosterFile;
        try {
            Path tmpRoster = Files.createTempFile("tta-roster-", ".properties");
            Files.deleteIfExists(tmpRoster);
            BotConfig.rosterFile = tmpRoster.toString();

            // Spawn a scratch bot with a diamond pickaxe keepsake
            BotEntity b = Bots.factory.apply(mc.world);
            b.setBotName("RosterCheck");
            b.owner = mc.player.name;
            b.setPositionAndAngles(mc.player.x + 2, mc.player.y, mc.player.z, 0, 0);
            b.inv[0] = new ItemStack(278, 1, 0); // diamond pickaxe
            mc.world.spawnEntity(b);

            String exp = BotRoster.exportBots(mc.world, mc.player, "RosterCheck");
            note("BotRoster export: " + exp);
            check(exp.startsWith("Exported 1 bot") && Files.isRegularFile(tmpRoster), "BotRoster exports bot to roster file");

            // Remove the bot, then import it back
            b.markDead();
            String imp = BotRoster.importBots(mc.world, mc.player, "RosterCheck");
            note("BotRoster import: " + imp);
            BotEntity restored = null;
            for (BotEntity x : Bots.bots(mc.world)) if ("RosterCheck".equals(x.botName())) restored = x;
            check(restored != null && restored.inv[0] != null && restored.inv[0].itemId == 278,
                    "BotRoster imports bot back with name and diamond pickaxe keepsake");
            if (restored != null) restored.markDead();
            Files.deleteIfExists(tmpRoster);
        } catch (Exception e) {
            check(false, "BotRoster round-trip threw: " + e);
        } finally {
            BotConfig.rosterFile = prevRoster;
        }

        // 4. Death chest rules: softcore 100% vs Hardcore disabled
        boolean prevDc = Extras.deathChest;
        int prevPct = Extras.deathChestKeepPercent;
        ItemStack[] savedMain = mc.player.inventory.main.clone();
        ItemStack[] savedArmor = mc.player.inventory.armor.clone();
        try {
            java.util.Arrays.fill(mc.player.inventory.main, null);
            java.util.Arrays.fill(mc.player.inventory.armor, null);
            mc.player.inventory.main[0] = new ItemStack(278, 1, 0);
            mc.player.inventory.main[1] = new ItemStack(264, 4, 0);
            mc.player.inventory.main[2] = new ItemStack(50, 16, 0);
            mc.player.inventory.main[3] = new ItemStack(297, 8, 0);

            // Hardcore rule: deathChest=false leaves items un-chested
            Extras.deathChest = false;
            Extras.deathChestKeepPercent = 0;
            boolean hcPlaced = Extras.deathChest(mc.player);
            check(!hcPlaced && mc.player.inventory.main[0] != null,
                    "Hardcore death rule (deathChest=false) does not create a death chest");

            // Softcore rule: deathChest=true, 100% keeps every stack in a placed chest
            Extras.deathChest = true;
            Extras.deathChestKeepPercent = 100;
            int px = (int) Math.floor(mc.player.x), py = (int) Math.floor(mc.player.boundingBox.minY + 0.01), pz = (int) Math.floor(mc.player.z);
            boolean scPlaced = Extras.deathChest(mc.player);
            int foundStacks = 0;
            int chestX = 0, chestY = 0, chestZ = 0;
            for (int dx = -2; dx <= 2; dx++) for (int dy = 0; dy <= 3; dy++) for (int dz = -2; dz <= 2; dz++) {
                if (mc.world.getBlockId(px + dx, py + dy, pz + dz) == 54
                        && mc.world.getBlockEntity(px + dx, py + dy, pz + dz) instanceof ChestBlockEntity c) {
                    int cnt = 0;
                    for (int i = 0; i < c.size(); i++) if (c.getStack(i) != null) cnt++;
                    if (cnt == 4) { foundStacks = cnt; chestX = px + dx; chestY = py + dy; chestZ = pz + dz; }
                }
            }
            check(scPlaced && foundStacks == 4, "Softcore death chest keeps 100% of items (4/4 stacks)");
            if (foundStacks == 4) {
                if (mc.world.getBlockEntity(chestX, chestY, chestZ) instanceof ChestBlockEntity c)
                    for (int i = 0; i < c.size(); i++) c.setStack(i, null);
                mc.world.setBlock(chestX, chestY, chestZ, 0);
            }
        } catch (Exception e) {
            check(false, "Death chest rule test threw: " + e);
        } finally {
            Extras.deathChest = prevDc;
            Extras.deathChestKeepPercent = prevPct;
            System.arraycopy(savedMain, 0, mc.player.inventory.main, 0, savedMain.length);
            System.arraycopy(savedArmor, 0, mc.player.inventory.armor, 0, savedArmor.length);
        }

        // 5. Hardcore Hall of Fame record & read round-trip
        try {
            Path tmpHof = Files.createTempFile("eebalance-hof-", ".properties");
            Files.deleteIfExists(tmpHof);
            com.mrmcclean.eebalance.endgame.HardcoreHall.record(tmpHof,
                    new com.mrmcclean.eebalance.endgame.HardcoreHall.Entry("TestHero", 12, 8, 12, "Hardcore 1-Life", "2026-12-03T00:00:00Z"));
            var hof = com.mrmcclean.eebalance.endgame.HardcoreHall.read(tmpHof);
            check(hof.size() == 1 && "TestHero".equals(hof.get(0).player()) && hof.get(0).goalsDone() == 8,
                    "Hardcore Hall of Fame records and reads finished runs");
            Files.deleteIfExists(tmpHof);
        } catch (Exception e) {
            check(false, "HardcoreHall test threw: " + e);
        }
    }

    private static boolean hasModMatching(String... needles) {
        for (var m : FabricLoader.getInstance().getAllMods()) {
            String id = m.getMetadata().getId().toLowerCase();
            for (String n : needles) if (id.contains(n)) return true;
        }
        return false;
    }
}
