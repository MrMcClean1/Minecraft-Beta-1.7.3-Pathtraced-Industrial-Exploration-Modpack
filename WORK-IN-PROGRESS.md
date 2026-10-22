# What's left

Everything below is the state at the end of this round of work. Both repos are on `claude/practical-curie-epgb7h`
(PRs open). **The jars in `client/` and `server/` are the built, tested ones.**

## Status

Version **1.0.0** is ready to publish: `betapt/scripts/modpack/release.py` builds the release files from this repo
(its client instance and server), `publish-github.bat` uploads them once both repos and their `v1.0.0` tags are pushed.

## Done and tested

- Merge of the PC's `local-work` branches; Iron Chests, Tam's Backpacks, Nether Storage, FoodStacks, Apple Slices,
  BetterF3, Mo' Creatures, Logistics Pipes, Mod Menu Babric, patched Inventory Tweaks 1.31 (Z sorts), EU/MJ converters.
- Tekkit Classic mods that exist for Beta 1.7.3: Advanced Machines, Wireless Redstone (+ add-ons), Balkon's WeaponMod,
  Rei's Minimap. They load, and no block drops an item that doesn't exist (Wireless Redstone's numbers are fixed by
  EE Balance's `ClassicIdFix`). Not in Beta 1.7.3 at all: Railcraft, RedPower World/Machine, ComputerCraft, Forestry...
- Server features in EE Balance, off unless turned on in `server.properties`: anticheat, factions, Essentials-style
  commands. Tested on a one-player test server (details in `server/README.md`).
- 64 x 64 skins in the path tracer (OpenGL path checked on a colour-coded test skin).
- `pack-test/` (82 checks in the full run, including the `tekkit` part with the WeaponMod checks) and the path tracer's modtest (recipe viewer, multiplayer, skins).
- `INSTALL-LOCAL.md` and `tools/`: pull both repos to a PC and make a Prism import zip.

## Latest round: more Tekkit-style mods, bonus chest, death chest

- Added MineFactory Reloaded 1.1.2 (IC2 build), Elevator, Redstone Logic Gates 4.1.2 (repacked without its Forge) and
  Force Field Engine, through the first-launch downloader (checksums, all fetched and unpacked in a test).
  Skipped on purpose: Power Tools (extends Minecraft's tool-material enum), Steel Chest (duplicates Iron Chests),
  old Backpacks (duplicates Tam's Backpacks). Nobody could confirm that any of the seven were in Tekkit Classic.
- Duplicate removed: StationAPI's Inventory Tweaks 2.6.1 (the classic 1.31 does the same job; sorting passes all
  12 checks without it).
- New in EE Balance: **bonus chest** (a chest of starting items at a new world's spawn) and **death chest** (items
  in a chest where you die), settings in `eebalance.properties` / `server.properties` (README has the table). No
  existing bonus-chest mod exists for Beta 1.7.3 (searched Modrinth; Better World Options doesn't have one).
  The old Death Chest mod replaces Minecraft's PlayerInventory class, so its behaviour was rewritten as a mixin.
- Tests (all on the 50-mod-file install): pack test 76/77 then 21/21 on the rerun parts (the one failure was the new
  death-chest test counting only 72 items while the player carried 109); path tracer non-gallery parts
  (overworld, parity, lights, effects, hand, crack, mobs, interop, dimensions); multiplayer with the server features
  and the anticheat checking ops: all passed, no anticheat flags during normal play.
- **Superseded, see "Gap-closing round" above:** earlier, narrower gallery result (quick mode off, so every block gets the full
  settle time), 2 of the 13 new classic-mod blocks are flagged: **Force Field Engine** and **Conveyor Belt** show the
  wrong texture in both tracers (a grey machine face instead of the blue field; an orange face instead of the
  conveyor), though Beta's own renderer draws them right. Planter, Wireless Receiver/Transmitter/Clocker, Elevator,
  Advanced Machines, Harvester, Fertilizer and Logic Gates are fine. (An earlier run said 7 were flagged: that was
  quick mode's short waits, which also make plain vanilla blocks like wood and glass show "GL detail 0".
  Do not trust the OpenGL column of a quick run.) A lookup through Apron's ModLoader texture table
  (`ClientModLoaderEvents.TEXTURES`) was tried and didn't change these two, so it was reverted; cause not found.
- The full block gallery for every older mod block was not completed: a full run takes over an hour on the
  software renderer (about 1.5 s a frame), and quick mode (`modtest.quick`) only does one page and gives false
  flags. The first 8 pages of the full run found nothing flagged; run `modtest.only=gallery` on a PC with a real GPU.

## Gap-closing round (full gallery, weapons)

- **WeaponMod weapons tested** (pack test `tekkit` part): 10 spear and knife items hurt a zombie, 6 javelin and
  flail items spawn their entities when used, poison works. Dynamite (a held, primed fuse) and the musket, crossbow
  and blowgun (reload/ammo mechanics) are not exercised.
- **Full block gallery run to the end** (quick mode off, 9 pages, 193 blocks, about 35 minutes). **36 blocks are
  flagged.** The flagged sheet shows real defects in the path tracer's textures, the same in OpenGL and Vulkan:
  - IC2 blocks (Machine, Generator, Machine2, Copper/Tin/Uranium Ore, Mining Pipe, Rubber Wood, Industrial TNT, Nuke,
    Electric, Luminator) come out **purple** (missing texture) in the tracer.
  - Aether Zanite Block, Enchanted Gravitite, dungeon stones and the Aether chests have the wrong texture.
  - BuildCraft Builder/Frame/Diamond pipe and the Logistics Pipes are slightly off (colour diff 0.10 to 0.19).
  - Force Field Engine (wrong face), Reinforced Glass/Door and the Elevator are wrong.
  Beta's own renderer draws all of these correctly.
- **IC2 purple blocks: found and fixed.** Bisecting the mod set showed Mo' Creatures was the trigger (it makes the
  game atlas grow from 2048x1024 to 2048x2048). Then the path tracer's block capture read the atlas's purple
  "no texture" fill for IC2 blocks instead of their real sprite. The tracer now ignores a capture that lands on
  one of those purple tiles and falls back to the block's own texture sheet. Rerun of the full gallery (193
  blocks): flagged blocks went from 36 to 24; Machine, Generator, Machine2, the ores, Mining Pipe, Rubber Wood,
  TNT, Nuke and the rest of IC2 are fine again (diff 0.002).
- **Second fix: texture lookup per atlas pixel.** StationAPI's sprites aren't aligned to the 16 pixel grid, so the
  tracer's lookup (one cell per 16 x 16 pixels) sometimes picked the neighbouring sprite: Aether's Zanite Block,
  Gravitite, dungeon stones and chests, IC2's Reinforced Glass and Door, Chute, Force Field Engine, Conveyor Belt and
  Elevator were wrong because of it. Now one cell per pixel. Full gallery rerun (`gallery-full3.txt`): **15 of 193
  blocks flagged, down from 36.**
- **Still flagged (15), small differences (0.10 to 0.19):** BuildCraft Builder, Frame, Diamond Transport Pipe and
  Redstone Engine, and 11 Logistics Pipes/Chassis. The textures are right; the tracer draws them a little paler and
  softer than Beta (thin dark outlines and bright edges on small cube models). Cosmetic; cause not found.
- The first full gallery pass is saved as `reports/gallery-full.txt` (after the IC2 fix `gallery-full2.txt`, after the pixel lookup fix `gallery-full3.txt`) in the test folder (not in the repo).

## Round: your screenshots, your world

- **Grass tops drawn as a black-and-green grille (in Beta's own renderer too, so not the path tracer):** MineFactory
  Reloaded animates its conveyor and harvester faces with a texture effect on a sprite number Apron hands out as a
  negative one (-2, -3, ...). StationAPI paints that animation over terrain sprite 0, the grass block's top. Fixed by
  MineFactory's own option `AnimateBlockFaces=false` (still pictures instead): shipped in
  `config/mod_MineFactory.cfg` and set again by the first-launch downloader at every launch, so installs that already
  have the file get it too. (Their animations are back since the issues round, see above.)
- **Bonus chest in the world settings:** Create New World has a "Bonus chest: ..." button (Settings file, Off, Starter,
  Diamond kit, Survival kit). The chest in your screenshot (golden apple, diamond tools, flint and steel) is in your
  saved world itself, not made by this pack; the *Diamond kit* preset is the same idea for new worlds.
- **Your world as a test:** `pack-test/worlds/` has it; the `userworld` part opens it with today's mods (all pass:
  nothing missing, IC2 blocks intact). So the new mods can be added to an existing world.

## Round: the GitHub issues (#3 to #14)

- **#9 shared keys:** besides R (Always More Items' recipe and EE's Release Charge), Rei's Minimap used M (also
  IndustrialCraft's Laser Mode) and Z (also sorting). New defaults: Release Charge N, Laser Mode L (`options.txt`),
  minimap zoom Y (`mods/rei_minimap/keyconfig.txt`). Pack test `options`: no two controls share a key (42 in use).
- **#5 Block Helper chat lines:** its `fixernotify` setting doesn't stop the FontFixer message (pre12 and pre14 alike),
  so EE Balance carries a marker class under FontFixer's name, and turns the "new version" check's message off at the
  title screen (the pack pins its mods). Pack test `options`: no such lines in chat.
- **#7 MineFactory animations:** back on. Apron gave animations the placeholder texture number, which landed on the
  grass top; EE Balance now maps it to the real sprite (ApronAnimationSpriteMixin) and adds MineFactory's animations
  on top of its still pictures (`AnimateBlockFaces=false` stays, it's what gives the faces a sprite). The conveyor's
  own renderer used Beta's 16 x 16 grid for its texture position; while it draws, its texture coordinates are moved
  to its sprite (ConveyorUv). Pack test `minefactory` (shots: moving belt, grass tops).
- **#4 the extra chest:** it's the Twilight Forest's supply chest (mod_TwilightForest.GenerateSurface puts one near
  every new world's spawn point). The pack's bonus items now go in it: one chest. Pack test `extras`.
- **#3 oil:** BuildCraft's oil texture is near-black, so black is right. The light lines were the path tracer drawing
  each oil block of a column lowered, with gaps: a modded liquid under the same liquid is now full height (OpenGL
  shaders and the Vulkan mesher). Pack test `oil` (traced shot). Not checked on Vulkan (no GPU here).
- **#6 "paler" blocks:** they were missing, not paler. BuildCraft keeps its render pass in a static; when the path
  tracer captured the pipes after a see-through pass they drew nothing, so every BuildCraft and Logistics pipe was
  absent from the traced view (the colour check only caught the ones unlike the platform). Captures now run in the
  first pass: pipes trace as their centre piece. Their arms to neighbours still aren't traced.
- **#12 WeaponMod:** crossbow, blowgun and musket fire, reload while held and fire again; dynamite is lit, thrown and
  its fuse runs out (pack test `tekkit`). Their reload state belongs to the item, so two crossbows reload as one (the
  mod's own design).
- **#13 downloader:** fetched all 15 classic mods into an empty mods folder (Linux; not a clean Windows PC).
- **Test machine note:** the test world's player can sink into the test platform while the software path tracer runs;
  the `scene` and `oil` parts stand you back on it every couple of ticks.

- **#11 two players (found a crash):** two players on the pack's server closed each other's game the moment they
  met. The server sends what each player wears including the Aether's accessory slots (5 and up); StationAPI's
  equipment packet handed those to an equipStack that knows only 0 to 4 (ArrayIndexOutOfBoundsException, then Beta
  closed without a crash screen). EE Balance now puts accessory slots in the accessory inventory
  (OtherPlayerEquipmentMixin). Also, a delayed teleport (/tpaccept, /home...) no longer cancels while you're only
  falling or bobbing in water: just walking away does. The path tracer's multiplayer test has a two-player mode
  (`-Dbetapt.mpTwo` on an op, `-Dbetapt.mpSecond` on the other client, also an op): /tpahere, a stranger can't break
  blocks on faction land, a member can, no friendly fire, a stranger can hurt you. All pass.

## Round: grass, under water, Timber, Pack Options, world amounts

- **Grass sides looked Fast on Fancy (both tracers):** they were drawn with tile 3 only. Beta on Fancy draws tile 3,
  then tile 38 over it in the biome's grass colour (alpha tested); on Fast only tile 3. The tracers now do the same
  and follow Options > Graphics (OpenGL: uGrassOverlay; Vulkan: ChunkMesher marks grass sides, vkpath.comp's texel).
  Pack test `grass` (shots on Fancy and Fast).
- **Under water (Vulkan):** each chunk was meshed alone, so water had a face on every chunk border; under water that
  face counted as a surface, reflected the world above and drew a hard line. The mesher now reads the blocks over
  its edges from the neighbouring chunks (VkLive keeps them; a neighbour is meshed again when the shared edge
  changes or it arrives). **OpenGL:** the water block your head is in counted as a surface (the ray started inside
  it); still and flowing water count as one water. Both: Beta's blue fog under water (nearly all fog by 28 blocks),
  and the water dims what you see. Pack test `underwater` (OpenGL here; the chunk border is a Vulkan fix: not seen).
- **Timber:** see README, Pack Options. Leaves of the felled tree drop at once (no log within 4 blocks, Beta's decay
  rule), so saplings come straight away; a tree beside it keeps its leaves. Planks aren't logs (Beta calls them
  "wood"). Pack test `timber`: oak (5 logs, saplings, axe wear), sneaking, bare hands, IC2 rubber tree off then on.
- **Shift-click into modded chests:** ScreenHandler's quickMove for chest-like screens (9+ plain slots, then yours).
  Pack test `quickmove`.
- **Mob volume:** World.playSound with a mob as the source is scaled. Pack test `mobvolume`.
- **World amounts:** see README. Ores, dirt/gravel/clay, dungeons and lakes are made 0 to 3 times, through Beta's
  generators, which IC2 uses too (copper, tin, uranium). Pack test `worldamounts` and `worldgenmods` (two new worlds
  from one seed at none and at 100%: every ore, gravel and clay count goes to 0, IC2's included).
- **The spawn chest with diamond tools:** the Twilight Forest's supply chest. It now follows the bonus chest setting:
  your items instead of its own, or gone when the bonus chest is off.
- **Settings file:** each start wrote the defaults over `eebalance.properties` before reading it (heldLight,
  deathChest... reset themselves). Fixed.
- **Every modded mob, traced:** pack test `mobs` makes all 63 (Aether, Mo' Creatures, Twilight Forest) and traces
  them: drawn with their skins (OpenGL here).

- **World amounts for the Aether and the Twilight Forest:** their features can't take mixins (the Twilight Forest's
  classes appear only after Apron remaps them), so a SpASM class transformer (FeatureCallTransformer) points every
  mod's call to a feature's generate at WorldGenHook, which sorts the feature by name (ores, other blocks,
  structures; trees and the rest untouched). Pack test `worldamounts`: Aether ambrosium veins, the Twilight Forest's
  stone circle, well and monolith (none: 0 blocks), and Beta's dungeons' loot (64 stacks, 128 at 200%, 0 at none).
- **The Vulkan check's first run was chaos:** a part's own steps ran after all the later parts, so 63 modded mobs
  (Valkyries, fire monsters...) were loose during the grass and water pictures, with arrows, fire and holes in the
  platform, and some pictures were at dusk. Steps a part adds now run right after it, and each part starts on a clean
  platform at midday (no leftover mobs, arrows, items or fire; holes filled). The first run's report and shots are
  kept as report-first-run.txt and shots-first-run/ in that instance.

Not checked: Vulkan pictures of this round (run Beta PT Vulkan Check again), the Aether's dungeon chests' loot, a
real Aether or Twilight Forest world made at none, Timber on a real server with two players.

## Round: end game options

- **End game** (README, End game): boss trophies (three StationAPI items with their own pictures; an Aether boss
  drops its tier when it dies; crafting checks the trophy through the crafting screen's player and the result slot
  uses it up; multiplayer: the server decides), goals with optional rewards (off by default), announcements and
  /goals top on a server, Twilight treasure (hollow hills' chests by size), world amount presets and this world's
  amounts in single player (/worldamounts on a server), faction wars (/f war, /f peace). Single player toggles take
  effect at once; a server re-reads them with /endgame reload. Pack test `endgame` (all pass) and `screens`.
  Server, two clients: /endgame reload, /goals, /goals top, /worldamounts, /timber, and faction wars (a faction at
  war breaks a block in your land; after peace it can't) pass. The two-player test's "a stranger can hurt you" check
  used to fail: the hit landed (health 20 to 18 on the server), but the test server runs with spawn-monsters=false,
  which is Peaceful, and Peaceful heals a heart a second, so it was gone before the test looked. It now watches for
  the drop as the hit lands, and passes.
- **Found and fixed in this round:** purple bits when breaking IC2's ores (Forge drew them with the mod's own sheet
  bound but atlas coordinates); shift-click in Beta's chest, furnace and crafting table (Inventory Tweaks took the
  click: its move-all is now Space + click) and its "Index -1" chat error; flowing water's steps left gaps in the
  Vulkan tracer (light seams, a dark wall from under water); the Twilight Forest made its supply chest again when
  another chunk by spawn was decorated later (it's emptied again). Flat gets Beta's decoration, Skylands more of
  IC2's ores and rubber trees (README: World types).
- **Every Better World Options world type** (Default, Amplified, Skylands, Flat, Alpha 1.2.0 and 1.1.2_01, Infdev 611,
  420 and 415, Early Infdev, Indev 223, MCPE): pack test `worldtypes` makes each at normal amounts and at none. All
  open; the mods' world generation runs in all of them (it comes through StationAPI's populate event, not the
  generator): IC2's ores are there in every type with stone, and at none no ore from Beta or IC2. Flat and Skylands
  have no ores of their own. Indev's own ore and lake code is scaled too (mixins into Better World Options).
- **Found and fixed: Skylands hung while generating.** IC2's rubber tree generator looks down a column for the ground
  with no bottom; over the void it never stopped. WorldGenHook makes IC2's rubber trees itself, safely.

## Checking this update on a real GPU (Vulkan)

MultiMC has an instance **Beta PT Vulkan Check**: a fresh install of this version plus the pack test.
1. Launch it. The pack test runs by itself (about two minutes) and closes the game. Its report is
   `.minecraft/packtest/report.txt`, the pictures `.minecraft/packtest/shots/` (`scene-vulkan.png` and
   `scene-opengl.png`: pipes, chassis, engine, frame, conveyor; `oil-vulkan.png`; `minefactory-1/2.png`).
2. Launch it again: the path tracer's full test runs by itself this time (block gallery in Beta, OpenGL and Vulkan,
   lights, mobs, skins, dimensions; the pack test set it up, and it switches itself off afterwards). Its report is
   in `.minecraft/betapt/modtest/<date>/`. To run the pack test again, delete `.minecraft/packtest/report.txt`.

## Not done / not checked (be honest about these)

- **Vulkan and real GPU speed:** this round's tracer fixes (pipes, oil columns) are checked in OpenGL only here; run
  the Vulkan check above. NVIDIA and Intel cards still untried.
- **Pipe arms** aren't traced (pipes show their centre piece).
- **Rei's Minimap and Advanced Machines in play**, beyond loading without errors.
- **`get-classic-mods.jar`** fetched all 15 mods into an empty `mods` folder here (Linux); a fresh Prism import on a
  clean Windows PC is still worth a try.
- The pack test's kinesis-pipe power check depends on test order (it shared space with the Logistics Pipes part);
  moved beside the player, passes in both orders tried.

## Setup of the test machine (for whoever resumes)

Xvfb `:99`, the client started with KnotClient, `-Dpacktest.only=<parts>` choosing the pack test's parts,
`pack-test/drive-input.sh` pressing the keys. Run **one** test client at a time: two share the mods folder.
For the server features test: put `essentials=true`, `factions=true`, `anticheat=true` in `server.properties`,
`spawn-monsters=false` on a fresh world (mobs kill the test player), and run the tracer with
`modtest.server=127.0.0.1:<port>` and `-Dbetapt.mpFeatures=true` (add `-Dbetapt.mpAnticheat=true` for the probe).

## Plan agreed 2026-10-22 (Requests_for_Claude.pdf)

- Done: Alpha pack grey tall grass and ferns (flat Alpha-green colour maps, grass and oak leaf tiles divided by them), Chunk Loader, Advanced / Hybrid / Ultimate solar panels, music player with six CC0 tracks.
- Not checked: engine shaking under Vulkan (engines now get no motion vectors, `EntityCapture.entBer`; OpenGL unchanged), chunk loader keeping chunks on a real server with players away, music playback with sound (the cloud test has no sound card).
- Next: Tekkit Classic (1.2.5) with Beta survival rules (no sprint, no hunger), then the path tracer on real Alpha 1.1.2_01 (Ornithe), later more mods on Alpha.
- Player bots for every non-vanilla pack: scripted (no AI service, nothing paid), light enough for the Pi 4 (4 GB) server and single player; same claims, factions and anti-grief rules as players.
- Later: Tekkit SMP (looks like 1.12.2 Forge, not confirmed) with Beta survival rules.
- Split into repos: betapt (tracer), betapt-modpack (this), then one per new target.
- Check the Alpha texture pack's other tinted blocks from mods (IC2 rubber leaves) in the path tracer.
