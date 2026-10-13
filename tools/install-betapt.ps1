# Zips the modpack's client (client\instance) into BetaPT-Modpack-local.zip next to this repo, ready for
# Prism Launcher: Add Instance > Import > the zip. The classic mods (IndustrialCraft 2, RedPower, Equivalent
# Exchange, Twilight Forest and the Tekkit ones) are not in the repo: the pack's downloader gets them on the
# first launch, so you need an internet connection then.
$repo = Split-Path -Parent $PSScriptRoot
$inst = Join-Path $repo 'client\instance'
$out = Join-Path (Split-Path -Parent $repo) 'BetaPT-Modpack-local.zip'
if (-not (Test-Path (Join-Path $inst 'instance.cfg'))) { Write-Host "No client\instance in $repo (run get-betapt.bat first)." -ForegroundColor Red; exit 1 }
if (Test-Path $out) { Remove-Item $out }
Compress-Archive -Path (Join-Path $inst '*') -DestinationPath $out
Write-Host "Made $out" -ForegroundColor Green
Write-Host 'In Prism Launcher: Add Instance, Import, choose that zip, then Launch (Java 21).'
Write-Host 'To run the server instead: copy the server folder to a machine with Java 21 and run start.sh (see server\README.md).'
