# Beta 1.7.3: Path Traced Industrial Exploration

A Minecraft Beta 1.7.3 modpack built around [Beta Path Tracer](https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtracing-Mod),
real-time path tracing for Beta (Vulkan ray tracing, with an OpenGL fallback). Classic tech mods from 2011, the
Aether and the Twilight Forest, lit by real sunlight, torchlight and lava glow.

![A lake at midday in the modpack](docs/images/lake.jpg)

| | |
|---|---|
| ![The Twilight Forest at dusk](docs/images/twilight-forest.jpg) | ![The Nether](docs/images/nether.jpg) |
| ![The Aether](docs/images/aether.jpg) | ![Modded light blocks at night](docs/images/lights-night.jpg) |

## What's in it

| | Mods |
|---|---|
| Tech | IndustrialCraft 2 1.00 with Advanced Machines and MineFactory Reloaded, BuildCraft (the StationAPI port) with Logistics Pipes, Wireless Redstone, Redstone Logic Gates, Elevator, Force Field Engine, RedPower (Core, Logic, Lighting, Wiring, Array), Equivalent Exchange 3.55 with a difficulty setting, EU/MJ power converters (EE Balance) |
| Exploration | The Aether with Aether Expansion, Twilight Forest, Tropicraft, Mo' Creatures, Battle Towers, Mineshafts, Maps and Frames, Elemental Arrows, Balkon's WeaponMod, Rei's Minimap, Better World Options |
| Building and food | It's Not Copper Tools (woods, stones, copper, pots, anvils; its copper and IC2's are one), Foodies, Not Enough Food, Animal Breeding, Campfire |
| Quality of life | Always More Items (recipes), Iron Chests, Tam's Backpacks, Nether Storage, FoodStacks, Inventory Tweaks (sorting; the classic 1.31, patched), InventoryTweaks StationAPI (modern crafting and drag controls), Block Helper, Apple Slices, BetterF3, Mod Menu, MojangFix, UniTweaks, Legacy World Backup, What Are You Scoring, SmoothBeta |
| Graphics | Beta Path Tracer |
| Under the hood | Babric (Fabric for Beta), StationAPI, Apron (runs the classic ModLoader and Forge mods; a patched copy), EE Balance (this pack's own fixes) |

Every mod is the work of its authors; see [CREDITS.md](CREDITS.md).

## Install

You need a Minecraft account and [Prism Launcher](https://prismlauncher.org/) (or MultiMC).

1. In Prism Launcher click **Add Instance**, then **Import**, and paste this link:
   ```
   https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtraced-Industrial-Exploration-Modpack/releases/latest/download/BetaPT-Modpack.zip
   ```
2. Click OK, then **Launch**.

The pack needs Java 21. Prism Launcher 9 and newer can download it by itself; if it asks, let it. Otherwise install
[Java 21 from Adoptium](https://adoptium.net/temurin/releases/?version=21) and choose it in the instance's
Settings, Java. MultiMC's Import from zip takes the same link (MultiMC can't download Java for you).

The first launch takes a minute or two longer. Before the game starts, the launcher runs the pack's small
downloader (`get-classic-mods.jar`), which fetches IndustrialCraft 2, RedPower, Equivalent Exchange and Twilight
Forest from the Internet Archive's [Minecraft Beta 1.7.3 Mod Archive](https://archive.org/details/minecraftbeta1.7.3modarchive)
and checks each file against the copy the pack was tested with. Their authors never gave a licence to re-share
them, so they can't be in the download itself. It works on Windows, macOS and Linux, and only downloads what's
missing. Without an internet connection on the first launch, the launcher stops with a message instead of
starting the game without those mods (a world opened without them loses their blocks).

### What your PC needs

The same as the path tracer (a GPU with OpenGL 4.3; for the faster Vulkan tracer, ray tracing hardware such as AMD
RX 6000 and newer, NVIDIA RTX or Intel Arc), plus about 6 GB of memory for the game (the instance asks for 6 GB).
The pack starts at Render scale 75% with FSR upscaling, and 65% in the Twilight Forest, whose canopies are heavy.
On an AMD RX 7900 XT at 2560x1440 that's about 100 fps in the overworld.

### Updating to a new version

Import the new release the same way; it comes in as a new instance. To keep your worlds, copy the `saves` folder
from the old instance's `.minecraft` folder (right-click the instance, Folder) into the new one. Your path tracer
settings are in `.minecraft/config/betapt-settings.properties` if you want them too.

### Getting the files onto your PC

**Pull everything:** double-click `tools\get-betapt.bat` (Windows), or see the git commands at the top of
[INSTALL-LOCAL.md](INSTALL-LOCAL.md). `INSTALL-LOCAL.md` has the steps: `tools\get-betapt.bat` downloads and later updates both repos with one
double-click, and `tools\install-betapt.bat` makes the zip to import in Prism Launcher.

### Keys

Options, Video Settings, **Path Tracer...** has the path tracer's settings: **Quality** Very Low to Very High, or
Auto, which picks the best that holds 60 fps on your PC; and the Style presets (Off, Beta, Faithful and
Realistic). Block Helper uses F7 and F9, so in this pack F6 turns the path tracer on and off and F12 the denoiser;
F4 steps through the presets. Block Helper's advanced-info key is left Alt (Ctrl is IndustrialCraft's suit key).
K shows your goals. Z sorts (Inventory Tweaks; Space + click moves every stack of that kind, Ctrl + click one item, and shift-click
moves a stack into or out of any chest or machine), J is Mo' Creatures' horse key (H is IndustrialCraft's hover mode) and Page Down the debug
graph (Ctrl is the suit key). F3 shows BetterF3's debug screen. R shows a recipe and U its uses (Always More Items,
in inventory screens); Equivalent Exchange's Release Charge is N and IndustrialCraft's Laser Mode L, so no two controls
share a key. Rei's Minimap: M menu, Y zoom, X large map, C waypoint. All of them can be changed in Options, Controls
(Rei's Minimap in its own M menu). Installs from before this version keep their old keys until changed there.

Options also has a **Block Helper...** button: the settings of the box at the top of the screen that names the block
you look at (its size, position, what it shows).

## From Tekkit Classic

Every Tekkit Classic mod I could find with a Beta 1.7.3 build is in: IndustrialCraft 2, BuildCraft, RedPower,
Equivalent Exchange, Advanced Machines, Wireless Redstone (and its remote, sniffer, triangulator, clocker and power
configurator), Balkon's WeaponMod (spear, halberd, battleaxe, warhammer, knife, flail, javelin, musket, crossbow,
blowgun, dynamite), and Rei's Minimap. Iron chests, Nether chests (the Ender chest's job), backpacks, sorting and
EU/MJ converters stand in for the rest of Tekkit's quality of life.

