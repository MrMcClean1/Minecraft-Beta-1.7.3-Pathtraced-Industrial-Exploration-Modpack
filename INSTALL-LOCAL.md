# Getting this onto your PC

You need [Git](https://git-scm.com/download/win), [Prism Launcher](https://prismlauncher.org/) and Java 21
(Prism can fetch it). Nothing here needs coding.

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
