# AGENTS.md (Beta 1.7.3 Modpack, Raspberry Pi Server & Through the Ages)

## Irreducible Rules (Not Mechanically Enforced)
- Never `git push` without explicit owner approval; give exact push commands instead.
- Ask before downloading external files (name, source, size).
- Game/server tests run muted in background without stealing focus/mouse; kill only own test PIDs, never all `javaw`.
- Work on copies of user saves, never originals; Pi SSH (`claude_pi_readonly`) is read-only, so give deploy commands for Pi updates.
- Preserve cross-era `.properties` compatibility: Java writes integer `<era>.done=N`, Python writes boolean `<era>.done=true|false` in `~/.minecraft-through-the-ages/`.
- Validate all archive/extract/pack-spec paths (both sources and destinations) against Zip Slip and path traversal; keep state updates atomic on error.

## Build & Executable Checks
- `pack-mod` (EE Balance): `JAVA_HOME` = JDK 21, `..\betapt\gradlew.bat -p pack-mod build --no-daemon`; copy `ee-balance-1.2.0.jar` to `server/mods/ee-balance-1.0.0.jar`, `client/instance/.minecraft/mods/ee-balance-1.0.0.jar`, and MultiMC `BetaPT-Modpack` (after confirming no `javaw` is running).
- Pi server defaults (`server/server.properties`): `view-distance=7`, `lighting-budget-ms=15`, `entity-activation-range=32`, `nct-leaf-drops=false`, `timber-tropicraft-trees=true`; use `server/start-i7-linux.sh` (`view-distance=10`, 4-6 GB) on the i7-3820 server.
- Automated checks (enforce style, leaks, mixin parity, defensive-copy/EAR guards, invariants, and regressions):
  - `python tools/repo_lint.py`
  - `python through-the-ages/test_tta.py`
  - `python tools/pbt_suite.py`
  - `python tools/verify_invariants.py`
