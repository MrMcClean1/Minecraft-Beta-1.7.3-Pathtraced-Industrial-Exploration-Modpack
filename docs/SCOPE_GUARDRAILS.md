# Project Scope Guardrails and Ecosystem Roadmap

This document defines hard engineering boundaries across the 5-repo Minecraft Path Tracing + AI Bots ecosystem (`classicpt`, `alphapt`, `betapt`, `modpack-repo`, `tekkitsmp-pt`) so quality, maintainability, and shipping velocity stay high without horizontal sprawl.

## 1. Current Ecosystem Inventory (5 Active Repos)

| Era / Chapter | Minecraft Version | Repo | Path Tracer | AI Bots | Status |
|---|---|---|---|---|---|
| Ch 1-2: Classic / Indev | `c0.30` / `in-20100223` | `classicpt` | Custom Vulkan RT | ClassicBots | Complete / Maintenance |
| Ch 3: Alpha | `a1.1.2_01` | `alphapt` | Custom Vulkan RT | ClassicBots | Complete / Maintenance |
| Ch 4: Beta | `b1.7.3` | `betapt` + `modpack-repo` | Custom Vulkan RT | ClassicBots (`ee-balance`) | Active Flagship (SP + Full SMP) |
| Ch 5: Tekkit SMP | `1.12.2` | `tekkitsmp-pt` | Custom Vulkan RT | TekkitBots (`tekkit-qwen:4b` / `minecraft-qwen:4b`) | Complete / Maintenance |

Obsolete worktree `Tekkit-AI-Companions` (`feature/companion-senses`, fully merged into `tekkitsmp-pt` `main`) has been removed so every repo stays single-worktree and clean.

## 2. Hard Scope Guardrails (Preventing Scope Creep)

1. **Freeze custom Vulkan RT engine count at 4.**
   - Classic, Alpha, Beta 1.7.3, and 1.12.2 genuinely needed custom Vulkan path tracers because no modern shader pipeline (Iris/Sodium) exists for those legacy renderers.
   - **Rule:** Never build a 5th custom Vulkan RT engine for any modern Minecraft version (`1.16+` / `1.20+` / `1.21+`). Modern versions already have Iris + Sodium + native voxel/path-traced shaderpacks (Rethinking Voxels, IterationRP, SEUS PTGI, KappaPT) plus Distant Horizons.
2. **No new "in-between" historical chapters.**
   - The 5-chapter *Through the Ages* spine (Classic -> Indev -> Alpha -> Beta 1.7.3 -> Tekkit 1.12.2) already hits every major architectural inflection point in classic Minecraft history.
   - Skip intermediate versions (`b1.8`, `1.2.5`, `1.4.7`, `1.6.4`, `1.7.10`, `1.8.9`) unless a specific standalone modpack is explicitly requested as a separate project.
3. **One canonical source for shared bot fixes.**
   - Any critical bot bug fix (such as `Brain.java` `subGoal` total-vs-shortfall ping-pong or quiet-mode log throttling) must be verified with a PBT property in `tools/pbt_suite.py` and tracked for backporting only when touching `classicpt` or `alphapt`, rather than diverging silently across repos.
4. **Reproducible builds over hand-patched binaries.**
   - Every server-side binary transform must be reproducible via a single scripted command (e.g., `server/build-classic-smp.ps1` for all 15 Beta 1.7.3 classic SMP zips and patched Apron).
5. **Strict ship/release gate.**
   - Before declaring any milestone done: `tools/repo_lint.py` (0 violations), `tools/pbt_suite.py` (100% pass), `tools/verify_invariants.py` (no regressions), live server verification (`Listening25565=True`, 0 uncaught errors), and explicit user approval before `git push`.

## 3. Recommended Modern Minecraft Target (If Adding Chapter 6: Modern Era)

If we ever expand beyond Tekkit 1.12.2 into a modern Minecraft pack with real-time path tracing + local AI bots:

- **Winner: Minecraft `1.21.1` (NeoForge or Fabric)**
  - **Why `1.21.1` beats `1.21.4` / `1.21.5+`:** `1.21.1` is the established long-term modding standard (analogous to `1.12.2` and `1.20.1`). Create, Distant Horizons, Sodium, Iris, and major tech/exploration packs (ATM10 ecosystem) have mature, stable releases on `1.21.1`, whereas `1.21.4` and `1.21.5+` introduced rendering/mapping churn that fragments content mod availability.
  - **Path Tracing Stack (zero custom C++/Vulkan code needed):**
    - **Sodium + Iris Shaders** (native on both Fabric and NeoForge `1.21.1`) + **Distant Horizons** (LOD terrain).
    - Shaderpacks: **Rethinking Voxels** (voxelized GI + colored block light, Iris-native, DH-compatible) or **IterationRP** (PBR + ray-traced reflections/GI), paired with a LabPBR resource pack.
  - **AI Companion Stack:**
    - Reuse our existing local Ollama `minecraft-qwen:4b` backend (OpenAI-compatible `/v1/chat/completions`) via a lightweight `1.21.1` Fabric/NeoForge bridge (or integrate with existing `1.21.1` frameworks such as Player2 AI NPC / Baritone pathfinding) instead of rewriting pathfinding from scratch.
  - **Loader Choice:**
    - Pick **NeoForge `1.21.1`** for a heavy tech/Create/automation modpack (closest spiritual successor to Tekkit).
    - Pick **Fabric `1.21.1`** for a lightweight Vanilla+ + maximum-FPS Iris/Sodium/Distant Horizons showcase pack.
