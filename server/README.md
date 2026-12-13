# Beta PT modpack server (Raspberry Pi)

Beta 1.7.3 + Babric (Fabric Loader 0.19.5) + StationAPI, The Aether, BuildCraft (StationAPI port, with NyaLib and
UniWrench) and Logistics Pipes, Better World Options, Iron Chests, Tam's Backpacks, Nether Storage, FoodStacks,
Mo' Creatures, Battle Towers, Mineshafts, Aether Expansion and It's Not Copper Tools (server copies, below), Tropicraft, Maps and Frames, Elemental Arrows, Foodies, Not Enough Food, Animal
Breeding, Campfire (with FarnUtil), What Are You Scoring, Always More Items (the recipe viewer: clients have it, and they can only join a server that has it too), Apron, RedPower and EE Balance (the pack's own mod: it carries the pack's fixes,
including the one that stops BuildCraft crashing a brand new world). Tested starting, generating a new world and a
full modpack client joining, on Linux with Java 21 (port 25565, offline mode, like your other server).

Apron is a patched copy (apron-3.5.0-betapt.jar, made by betapt/scripts/modpack/patch-apron.py --server):
the original crashes at start. So is Iron Chests (iron-chest-0.6.0-server.jar, made by
pack-mod/tools/PatchIronChestServer.java): the original registers its chest screens where a server loads it, and a
server has no screens, so it crashes at start too. Clients keep the original.

All 15 classic Beta 1.7.3 ModLoader/Forge mods (Twilight Forest 1.4, IndustrialCraft 2 v1.00, Advanced Machines,
Equivalent Exchange 3.55, Wireless Redstone + 5 addons, Balkon's WeaponMod, ForceField, LogicalGates, Elevator, and
MineFactory Reloaded) now run natively on the Babric + StationAPI + Apron dedicated server via the ASM 9 build
pipeline in `pack-mod/tools/` (`BuildTwilightServerZip.java`, `TranscompileClassicServer.java`, and
`PatchApronServerMixins.java`). Rebuild all 15 classic server zips and the patched Apron jar in one command:

```powershell
.\server\build-classic-smp.ps1 `
    -ClientModsDir "$env:USERPROFILE\Desktop\MultiMC\instances\BetaPT-Modpack\.minecraft\mods" `
    -TwilightServerZip "<path-to-twilightforest_server.1p4_b173.zip>" `
    -PatchApron -SyncConfigs
