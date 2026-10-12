# Work in progress (paused)

Where the current round of work stands, so it can be picked up again. Branch `claude/practical-curie-epgb7h`
in both repos (this modpack and the path tracer, Minecraft-Beta-1.7.3-Pathtracing-Mod).

**What ships is unchanged since the last tested commit.** The jars in `client/` and `server/` (EE Balance,
betapt.jar) are the tested builds. Everything below marked "source only" is committed as source but not built
into those jars yet, so nobody gets untested code by installing the pack.

## Latest (second pause)

- **Wireless Redstone cause found:** Apron gives every classic block a new number (411 and up), but Wireless
  Redstone keeps the old numbers in its own fields (`rxID` 113, `txID` 115, `clockID` 116). Its blocks then drop
  items that don't exist, and the world save crashes. The fix is `pack-mod/.../ClassicIdFix.java` (source only):
  after loading, it points those fields at the real block numbers. It hasn't been tested yet. The downloader
  includes the Clocker again.
- The pack test's new check, "every block drops an item that exists", now skips blocks that drop themselves:
  StationAPI blocks above 255 keep their items under other numbers. Re-run it to confirm the fix.
- **Downloader:** it now compiles for Java 8 (no `transferTo`), and release.py checks it by archive name.
  fetch.py runs it for the unpacked mods and fetches Rei's Minimap (client only, MIT).
  `get-classic-mods.jar` still has to be put in `client/instance` with `instance.cfg` pointed at it, the way
  release.py does. The instance in this repo still runs the old `get-classic-mods.ps1`, which lacks the
  Tekkit mods. To do: remove the .ps1 by hand.
- **Not started:** easy local sync and install scripts for the PC (a .bat that clones or pulls both repos into
  `C:\MinecraftBetaRaytracing`, plus a script to zip the instance for Prism, plus a guide).
- **Order left:** confirm the Wireless fix (libraries and particles); add Rei's Minimap and rebuild the jars;
  test the server features on the server; check skins in the tracer; full single-player and multiplayer
  runs; README, CREDITS and server README; local sync scripts; PR descriptions.

## Done and tested

- Merged the PC's `local-work` branches into both repos (Always More Items pages and auto-craft, held light,
  `/pt` commands, watchdog).
- Iron Chests, Tam's Backpacks, Nether Storage, FoodStacks, Apple Slices, BetterF3, Mo' Creatures, Logistics
  Pipes, Mod Menu Babric, Inventory Tweaks 1.31 (patched), EU/MJ converters, Block Helper button in Options.
- Pack test (`pack-test/`): all 69 checks pass with every mod. It now respawns a player who is dead when the world
  opens, keeps the player from being hurt during the run (Mo' Creatures' mobs killed the test player), and logs
  any item saved without a registry name.
- Path tracer interop test: no key clashes, 13 recipe viewer pages, the Quarry auto-crafts from raw materials.
- Server: starts with all the server-side mods. Iron Chests needs a patched server copy
  (`pack-mod/tools/PatchIronChestServer.java`), and Apple Slices is client-only, so it's off the server. The
  multiplayer test passes up to the "travel" step, where this 4-CPU test machine can't keep up with world
  generation. That isn't caused by a mod: it happens without Mo' Creatures too.

## In progress

### Tekkit Classic mods (task: "add all Tekkit Classic mods compatible with Beta 1.7.3")

These have Beta 1.7.3 builds:

| Mod | State |
|---|---|
| Rei's Minimap (StationAPI port 3.2.3, MIT, Modrinth `reis-minimap-ornithe-port`) | Loads. Not added to the pack yet |
| Advanced Machines (IC2 add-on) | Loads. **Must load after IC2**: saved as `zAdvanced_Machines_b173.zip`, otherwise IC2's blocks register under its name and a world's IC2 ores vanish. Recipe viewer fix: `StackHelperMixin` (source only) |
| Wireless Redstone 1.4 + 5 add-ons | Loads. **The Clocker add-on crashes the game when the world saves**: its block gets another number than 116, but it drops item 116, which doesn't exist. Not fixed yet; the downloader leaves the Clocker out |
| Balkon's WeaponMod 5.2.1 | Loads (items registered). Its replacement `LivingEntity` class is left out; `WeaponModLivingMixin` (source only) adds the `sickness` (blowgun poison) and `fKnockBack` fields it needs. Weapons not tried in game yet |