The others don't exist for Beta 1.7.3: Railcraft's first version is for Beta 1.8.1; RedPower World and Machine are
RedPower 2 (Minecraft 1.0 and later), and the Beta RedPower has only the five modules the pack has; and ComputerCraft,
Compact Solars, Nuclear Control, MFFS, Additional Pipes and Forestry were made later, or taken out of Tekkit.

MineFactory Reloaded (a Tekkit-style mod; I couldn't confirm it was in Tekkit Classic itself) is in too.

Advanced Machines, Wireless Redstone, WeaponMod, MineFactory Reloaded, Elevator, Logic Gates and Force Field Engine, like IndustrialCraft and RedPower, are downloaded on the first
launch (their authors never gave a licence to re-share them).

Also in, though not from Tekkit Classic (as far as I could find out): Elevator, Redstone Logic Gates, and Force Field
Engine (one force field block, not Tekkit's MFFS). Left out on purpose: Power Tools (adds materials to Minecraft's own
tool class, which can't be done safely beside StationAPI), Steel Chest (Iron Chests does that job), and the old
Backpacks (Tam's Backpacks does that job).

## Bonus chest and death chest

EE Balance has two small extras, set in `.minecraft/config/eebalance.properties` (single player) or `server.properties`:

| Setting | What it does |
|---|---|
| `bonusChest=true`, `bonusChestItems=270:1,271:1,269:1,17:12,50:16,297:8` | A chest of starting items appears beside a new world's spawn point. Items are `id:count` (Beta's own item numbers), separated by commas. On by default; server: `bonus-chest` and `bonus-chest-items`, off by default. The Twilight Forest puts its own supply chest near the spawn point of every new world (a golden apple, diamond tools, flint and steel, obsidian and red mushrooms). That chest follows this setting: it holds the pack's items instead of its own, and with the bonus chest off it's removed, so a new world has one chest or none |
| Create New World, **Bonus chest:** button (top left) | Picks the chest for the world you are about to create: *Settings file* (what `eebalance.properties` says), *Off*, *Starter* (wooden tools, logs, torches, bread), *Diamond kit* (diamond tools, golden apple, flint and steel, obsidian, torches, bread) or *Survival kit* (stone tools, logs, torches, pork, crafting table, furnace, chest). Click to step through them |
| `deathChest=true` | When you die, your items go in a chest (two side by side if there are many) where you died, instead of scattering, and you're told where. It finds a free spot nearby (lava and water included, on cobblestone over lava), never beside another chest. If there's no room they drop as usual. On by default in single player and on servers (`death-chest`); a server that already has `death-chest=false` in `server.properties` keeps it until changed |
| `keepMachines=true` | Quarries and pumps (BuildCraft's quarry, pump and mining well, IndustrialCraft's pump and miner) keep their chunks loaded, so they work with nobody near. Server: `keep-machines-loaded`, on by default |
| `other-dimension-spawns=false` | Server only: the Nether's, Skylands' and Aether's spawn areas aren't loaded at startup or kept loaded with nobody there (Beta keeps about 289 chunks each forever). `true` is Beta's way |

## Pack Options: Timber, shift-click, mob volume

Options > **Pack Options...** (EE Balance). Saved in `.minecraft/config/eebalance.properties`.

| Button (setting) | What it does |
|---|---|
| **Timber** (`timber=true`) | Chop a tree's bottom log and the whole trunk comes down, and its leaves drop at once (saplings and apples as usual). Leaves of a tree beside it stay. On by default |
| **Timber: Always / Only sneaking** (`timberMode`) | Fell trees every time, or only while you sneak (standing, a log breaks as usual) |
| **Vanilla trees** (`timberVanillaTrees`) | Oak, birch and spruce, and It's Not Copper Tools' versions of them (it grows the Overworld's trees from its own logs, and adds its own kinds). On by default |
| **Modded trees...** (`timberModdedTrees`) | IC2's rubber trees, the Aether's skyroot and other mods' logs. **Off by default**: switch it on here. Then each kind on its own: IndustrialCraft rubber trees (`timberIc2Trees`), Aether trees (`timberAetherTrees`), other mods' trees (`timberOtherTrees`), all on, and Twilight Forest trees (`timberTwilightTrees`, **off**: its trees are Beta logs, so this switch covers every tree in that dimension and keeps its giants standing) |
| **Needs an axe** (`timberNeedsAxe`) | Only with an axe (chainsaws and modded axes count). The axe wears one point per log |
| **Shift-click chests** (`shiftClickChests`) | Shift-click works in every inventory screen: Iron Chests, backpacks, dispensers, Aether, BuildCraft, IndustrialCraft and Equivalent Exchange machines. From your inventory a stack goes into the block (a furnace's or machine's: what smelts into the top slot, fuel into the fuel slot); from the block back into your inventory |
| **Mob volume** (`mobVolume`) | 100%, 75%, 50%, 25% or off, for every sound a mob makes. Yours alone, on servers too |
| **Top of screen** (`hudTop`) | Version and score, Version only, Score only or Nothing: UniTweaks' "Minecraft Beta 1.7.3" in the corner and What Are You Scoring's score in the middle. Your screen only; scores are still kept (on a server, by the server) |
| **Large caverns** (`largeCaverns` / `large-caverns`) | Caves & Cliffs style vaulted underground caverns, stone pillars, wide connecting tunnels, and flooded underground lakes (aquifers) in newly generated Overworld chunks. On by default |

On a server, the server's settings decide Timber and shift-click (below); your **Always / Only sneaking** choice is
sent to the server and kept there for you (`/timber always` or `/timber sneak` does the same).

## Pack Mods: switch mods on and off, presets

Options, Pack Options, **Pack Mods...** lists the pack's mods with an On/Off switch each, and a preset at the top:

| Preset | On |
|---|---|
| All Mods (the default) | everything |
| Adventure | the dimensions and their mods (the Aether, Twilight Forest, Tropicraft, Mo' Creatures, Battle Towers...), world, food, storage and comfort mods; the machine mods off |
| Science | the machine mods (IndustrialCraft 2, BuildCraft, RedPower, Equivalent Exchange...), world, food, storage and comfort mods; the dimensions off |

Switching a mod from the preset shows Custom. A mod that needs another follows it (Logistics Pipes goes off with
BuildCraft; Aether Expansion brings the Aether back on). Changes apply the next time the game starts: the launcher's
pre-launch step renames the mods' files to `.disabled` and back, and doesn't download a mod that's switched off. The
choice is saved in `config/packmods.properties`.

A mod switched off takes its blocks and items out of a world you open, as removing it would. Libraries, Beta PT, EE
Balance, Always More Items and Better World Options are always on.

It's Not Copper Tools and Aether Expansion are single player only, like IndustrialCraft 2 (their code needs the
client). Joining a server with them on isn't tested yet: if a server turns you away, switch them off here.

On a server, `config/packmods.properties` next to the server chooses (edit `preset=`, `on=` and `off=`; the file lists
the mod ids), and `start.sh` applies it before the server starts. Players who join and have a mod on that the server has
off are told so; Pack Mods then offers **Match this server**.

## World amounts

Create New World > **World amounts...** sets, for the world you're about to make: **Ores**, **Other blocks** (dirt,
gravel and clay in the ground), **Structures** (dungeons, lakes), **Dungeon loot** and **Mobs** (how many may be
around at once), each None, 25% to 300%. It reaches the mods' world generation too: IC2's copper, tin and uranium, the
Aether's ores and dungeons, the Twilight Forest's hollow hills, wells, huts, stone circles and monoliths (trees,
flowers and clouds stay as the mods make them). Dungeon loot scales the chests of Beta's dungeons. The world keeps its
amounts in `saves/<world>/data/eebalance-worldgen.dat`, so chunks made later match; at 100% a seed makes the same
world as before. Worlds without the file get `worldgenOres`, `worldgenBlocks`, `worldgenStructures`, `worldgenLoot`
and `worldgenMobs` from `eebalance.properties` (1 = normal), a server `worldgen-ores` and so on.

## World types (Better World Options)

Create New World, **More World Options**: every Better World Options type works with the pack's mods and world
amounts (Default, Amplified, Alpha, Infdev, Indev, MCPE, Early Infdev, Skylands, Flat...).

- **Flat** (the Superflat switch off): Better World Options makes it bare, so the pack decorates it the way Beta
  decorates a world: Beta's and IndustrialCraft's ores, ponds with sand and clay on their shores, lava lakes and
  springs, dungeons (about as many as a Default world), trees, flowers, grass, mushrooms, pumpkins, sugar cane and
  cactus, IC2's rubber trees, and the other mods' world generation. It's all Plains, so trees are sparse.
- **Superflat** (Flat with the Superflat switch on): left as Better World Options makes it (it decorates it itself,
  mods included, with no caves).
- **Skylands**: the islands get Beta's ores and more of IndustrialCraft's (its small veins are tried where the
  islands' stone is), and more rubber trees, so there's resin.

Only chunks made after an update get these; ground you've already explored stays as it was.

## End game

Options > Pack Options > **End game...** (single player: in effect at once; a server: `server.properties`, then an
op types `/endgame reload`). Each is on its own:

| Option (single player / server) | What it does | Default |
|---|---|---|
| **Boss trophies** (`bossTrophies` / `boss-trophies`) | The Aether's bosses drop a trophy: bronze (the Slider), silver (the Valkyrie Queen), gold (the Sun Spirit). The quarry and Dark Matter need a bronze one, the nuclear reactor, reactor chamber and mass fabricator a silver one, the quantum suit and Dark Matter armour a gold one, in your inventory while you craft (one is used up) | Off |
| **Goals** (`goals`) | A guide through the pack in 32 steps, early game (a crafting table, iron, Sticky Resin, copper, diamonds), mid game (a generator, a macerator, circuits, a BatBox, bronze tools, BuildCraft engines and pipes, the Aether, a Philosopher's Stone, an MFE) and late game (a quarry, a reactor, UU-Matter, quantum armour, Dark Matter, each Aether boss). Reaching one tells you the next. When you join a world, goals you had already done (carried, in a chest or machine nearby, or implied by a later step) are ticked off quietly, with no reward. On a server everyone is told when someone reaches one (`goals-announce`); `/goals` and `/goals top` list them. **K** opens your goals (on a server it asks with `/goals`) | On |
| **Goal rewards** (`goalRewards` / `goal-rewards`) | Each goal also gives a few items (diamonds, circuits, UU-Matter...) | Off |
| **Twilight treasure** (`twilightTreasure` / `twilight-treasure`) | Hollow hills' chests get more and better loot by the hill's size (up to diamond blocks and Dark Matter) | On |
| **This world's amounts...** | The world amounts of the world you're in, for chunks made from now on; Preset: normal, plenty, scarce or hardcore (half the ores and loot, more mobs) | |
| Faction wars (server: `faction-wars`) | `/f war <faction>`: you and that faction can build and break in each other's land; `/f peace <faction>` ends your side | Off |


- **Iron Chests:** iron, gold and diamond chests (54, 81 and 108 slots), and upgrades that turn a chest into the next
  one without emptying it (and an obsidian upgrade that makes a chest blast-proof).
- **Tam's Backpacks:** a backpack, a chest backpack and a double chest backpack, worn in their own slot.
- **Nether Storage:** Nether chests and bags. Chests set to the same colours share one inventory, wherever they are.
- **Stacking:** food stacks to 8 (FoodStacks; eating one stew from a stack gives the bowl back into your
  inventory), signs to 16, and wooden and iron doors to 64 (EE Balance).
- **Sorting:** press **Z** to sort your inventory (or the open chest), or middle-click a chest's slots. It works with
  every chest, the iron chests and the backpacks, and leaves the backpack and accessory slots alone. Furnaces and
  machines aren't sorted, as each of their slots holds one kind of thing.
- **Modern inventory controls** (InventoryTweaks StationAPI), in every inventory screen:

  | Control | What it does |
  |---|---|
  | Shift-click a crafting result | Crafts everything the grid can make, into your inventory |
  | Ctrl-click a crafting result | Crafts one stack into your inventory |
  | Right-click a crafting result | Crafts one stack into your hand |
  | Left-click + drag a stack | Spreads it evenly over the slots you drag across |
  | Right-click + drag a stack | Puts one item in each slot you drag across |
  | Double-click an item | Gathers that item from the open screen into a full stack in your hand |
  | Shift + drag across slots | Moves each stack you pass to the other inventory |
  | Number key over an item | Moves it to that hotbar slot |
  | Shift-click armour | Puts it on |
  | Scroll over a slot | Moves items between your hand and the slot |
  | Ctrl + Q | Drops the whole stack |

  Each can be switched off in Mod Menu (InventoryTweaks' settings). The classic Inventory Tweaks above keeps sorting.

## Power converters

EE Balance adds two blocks for moving power between IndustrialCraft 2 and BuildCraft, at 2.5 EU to 1 MJ, up to 32
EU a tick (an LV line):

| Block | Recipe | What it does |
|---|---|---|
| EU to MJ Converter | iron, iron gear, iron / circuit, machine block, circuit / iron, iron gear, iron | Takes EU from an IC2 storage block next to it (BatBox, MFE, MFSU) and powers BuildCraft machines, or a wooden kinesis pipe, next to it |
| MJ to EU Converter | the same with golden gears | Takes MJ from engines or kinesis pipes and puts EU into the IC2 storage block next to it |

Nothing is made or lost in the converters; kinesis pipes lose a little on the way, as they do in BuildCraft.

## Recipes

![The Macerator's recipes in Always More Items](docs/images/recipes.jpg)

Always More Items (JEI for Beta) lists every item beside your inventory and starts in recipe mode: click an item
(or hover it and press R) for how to make it, right-click (or U) for what it's used in. Besides crafting and smelting from every mod,
it has pages for IndustrialCraft 2's Macerator, Extractor and Compressor and the Aether's Enchanter and Freezer (EE
Balance adds those), and BuildCraft's own (Assembly Table, Refinery, engine fuels). Clicking a machine's progress
arrow opens its recipes. Cheat mode (giving items) is ctrl-click on the gear button below the list; on a server it
needs op. Its settings: the gear button, or Mod Menu.

**Crafting from a recipe.** With your inventory, a crafting table or a machine open, each recipe in the viewer
has a **+** button next to it when you have the materials:

| Click | What happens |
|---|---|
| **+** | Moves one set of the ingredients into the grid or the machine's input slot |
| Shift + **+** | Moves as many sets as you have materials for |
| Ctrl + **+** (crafting recipes) | Moves them and crafts the result straight into your inventory |
| Ctrl + Shift + **+** | Crafts as many as you have materials for |

It works in your own 2x2 inventory grid (recipes up to 2x2; bigger ones say they need a crafting table), the
crafting table, BuildCraft's Autocrafting Table, the furnace, IndustrialCraft's Macerator, Extractor, Compressor,
Electric Furnace and Iron Furnace, and the Aether's Enchanter and Freezer. A grey **+** means something is missing:
hover it to see what's missing. On a server the moving is done by the server's Always More Items, which the
pack's server has.

The server needs it too (it's in `server/mods`): StationAPI checks that both sides know the same network packets,
so a client with it can't join a server without it. On a server the viewer shows the server's recipes, so the
single-player-only mods' crafting recipes aren't listed there.

## Equivalent Exchange difficulty

Options has an "Equivalent Exchange" button (single player), saved in `.minecraft/config/eebalance.properties`
as `difficulty=off|easy|normal|hard`. The default is Normal.

| Level | What changes |
|---|---|
| Off | Nothing from EE can be crafted (EE blocks already in a world stay) |
| Easy | EE as its author made it: 4 iron to 1 gold, 4 gold to 1 diamond |
| Normal | Every Philosopher's Stone exchange costs twice as much (half the output, or twice the materials) |
| Hard | As Normal, and exchanges only go down in value; no Gem of Eternal Density |

Its source is in `pack-mod/` (build with Gradle, Java 21). A server reads the same file from its `config/` folder,
for when EE runs on servers.

## Server

Optional server features (EE Balance, the pack's own small mod, which the server has): each is **off** until turned
on in `server.properties`, where its settings are written the first time the server starts. See `server/README.md`.

- **Anticheat** (`anticheat=true`): flags moving too fast, sending movement too often, hitting from too far or too
  often, reaching blocks out of range and breaking blocks too fast. Kick, then a temporary ban, and optionally a
  permanent ban.
- **Factions** (`factions=true`): claim land a chunk at a time; only your faction builds or uses things there, no
  friendly fire, safe zones, allies, faction homes. `/f help`.
- **Sleep vote** (`sleep-vote=true`, `sleep-vote-percent=75`): the night is skipped once 3 in 4 of the players in the world are in bed, instead of Beta's all-or-nothing rule. On by default.
- **Essentials-style commands** (`essentials=true`): `/sethome /home /spawn /setspawn /warp /tpa /tpaccept /back
  /msg /r /motd` and more.


`BetaPT-Modpack-Server.tar.gz` from [Releases](../../releases/latest) (or `server/` in this repo): a Babric server with StationAPI, The Aether,
BuildCraft, Logistics Pipes, Better World Options, Always More Items, Iron Chests, Tam's Backpacks, Nether Storage,
FoodStacks, Mo' Creatures, Apron, RedPower and InventoryTweaks. Java 21, then `./start.sh`. The first start downloads Mojang's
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

- **Path tracer, pipes:** BuildCraft's pipes and the Logistics Pipes are traced with their arms to what they join
  (another pipe, a chest, a machine). The arms follow a simpler rule than BuildCraft's own: a pipe beside any modded
  block reaches toward it, so two kinds of pipe that BuildCraft keeps apart (stone and cobblestone) look joined.
  BuildCraft's oil is black by design (its texture is); a column of it now traces as one column.
- BuildCraft is the StationAPI port (BuildCraft for Minecraft 1.2.5's features), not the classic 2.1.1: worlds made
  with an older version of this pack lose their classic BuildCraft blocks.
- BuildCraft engines and chutes are traced from the model boxes their renderer draws (with the engine's moving
  piston); the chute's tapered middle is approximated by three steps.
- Twilight Forest areas generated with an older version of the pack stay empty; new areas generate normally.
- The Twilight Forest is the heaviest place for the path tracer: its canopies are almost all leaves. The pack gives
  it its own path tracer settings, Render scale 65% with Leaves: Fancy (top button of the Path Tracer menu, while
  you're there); everywhere else starts at 75%. If it's still slow, Leaves: Fast helps most there.
- If the game closes by itself, the reason is in `.minecraft/crash-reports` (and `logs/latest.log`): Beta only
  printed it to a console nobody keeps. Please attach that file to an Issue.
- Developed on an AMD RX 7900 XT and also played on NVIDIA (Windows). Intel cards should work but haven't been
  tried; please report how it runs in the Issues.
- EE Balance also carries the pack's fixes, so keep it installed on clients and servers: BuildCraft crashed when
  creating a new world (its oil generator wasn't made yet), and IndustrialCraft 2's blocks dropped items that don't
  exist and 51 of its recipes (most machines, Refined Iron, rubber wood planks) could never be made, because the mod
  still used its blocks' numbers where StationAPI had given their items different ones. It also gives BuildCraft's
  land marker the model and texture it names when powered by redstone, which BuildCraft leaves out (it showed as the
  missing-texture block).

- The client-only mods (Block Helper, Inventory Tweaks, Apple Slices, BetterF3, Mod Menu and the path tracer) aren't
  on the server. Iron Chests is on the server as a patched copy: the original crashes a dedicated server at start.

## Credits

Every mod is the work of its authors and keeps its own licence: see [CREDITS.md](CREDITS.md). This repo's own
files (scripts, setup) are MIT. Not affiliated with Mojang or Microsoft.

**Optional Alpha 1.1.2_01 look:** build the texture pack with `build-alpha-pack.bat` from the BetaPT mod's repository (`scripts/alpha-pack`), then pick it under Mods and Texture Packs. See that README.

**Diamond pipes** now keep a filtered item on the side it is filtered for (the port also sent it out every unfiltered side). **Sort buttons** (Inventory Tweaks) can be moved: right-click and drag one, shift + right-click puts them back; the spot is saved per screen in `config/betapt-sort-buttons.properties`.

**Chunk Loader** (gold ingots in the corners, obsidian on the sides, a diamond in the middle): keeps the 3 x 3 chunks around it loaded and ticking with nobody nearby, so machines, furnaces, crops and saplings keep going. A server never drops those chunks, and they are loaded again when the world opens (the list is in the world's `data/eebalance-chunkloaders.dat`).

**Solar panels** (with IndustrialCraft 2): Advanced (8 EU/t by day, 1 at night), Hybrid (64 / 8) and Ultimate (512 / 64), after Advanced Solar Panels. They need open sky, and make the night rate in rain. Put the panel on (or beside) a BatBox, MFE or MFSU: it charges that block, which feeds IC2's cables. Recipes: Advanced = 3 reinforced glass, 2 advanced alloy, an IC2 Solar Panel, 2 advanced circuits and a machine casing; Hybrid = 3 lapis blocks, 2 advanced circuits, an Advanced panel, 2 advanced alloy and a lapotron crystal; Ultimate = 4 Hybrid panels, 4 UU-matter and a lapotron crystal.

**Music player** (J, changeable in Controls): every song in the game (Beta's, the Aether's and six calm CC0 tracks the pack adds, credits in CREDITS.md). Click one to play it; Pause / Resume, Skip, Stop, and Back to back (the next song starts as one ends) or Usual gaps (the game's 10 to 20 minutes).
