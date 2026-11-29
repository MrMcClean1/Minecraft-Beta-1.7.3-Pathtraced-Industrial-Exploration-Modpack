# Resets the Pi's Beta modpack world, keeping player progress, turning Mo' Creatures mobs off and setting Easy.
#   & C:\MinecraftBetaRaytracing\modpack-repo\tools\reset-pi-world.ps1
# Leave the game first. The old world is moved into a backup folder on the Pi (never deleted); if the server doesn't
# start afterwards, everything is put back. Asks for the Pi's password twice (copy, then run) and sudo's.
# What it does in detail: reset_world.py (this folder).
param(
    [string]$Pi = "user@YOUR_SERVER_IP",
    [string]$Dir = "/home/user/minecraft-beta-modded/betapt-server",
    [string]$Service = "mcs-modpack"
)
$ErrorActionPreference = "Stop"
$repo = Split-Path $PSScriptRoot -Parent
$jar = Join-Path $repo "server\mods\ee-balance-1.0.0.jar"
$moc = Join-Path $repo "tools\MocreaturesCFG.yml"
foreach ($f in $jar, $moc, (Join-Path $PSScriptRoot "reset_world.py")) { if (-not (Test-Path $f)) { throw "Missing $f" } }

$stage = Join-Path $env:TEMP "pi-reset"
Remove-Item -Recurse -Force $stage -ErrorAction SilentlyContinue
New-Item -ItemType Directory "$stage\mods" | Out-Null
Get-ChildItem (Join-Path $repo "server\mods") -Filter *.jar | Where-Object Name -notlike "ee-balance*" | Copy-Item -Destination "$stage\mods"
Copy-Item $jar "$stage\mods\ee-balance-1.2.0.jar"
Copy-Item $moc "$stage\MocreaturesCFG.yml"
Copy-Item (Join-Path $PSScriptRoot "reset_world.py") $stage
$tar = Join-Path $env:TEMP "pi-reset.tar"
tar -cf $tar -C $stage .
if ($LASTEXITCODE -ne 0) { throw "tar failed" }

Write-Host "Copying to $Pi (password 1 of 2)"
scp $tar "${Pi}:/tmp/pi-reset.tar"
if ($LASTEXITCODE -ne 0) { throw "Copying failed. Nothing changed on the Pi." }
Write-Host "Running on the Pi (password 2 of 2, then sudo's). Making the new world can take several minutes."
ssh -t $Pi "rm -rf /tmp/pi-reset && mkdir -p /tmp/pi-reset && tar -xf /tmp/pi-reset.tar -C /tmp/pi-reset && rm /tmp/pi-reset.tar && python3 /tmp/pi-reset/reset_world.py --dir '$Dir' --service '$Service' --upload /tmp/pi-reset 2>&1 | tee ~/reset-world-report.txt"
Remove-Item -Recurse -Force $stage, $tar -ErrorAction SilentlyContinue
Write-Host "The report is also on the Pi in ~/reset-world-report.txt"
