# Getting this onto your PC

You need [Git](https://git-scm.com/download/win), [Prism Launcher](https://prismlauncher.org/) and Java 21
(Prism can fetch it). Nothing here needs coding.

## Quick: pull everything

**Easiest (Windows):** double-click `tools\get-betapt.bat`. It downloads both repos the first time and updates them
every time after, on the branch with the newest work (`claude/practical-curie-epgb7h`).

**If you already have the repos cloned somewhere** (any OS), run this in each of the two folders, the modpack and
the path tracer:

```
git fetch origin
git checkout claude/practical-curie-epgb7h
git pull --ff-only origin claude/practical-curie-epgb7h
```

Fresh clone instead:

```
git clone -b claude/practical-curie-epgb7h https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtraced-Industrial-Exploration-Modpack.git modpack-repo
git clone -b claude/practical-curie-epgb7h https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtracing-Mod.git betapt
```

If `git pull` says you have local changes, `git stash` first (your changes are kept; `git stash pop` brings them
back). Once the pull requests are merged, use `main` instead of the branch name. The jars in `client/` and `server/`
are already built: you don't need to build anything to play.

## Step by step

1. **Get the files.** Save `tools\get-betapt.bat` and `tools\get-betapt.ps1` somewhere (or download them from the
   repo's page on GitHub), put both in the same folder, double-click the `.bat`. It clones both repos into
   `C:\MinecraftBetaRaytracing\modpack-repo` and `...\betapt`.
2. **Update later.** Double-click `get-betapt.bat` again: it pulls what's new. If you changed files yourself it
   stops and tells you, so nothing of yours is lost. `get-betapt.bat main` gets the released state instead of the
   newest work.
3. **Install the pack.** In `modpack-repo\tools` double-click `install-betapt.bat`. It makes
   `BetaPT-Modpack-local.zip` next to the repo. In Prism: **Add Instance > Import**, choose that zip, **Launch**.
   The first launch downloads the classic mods (a minute or two).
4. **Your worlds** live in the instance's `.minecraft\saves`. Copy them to a new instance when you update.
5. **Server:** copy `server\` to the machine and run `start.sh` (Java 21). Details in `server\README.md`.

If something won't run, tell Claude what the window says.