Not possible on Beta 1.7.3 (no build exists): Railcraft (first build is for b1.8.1), RedPower World and Machine
(those are RedPower 2, MC 1.0+; RedPower 1.7.1 for Beta has only the five modules already in the pack),
ComputerCraft, Compact Solars, Nuclear Control, Charging Bench, MFFS, EnderStorage, Additional Pipes,
Forestry (taken out of Tekkit at its author's request, and no Beta build). Iron Chests, inventory sorting, an
Ender chest equivalent (Nether Storage) and power conversion are already in.

The first-launch downloader (path tracer repo, `scripts/modpack/classic-mods/GetClassicMods.java`) can now fetch
and unpack Advanced Machines, Wireless Redstone and WeaponMod (checked by SHA-1). The `get-classic-mods.jar` in
this repo has **not** been rebuilt with it yet.

Next steps:
1. Find the Clocker's real block number (the new pack test check "every block drops an item that exists" prints
   it), then fix it in EE Balance (map its drop to the block's own item), or leave the Clocker out.
2. Run the particles, sorting, and tracer gallery tests with the Tekkit mods in, then multiplayer: these classic
   mods are client-only, so check that a client with them can still join the server.
3. Add Rei's Minimap. Rebuild EE Balance and get-classic-mods.jar, and update README, CREDITS and the release
   scripts (fetch.py and release.py in the tracer repo).

### Server features (source only, all off unless switched on in server.properties)

In EE Balance (`pack-mod/src/main/java/com/alexmcclellan/eebalance/server/`). On first start each adds its
settings to `server.properties`, switched off:

- **Anticheat** (`anticheat=true`): flags sustained speed, timer, attack reach and click rate, block reach and
  fast breaking. 10 points kicks a player; `anticheat-kicks-before-tempban` kicks in a day earns a temporary ban
  (`anticheat-tempban-minutes`). An optional permanent ban (`anticheat-permanent-ban`) uses the server's ban list.
  Ops get `/anticheat status|unban|reset`. Records are kept in `anticheat-records.txt`.
- **Factions** (`factions=true`): `/f create, invite, join, leave, kick, promote, demote, leader, claim,
  unclaim, unclaimall, ally, neutral, sethome, home, info, list, who, map`, plus ops' `safezone` and `bypass`.
  - Claimed land: only members can build or use things there, and explosions don't break blocks.
  - Fighting: no friendly fire, allies can't hurt each other, and safe zones have no fighting at all.
  - Saved in `<world>/factions.txt`.
- **Essentials-style** (`essentials=true`): `/sethome, /home, /delhome, /homes, /spawn, /setspawn, /warp,
  /warps, /setwarp, /delwarp, /tpa, /tpahere, /tpaccept, /tpdeny, /back, /msg, /r, /motd`.
  - Teleports wait `essentials-teleport-delay` seconds and are cancelled if you move or get hurt.
  - Saved in `<world>/essentials.txt`.

It compiles but **has not been run on a server yet**. Next: start the test server with it, join, and try
every command and rule with all three turned off, then on. Then add a server section to the README and to
server/README.md.

### Skins in the path tracer (path tracer repo, source only)

The path tracer squashed today's 64 x 64 skins into a 64 x 32 layer, so players with modern skins (MojangFix
loads them) were drawn wrong. The fix:
- skin layers are now 64 x 64
- each box carries a row scale (MojangFix stores the model's texture height on ModelPart)
- the OpenGL and Vulkan shaders read it (vkpath.spv recompiled with `scripts/compile-vk-shaders.sh`;
  glslang 15 reproduces the old .spv byte for byte)
- a skin is copied again when Beta reloads or deletes its texture (`TextureManagerMixin`), so a player who
  leaves can't pass their skin to someone else

It builds but hasn't been looked at in game yet. Next: run the path tracer's new `skin` test part
(`modtest.only=skin`), which colours each body part differently and compares Beta's renderer with the tracer.
Put a real skin at `.minecraft/betapt/modtest-skin.png` to look at one. Note that MojangFix downloads skins over
plain http, which is blocked in the test sandbox; a normal PC is fine.

## Test setup (for whoever resumes)

The test client and server lived in a scratch folder of the session that's now paused: Xvfb `:99`, the client
started with KnotClient, and `-Dpacktest.only=<parts>` choosing the pack test's parts (libraries, stacks,
particles, chests, backpacks, power, netherstorage, mocreatures, logisticspipes, hud, options, sorting).
`pack-test/drive-input.sh` presses the keys the test asks for. To rebuild it: copy `client/instance/.minecraft`,
add the classic mods with get-classic-mods, put `pack-test/build/libs/pack-test-1.0.0.jar` in `mods`, and run
on a virtual display. Run one test client at a time: two at once share the mods folder and spoil both runs.
