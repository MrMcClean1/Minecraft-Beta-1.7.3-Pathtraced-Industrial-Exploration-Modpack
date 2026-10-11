# Beta 1.7.3: Path Traced Industrial Exploration

A Minecraft Beta 1.7.3 modpack built around [Beta Path Tracer](https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtracing-Mod),
real-time path tracing for Beta (Vulkan ray tracing, OpenGL fallback), with:

- **Industrial:** IndustrialCraft 2, BuildCraft (the StationAPI port), RedPower (Core, Logic, Lighting, Wiring, Array),
  Equivalent Exchange with a difficulty setting (EE Balance, this pack's own mod)
- **Exploration:** The Aether, Twilight Forest, Better World Options
- **Quality of life:** Always More Items (recipe viewer), Mod Menu, Inventory Tweaks, Block Helper, MojangFix
- **Under the hood:** Babric (Fabric for Beta), StationAPI, Apron (runs the classic ModLoader/Forge mods; patched copy)

## Play

Needs **Java 21** and MultiMC or Prism Launcher.

1. Download `BetaPT-Modpack-<version>-MultiMC.zip` from [Releases](../../releases).
2. In the launcher: Add Instance, Import from zip, pick the file. Set the instance to Java 21.
3. Launch. Before the first start, `get-classic-mods.ps1` downloads IndustrialCraft 2, RedPower,
   Equivalent Exchange and Twilight Forest from the Internet Archive (their authors never gave a licence to
   re-share them, so they aren't in this repo). That script is for Windows; on other systems download the files
   it lists into `.minecraft/mods` yourself.

Or copy `client/instance` from this repo into your launcher's `instances` folder.

Path tracer settings: Options, Video Settings, Path Tracer (presets Beta, Faithful, Realistic). Its keys are in
Options, Controls. Block Helper uses F7 and F9, so the path tracer's on/off and denoiser keys move to F6 and F12.
Block Helper's advanced-info key is left Alt (Ctrl is IndustrialCraft's suit key).

## Recipes

Always More Items (JEI for Beta) lists every item beside your inventory and starts in **recipe mode**: click an item
(or hover it and press R) for how to make it, right-click (or U) for what it's used in. Besides crafting and smelting from every mod,
it has pages for IndustrialCraft 2's Macerator, Extractor and Compressor and the Aether's Enchanter and Freezer (EE
Balance adds those), and BuildCraft's own (Assembly Table, Refinery, engine fuels). Clicking a machine's progress
arrow opens its recipes. Cheat mode (giving items) is ctrl-click on the gear button below the list; on a server it
needs op. Its settings: the gear button, or Mod Menu.

The server needs it too (it's in `server/mods`): StationAPI checks that both sides know the same network packets,
so a client with it can't join a server without it. On a server the viewer shows the server's recipes, so the
single-player-only mods' crafting recipes aren't listed there.

## Equivalent Exchange difficulty

Options has an "Equivalent Exchange" button (single player), saved in `.minecraft/config/eebalance.properties`
as `difficulty=off|easy|normal|hard`. The default is **Normal**.

| Level | What changes |
|---|---|
| Off | Nothing from EE can be crafted (EE blocks already in a world stay) |
| Easy | EE as its author made it: 4 iron to 1 gold, 4 gold to 1 diamond |
| Normal | Every Philosopher's Stone exchange costs twice as much (half the output, or twice the materials) |
| Hard | As Normal, and exchanges only go down in value; no Gem of Eternal Density |

Its source is in `pack-mod/` (build with Gradle, Java 21). A server reads the same file from its `config/` folder,
for when EE runs on servers.

## Server

`server/` (or `BetaPT-Modpack-Server-<version>.tar.gz` from Releases): a Babric server with StationAPI, The Aether,
BuildCraft, Better World Options, Always More Items, Apron and RedPower. Java 21, then `./start.sh`. The first start downloads Mojang's
Beta 1.7.3 server jar (checked against the original) and RedPower's server files. Port 25565, offline mode: change
both in `server.properties`. See `server/README.md` for running it on a Raspberry Pi.

Single player only: IndustrialCraft 2 and Equivalent Exchange never had server versions for Beta 1.7.3, and Twilight
Forest's server version replaces Minecraft's own server files, which a Babric server can't load. Their client files
don't stop you joining a server; their items just don't exist there.

## Multiplayer extras

- **Held light:** a torch (or glowstone, a jack o'lantern, a lava bucket, a modded light block) in your hand lights
  the area for mob spawning, melting and growth, like a placed torch, in single player and on the server. Off:
  `held-light=false` in the server's `server.properties`, or `heldLight=false` in `.minecraft/config/eebalance.properties`.
- **Server commands** (EE Balance): `/pt heldlight` and `/pt tps` (server health), and for ops `/pt tp x y z`, `/pt go dx dz`,
  `/pt dim overworld|nether|aether`, `/pt give id`, `/pt take id`, `/pt setblock x y z id [meta]`, `/pt weather rain|clear`.
  See `server/README.md`.
- **Server watchdog** (EE Balance): if the server freezes, `server.log` says where (`[EE Balance] Server tick stuck`).
  Lighting work is capped at 40 ms a tick so a new dimension can't stall a slow server (`lighting-budget-ms`).

## Known limits

- BuildCraft is the StationAPI port (BuildCraft for Minecraft 1.2.5's features), not the classic 2.1.1: worlds made
  with an older version of this pack lose their classic BuildCraft blocks.
- BuildCraft engines and chutes are traced from the model boxes their renderer draws (with the engine's moving
  piston); the chute's tapered middle is approximated by three steps.
- Twilight Forest areas generated with an older version of the pack stay empty; new areas generate normally.
- The Twilight Forest is the heaviest place for the path tracer: its canopies are almost all leaves. The pack gives
  it its own path tracer settings, Render scale 65% with Leaves: Fancy (top button of the Path Tracer menu, while
  you're there); everywhere else starts at 75%. If it's still slow, Leaves: Fast helps most there.
- EE Balance also carries the pack's fixes, so keep it installed on clients and servers: BuildCraft crashed when
  creating a new world (its oil generator wasn't made yet), and IndustrialCraft 2's blocks dropped items that don't
  exist and 51 of its recipes (most machines, Refined Iron, rubber wood planks) could never be made, because the mod
  still used its blocks' numbers where StationAPI had given their items different ones.

## Credits

Every mod is the work of its authors and keeps its own licence: see [CREDITS.md](CREDITS.md). This repo's own
files (scripts, setup) are MIT. Not affiliated with Mojang or Microsoft.
