# Beta 1.7.3: Path Traced Industrial Exploration

A Minecraft Beta 1.7.3 modpack built around [Beta Path Tracer](https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtracing-Mod),
real-time path tracing for Beta (Vulkan ray tracing, OpenGL fallback), with:

- **Industrial:** IndustrialCraft 2, BuildCraft, RedPower (Core, Logic, Lighting, Wiring, Array), Equivalent Exchange
- **Exploration:** The Aether, Twilight Forest, Better World Options
- **Quality of life:** Mod Menu, Inventory Tweaks, Block Helper, MojangFix
- **Under the hood:** Babric (Fabric for Beta), StationAPI, Apron (runs the classic ModLoader/Forge mods; patched copy)

## Play

Needs **Java 21** and MultiMC or Prism Launcher.

1. Download `BetaPT-Modpack-<version>-MultiMC.zip` from [Releases](../../releases).
2. In the launcher: Add Instance, Import from zip, pick the file. Set the instance to Java 21.
3. Launch. Before the first start, `get-classic-mods.ps1` downloads IndustrialCraft 2, BuildCraft, RedPower,
   Equivalent Exchange and Twilight Forest from the Internet Archive (their authors never gave a licence to
   re-share them, so they aren't in this repo). That script is for Windows; on other systems download the files
   it lists into `.minecraft/mods` yourself.

Or copy `client/instance` from this repo into your launcher's `instances` folder.

Path tracer settings: Options, Video Settings, Path Tracer (presets Beta, Faithful, Realistic). Its keys are in
Options, Controls. Block Helper uses F7 and F9, so the path tracer's on/off and denoiser keys move to F6 and F12.

## Server

`server/` (or `BetaPT-Modpack-Server-<version>.tar.gz` from Releases): a Babric server with StationAPI, The Aether,
Better World Options, Apron and RedPower. Java 21, then `./start.sh`. The first start downloads Mojang's Beta 1.7.3
server jar (checked against the original) and RedPower's server files. Port 25565, offline mode: change both in
`server.properties`. IndustrialCraft 2, BuildCraft, Equivalent Exchange and Twilight Forest have no server version
for this setup, so they're single player only. See `server/README.md` for running it on a Raspberry Pi.

## Known limits

- Equivalent Exchange is kept exactly as its author made it, and it is strong: the Philosopher's Stone turns 4 iron
  into 1 gold and 4 gold into 1 diamond, and the Glowstone Aggregator makes endless glowstone. Skip it if you want
  normal difficulty.
- A few blocks with their own renderers still trace as plain boxes or with the wrong texture (BuildCraft engines,
  RedPower lamps, the Nova Catalyst's sides). Beta's own renderer shows them correctly.
- Twilight Forest areas generated with an older version of the pack stay empty; new areas generate normally.
- Holding Ctrl is shared by Block Helper's advanced info and IndustrialCraft's suit key. Rebind one in Options,
  Controls if it bothers you.

## Credits

Every mod is the work of its authors and keeps its own licence: see [CREDITS.md](CREDITS.md). This repo's own
files (scripts, setup) are MIT. Not affiliated with Mojang or Microsoft.
