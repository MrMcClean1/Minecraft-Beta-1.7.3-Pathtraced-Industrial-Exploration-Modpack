# What's left

Everything below is the state at the end of this round of work. Both repos are on `claude/practical-curie-epgb7h`
(PRs open). **The jars in `client/` and `server/` are the built, tested ones.**

## Done and tested

- Merge of the PC's `local-work` branches; Iron Chests, Tam's Backpacks, Nether Storage, FoodStacks, Apple Slices,
  BetterF3, Mo' Creatures, Logistics Pipes, Mod Menu Babric, patched Inventory Tweaks 1.31 (Z sorts), EU/MJ converters.
- Tekkit Classic mods that exist for Beta 1.7.3: Advanced Machines, Wireless Redstone (+ add-ons), Balkon's WeaponMod,
  Rei's Minimap. They load, and no block drops an item that doesn't exist (Wireless Redstone's numbers are fixed by
  EE Balance's `ClassicIdFix`). Not in Beta 1.7.3 at all: Railcraft, RedPower World/Machine, ComputerCraft, Forestry...
- Server features in EE Balance, off unless turned on in `server.properties`: anticheat, factions, Essentials-style
  commands. Tested on a one-player test server (details in `server/README.md`).
- 64 x 64 skins in the path tracer (OpenGL path checked on a colour-coded test skin).
- `pack-test/` (70 checks in the full run, plus a `tekkit` part: 5 checks) and the path tracer's modtest (recipe viewer, multiplayer, skins).
- `INSTALL-LOCAL.md` and `tools/`: pull both repos to a PC and make a Prism import zip.

## Not done / not checked (be honest about these)

- **Vulkan view of the new skins, and real GPU performance:** the test machine only has a software renderer.
- **WeaponMod's weapons in play** (spear, musket...): 36 items register and poison works on a test zombie (20 to 9
  health in 20 s), but nobody has swung a halberd or fired a musket yet; knockback is untested.
- **Two-player cases** of the server features (`/tpa`, a stranger blocked from a faction's land, friendly fire).
- **Rei's Minimap and Advanced Machines in play**, beyond loading without errors.
- **`get-classic-mods.jar`** in `client/instance` was built from the new downloader but not run end to end from
  an empty `mods` folder on a clean PC (it ran from a script and produced all files). Try a fresh Prism import.
- The Vulkan shader `vkpath.spv` was recompiled; the old one was reproduced byte for byte with the same tool first.

## Setup of the test machine (for whoever resumes)

Xvfb `:99`, the client started with KnotClient, `-Dpacktest.only=<parts>` choosing the pack test's parts,
`pack-test/drive-input.sh` pressing the keys. Run **one** test client at a time: two share the mods folder.
For the server features test: put `essentials=true`, `factions=true`, `anticheat=true` in `server.properties`,
`spawn-monsters=false` on a fresh world (mobs kill the test player), and run the tracer with
`modtest.server=127.0.0.1:<port>` and `-Dbetapt.mpFeatures=true` (add `-Dbetapt.mpAnticheat=true` for the probe).
