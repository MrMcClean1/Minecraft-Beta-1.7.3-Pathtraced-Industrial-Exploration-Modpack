# Pushes both Beta PT repos and updates GitHub (repo descriptions and the known-issues list) with the GitHub CLI.
# Needs git and gh (https://cli.github.com). First time only: run "gh auth login" and sign in.
# Safe to run again: it skips comments it already posted and issues already closed.
param([string]$Root = "C:\MinecraftBetaRaytracing")
$ErrorActionPreference = "Stop"
$Owner  = "MrMcClean1"
$Pack   = "$Owner/Minecraft-Beta-1.7.3-Pathtraced-Industrial-Exploration-Modpack"
$Mod    = "$Owner/Minecraft-Beta-1.7.3-Pathtracing-Mod"
$Marker = "<!-- issues-round-1 -->"

foreach ($tool in "git", "gh") {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) { throw "$tool is not installed (gh: winget install GitHub.cli)" }
}
$ErrorActionPreference = "Continue"
gh auth status 2>&1 | Out-Null
$ErrorActionPreference = "Stop"
if ($LASTEXITCODE -ne 0) { Write-Host "Sign in to GitHub first:"; gh auth login; if ($LASTEXITCODE -ne 0) { throw "gh auth login failed" } }

# 1. Push both repos
foreach ($dir in "betapt", "modpack-repo") {
    $path = Join-Path $Root $dir
    Write-Host "`n== Pushing $dir"
    Get-ChildItem "$path\.git" -Filter *.lock -Recurse -ErrorAction SilentlyContinue | Remove-Item -Force
    git -C $path push origin main
    if ($LASTEXITCODE -ne 0) { throw "git push failed in $path" }
    $tag = git -C $path describe --tags --abbrev=0   # the newest release tag, which publish-github.bat needs (older tags already on GitHub are left alone)
    git -C $path push -f origin $tag
    if ($LASTEXITCODE -ne 0) { throw "git push --tags failed in $path" }
}

# 2. Repo descriptions
Write-Host "`n== Repo descriptions"
gh repo edit $Pack --description "Minecraft Beta 1.7.3 modpack with real-time path tracing (Vulkan ray tracing or OpenGL): IndustrialCraft 2, BuildCraft, RedPower, Equivalent Exchange, the Aether, Twilight Forest and Tekkit-style mods. Instance for Prism Launcher and MultiMC, plus a server."
gh repo edit $Mod --description "Real-time path tracing for Minecraft Beta 1.7.3 (Babric): Vulkan hardware ray tracing on RT cards, an OpenGL 4.3 tracer everywhere else, FSR upscaling, presets from Beta to Realistic, and support for StationAPI and classic ModLoader mods."

# 3. Issues
function Update-Issue([int]$n, [string]$body, [bool]$close, [string]$title = "") {
    $info = gh issue view $n -R $Pack --json state,comments | ConvertFrom-Json
    if ($title) { gh issue edit $n -R $Pack --title $title | Out-Null }
    if (-not ($info.comments | Where-Object { $_.body -like "*$Marker*" })) {
        $file = [System.IO.Path]::GetTempFileName()
        [System.IO.File]::WriteAllText($file, "$body`n`n$Marker", (New-Object System.Text.UTF8Encoding $false))
        gh issue comment $n -R $Pack --body-file $file | Out-Null
        Remove-Item $file
    }
    if ($close -and $info.state -eq "OPEN") { gh issue close $n -R $Pack | Out-Null }
    Write-Host "#$n done"
}
Write-Host "`n== Issues"

Update-Issue 4 @"
Fixed. The second chest was the Twilight Forest's supply chest (the mod puts one near every new world's spawn). The pack's bonus items now go into that chest, so a new world has one chest. Checked by the pack test part ``extras``.
"@ $true

Update-Issue 5 @"
Fixed. Block Helper's ``fixernotify`` setting doesn't stop the FontFixer line, so EE Balance now carries a marker class that tells Block Helper the fixer is present, and turns the "new version" check message off at the title screen (the pack pins its mod versions). The pack test ``options`` part checks that neither line shows in chat.
"@ $true

Update-Issue 6 @"
Found the cause: these blocks weren't paler, they were missing. BuildCraft keeps its render pass in a static field, and when the path tracer captured pipes after a see-through pass they drew nothing, so every BuildCraft and Logistics Pipes pipe was absent from the traced view. Captures now run in the first pass and pipes show their centre piece in the tracer.

Still open: the arms that connect a pipe to its neighbours aren't traced yet. Retitled to match.
"@ $false "Known issue: pipe arms aren't drawn in the path traced view"

Update-Issue 7 @"
Fixed. Apron gave MineFactory's animations a placeholder texture number that landed on the grass top; EE Balance now maps it to the real sprite and adds the animations back on top of the still pictures. The conveyor's own renderer used Beta's 16 x 16 texture grid; its texture coordinates are now moved to its sprite while it draws. Pack test part ``minefactory`` (moving belt, grass tops unchanged).
"@ $true

Update-Issue 9 @"
Fixed. Besides R, Rei's Minimap also shared M (IndustrialCraft's Laser Mode) and Z. New defaults: EE Release Charge = N, IC2 Laser Mode = L, minimap zoom = Y. The pack test ``options`` part checks that no two controls share a key. Existing installs keep their own options.txt; new installs get the new keys.
"@ $true

Update-Issue 10 @"
Still untested on a real GPU. The MultiMC instance **Beta PT Vulkan Check** runs the pack test and then the path tracer's full test (Beta, OpenGL and Vulkan) by itself; see WORK-IN-PROGRESS.md, "Checking this update on a real GPU (Vulkan)". NVIDIA and Intel cards are still untried. Keeping this open until those reports are in.
"@ $false

Update-Issue 11 @"
Tested with two clients on the pack's server, and it found a crash: two players closed each other's game the moment they met (the Aether's accessory slots went to an equipment handler that only knows slots 0 to 4). Fixed in EE Balance. Also, a delayed teleport (/tpaccept, /home) no longer cancels while you're only falling or bobbing in water.

Two-player test, all pass: /tpahere, a stranger can't break blocks on faction land, a member can, no friendly fire, a stranger can hurt you.
"@ $true

Update-Issue 12 @"
Tested (pack test part ``tekkit``): the crossbow, blowgun and musket fire, reload while held and fire again; dynamite is lit, thrown and its fuse runs out. Note: reload state belongs to the item type, so two crossbows reload as one (the mod's own design). Knockback wasn't measured separately.
"@ $true

Update-Issue 13 @"
Partly tested: the downloader fetched all 15 classic mods into an empty mods folder on Linux. A first launch on a clean Windows PC is still worth a try, so this stays open.
"@ $false

Write-Host "`nAll done. Still open on purpose: #6 (pipe arms), #8 (publish a release), #10 (Vulkan check), #13 (clean Windows PC), #14 (known limits)."