```

Better Nether Beta is left out everywhere: it does not work with the current StationAPI.

Which mods are on: `config/packmods.properties` (preset All Mods, Adventure or Science, and `on=`/`off=` mod ids;
the first start writes it with the ids listed). `start.sh` applies it before the server starts, by renaming mod files
to `.disabled` and back. Players who join are told what the server has off. The client-only mods (UniTweaks, Legacy
World Backup, SmoothBeta) aren't here.

It's Not Copper Tools and Aether Expansion run here as server copies (notcoppertools-v2.1.0-betapt-server.jar,
aetherex-1.1.0-server.jar, made by pack-mod/tools/PatchServerCopy.java): their code reaches into client-only game code
(It's Not Copper Tools' geysers and ash slimes make particles; an Aether Expansion block-drop patch asks the client's
Minecraft about the player), which a server hasn't. In the copies those methods do nothing (the ash slime's landing and
the geyser's update keep their real work, just without the particles), and It's Not Copper Tools' dye patch, which
patches client-only code, is left out. The tool also finds game methods only the client has: the geyser asked its
block entity for its block that way, which crashed the server the first time a geyser ticked (players then timed out
after 60 s); in the copy it looks up the block at its own position instead. With them the server has the same blocks and items as a client with every
mod, so clients join with everything on (tested 2026-12-02 with a local server).

New land (2026-12-02): It's Not Copper Tools' trees made Beta's lighting queue overflow (over 1,000,000 updates,
thrown away) every time land generated: their leaves set their distance from a log block by block, and Beta queued
relighting for each. EE Balance now skips relighting for those changes, which can't change light: generating 121
chunks went from a peak of 991,000 queued updates to 189,000 (pre-merge 157,000). A file named genbench next to the server times new land
(EE Balance server.GenBench, result in genbench-result.txt).

Players dropped after 60 s (2026-12-02), all fixed in EE Balance or the server copies, and the multiplayer test
(new land, back to spawn, the Nether, the Aether, home) now runs to the end:
- It's Not Copper Tools' geyser crashed the server (above), as did its falling blocks: they fall as an entity of its own
  that it never set up for multiplayer. EE Balance (`NctFallingBlockSpawnMixin`) now syncs their spawns cleanly over
  multiplayer using lossless 32-bit block-id encoding. A crashed server keeps running but stops ticking: the watchdog's
  "Server tick stuck" lines follow an "Unexpected exception" in the log.
- After a far teleport (/pt go, /home) with the server busy, the ground could never arrive: Beta's server sends a
  player chunks only when their movement packet arrives, and Beta's client sends none until the ground is there.
  EE Balance now sends the chunks to a player it hasn't heard move for a second (server.ChunkSender). With a busy
  server the ground can still take a while (25 s in the test, lighting 197,000 updates behind).
- On some seeds the server stopped while making the Aether as it first started (a silver dungeon adding its mobs before
  the world could hold them). Fixed; not reproduced on purpose, as that world's seed wasn't saved.

Mod creatures over multiplayer (2026-12-02): a file named entityaudit next to the server makes every mod's entity
once, as a server would tell players about it, and lists any that would crash the server or that players wouldn't see
(EE Balance server.EntityAudit, result in entityaudit-result.txt). Fixed from it, in EE Balance:
- The Aether's fire boss, Slider, mini cloud and fireballs were never seen by players on a server (nothing tracked
  them), and a fireball shot near a player crashed the server. They are now tracked and shown.
- The Aether's mini cloud and Aether Expansion's orange moa named a client handler their mod hadn't registered, which
  crashed every player near one. Each now names its own.
- Any entity the server can't describe to players is now left unseen (the log says so once per kind) instead of
  crashing the server. Known left unseen: the Aether's homing shot (its mod gave clients no way to show it) and It's
  Not Copper Tools' falling blocks (they drop instantly on a server, above).
The pack test's handlers part checks every entity's client handler; `/pt summon id...` (ops) puts entities in a row in
front of you, and `/pt summon clear` removes them.

## Held light and the /pt commands

Held torches light the area around the player who holds them, for the game's own checks, as a torch placed at
their feet would: monsters can't spawn there, snow and ice melt, crops, saplings and grass grow. (The path tracer
also draws the light; Beta's own renderer doesn't show it.) Torches, glowstone, jack o'lanterns, lava buckets and
modded light blocks all count. Turn it off with `held-light=false` in `server.properties` (added on the first start),
then restart.

Commands from EE Balance (type them in chat):

- `/pt heldlight`: what the server sees where you stand: your item's light, the light here with and without it,
  and whether monsters could spawn (anyone)
- `/pt tp x y z`: teleport to a spot (ops)
- `/pt dim overworld|nether|aether|skylands`: go to a dimension, landing on the ground near the same x, z (ops;
  the Skylands is very heavy on a Pi, see below)
- `/pt give id` and `/pt take id`: put one item in your first empty hotbar slot, or take one back (ops)
- `/pt tps`: server health: ticks a second (20 is full speed), tick times, memory, each dimension's loaded chunks and
  lighting queue (anyone)
- `/pt setblock x y z id [meta]`: put a block (ops)
- `/pt weather rain|clear`: start or stop the rain (ops)
- `/pt go dx dz`: move that far and land on the top block there (ops)
- `/pt summon id...`: put entities (by their entity list id) in a row in front of you; `/pt summon clear` removes
  them (ops)

## Timber, shift-click and world amounts

Also from EE Balance, written to `server.properties` on the first start:

| Setting | What it does |
|---|---|
| `timber=true` | Chop a tree's bottom log and the whole tree falls. **On by default** |
| `timber-mode=always` | The mode for players who haven't picked their own: `always`, or `sneaking`. Each player picks theirs with `/timber always` or `/timber sneak` (the pack's Options button sends it); kept in `timber-players.properties` |
| `timber-vanilla-trees=true`, `timber-modded-trees=false`, `timber-tropicraft-trees=true` | Which trees fall: vanilla and Tropicraft palm trees on by default, other modded trees off until enabled |
| `nct-leaf-drops=false` | Copper Tools / Tropicraft leaves require shears to drop leaf blocks (like vanilla) |
| `entity-activation-range=32` | Throttles distant idle mob AI beyond 32 blocks (1/4 mobs, 1/8 squids; 0 = off; never throttles players, bots, or bosses) |
| `timber-needs-axe=true` | Only with an axe or chainsaw |
| `shift-click-chests=true` | Shift-click into modded chests and backpacks |
| `worldgen-ores`, `worldgen-blocks`, `worldgen-structures`, `worldgen-loot`, `worldgen-mobs` | World amounts (1 = normal, 0 = none, 2 = twice as many) for a world that doesn't have its own yet (`<world>/data/eebalance-worldgen.dat`) |

## End game

`boss-trophies`, `goals`, `goals-announce`, `goal-rewards`, `twilight-treasure` and `faction-wars` (see the main
README, End game). Change them while the server runs and type `/endgame reload` (ops). `/endgame status` shows them;
`/goals`, `/goals top`; `/worldamounts` (and, ops, `/worldamounts ores 0.5` or `/worldamounts preset hardcore`: this
world's amounts for chunks made from now on). Goals are kept in `<world>/data/eebalance-goals.dat`.

## Optional features: anticheat, factions, essentials

EE Balance adds three features, **off by default**. The first start writes their settings to `server.properties`
(each with `=false`); change one to `true` and restart.

| Setting | What it does |
|---|---|
| `anticheat=true` | Watches for speed, timer, reach, click-rate and fast-break hacks. 10 points kicks; `anticheat-kicks-before-tempban` kicks in a day (default 3) earns a ban of `anticheat-tempban-minutes` (60). `anticheat-permanent-ban=true` bans on the server's own ban list after `anticheat-tempbans-before-ban` temporary bans (3). Ops aren't checked unless `anticheat-check-ops=true` |
| `factions=true` | Land claims (`factions-claims-per-member`, 8 chunks), build/use protection, `factions-friendly-fire`, `factions-protect-use`, `factions-protect-from-explosions`, `factions-homes` |
| `essentials=true` | `essentials-max-homes` (3), `essentials-teleport-delay` (3 s), `essentials-tpa-timeout` (60 s), `essentials-motd` |
| `sleep-vote=true` (default) | `sleep-vote-percent` (75): the night is skipped once that share of the players in the world are in bed |

Commands (all players unless marked):
- `/anticheat status [player]`, `unban <player>`, `reset <player>` (ops). Flags go to `server.log` and to ops online;
  records are in `anticheat-records.txt`.
- `/f create|invite|uninvite|join|leave|kick|disband|promote|demote|leader|claim|unclaim|unclaimall|ally|neutral|
  sethome|home|info|list|who|map`; ops also `/f safezone` (toggle this chunk: no fighting, ops build only) and
  `/f bypass`. Saved in `<world>/factions.txt`.
- `/sethome [name]`, `/home [name]`, `/delhome`, `/homes`, `/spawn`, `/setspawn` (ops), `/warp`, `/warps`, `/setwarp`
  and `/delwarp` (ops), `/tpa`, `/tpahere`, `/tpaccept`, `/tpdeny`, `/back`, `/msg`, `/r`, `/motd`. Teleports wait
  and are cancelled if you move or are hurt. Saved in `<world>/essentials.txt`.

Tested on a server with one player (commands, teleports, claims, a kick and temporary ban held over a restart and
refused at login). Things that need two people (`/tpa`, a faction keeping out a stranger, fighting rules) follow
the same code paths but haven't been tried with two real players.

## If the server freezes

Clients drop with a time out when the server stops answering for 30 s. EE Balance watches for that: when a server
tick takes over 5 s it writes `[EE Balance] Server tick stuck` to `server.log`, with where the server thread is,
heap and garbage collection figures, the Pi's free memory and swap, and each dimension's lighting queue, then again
every 10 s until it moves. `grep -A50 "tick stuck" server.log` shows it.

Beta works through every queued lighting update in one tick. A newly generated dimension can queue enough to stall
a Pi, so EE Balance works through them one at a time (big ones in slices) and stops after `lighting-budget-ms`
(default `15` ms a tick; `0` = Beta's way), carrying the rest onto the next tick.

Stay out of the Skylands dimension (`/pt dim skylands`) on a Pi: nothing in the pack goes there, and its floating
islands queued over 400,000 lighting updates, which kept the Pi busy for minutes after the player left.

## On the Pi

1. Java 21 (the Aether's accessory library needs it):
   `sudo apt install openjdk-21-jre-headless`  (or Eclipse Temurin 21 for ARM64), then `java -version`.
2. Copy this whole folder to the Pi, for example `scp -r server pi@YOUR_SERVER_IP:~/betapt-server`
   (or unpack the release's server download there: `tar -xzf BetaPT-Modpack-Server.tar.gz` makes `betapt-server`).
3. `cd ~/betapt-server && chmod +x start.sh && ./start.sh`
   Memory: `MEMORY=2G ./start.sh` (default 1536M). On a 4 GB Pi with another server running too, memory is tight:
   if the watchdog shows swap in use while it's stuck, run one server at a time.
4. Connect from the "Beta PT Modpack" instance to `YOUR_SERVER_IP:25565`.

To keep it running after you log out, run it in `screen`/`tmux`, or as a systemd service with
`ExecStart=/home/pi/betapt-server/start.sh` and `WorkingDirectory=/home/pi/betapt-server`.
