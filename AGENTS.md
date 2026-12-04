# AGENTS.md (Beta 1.7.3 Modpack & Through the Ages)

## Irreducible Rules (Not Mechanically Enforced)
- Never `git push` without explicit owner approval; give exact push commands instead.
- Ask before downloading external files (name, source, size).
- Game tests run muted in background without stealing focus/mouse; kill only own test PIDs, never all `javaw`.
- Work on copies of user saves, never originals.
- Preserve cross-era `.properties` compatibility: Java writes integer `<era>.done=N`, Python writes boolean `<era>.done=true|false` in `~/.minecraft-through-the-ages/`.
- Validate all archive/extract/pack-spec paths (both sources and destinations) against Zip Slip and path traversal; keep state updates atomic on error.

## Build & Executable Checks
- `pack-mod` (EE Balance): `JAVA_HOME=JDK 21` (`C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot`), `..\betapt\gradlew.bat -p pack-mod build --no-daemon`; copy `ee-balance-1.2.0.jar` to both `server/mods/ee-balance-1.0.0.jar` and `client/instance/.minecraft/mods/ee-balance-1.0.0.jar`.
- Automated checks (enforce style, leaks, parity, invariants, and regressions):
  - `python tools/repo_lint.py`
  - `python through-the-ages/test_tta.py`
  - `python tools/pbt_suite.py`
  - `python tools/verify_invariants.py`
