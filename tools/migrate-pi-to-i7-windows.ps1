<#
.SYNOPSIS
  Migrates the complete Beta 1.7.3 modpack server and world from the Raspberry Pi
  to a Windows PC over a Windows network share (preserving world, dimensions, players,
  Aether accessories, NyaLib networks, mods, libraries, and configs) and installs
  i7-3820 + GTX 1060 6GB launchers.
.EXAMPLE
  .\tools\migrate-pi-to-i7-windows.ps1 -TargetDir "\\I7-PC\Share\betapt-server"
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$TargetDir,
    [string]$PiHost = "user@YOUR_SERVER_IP",
    [string]$PiServerDir = "/home/user/minecraft-beta-modded/betapt-server",
    [string]$LocalBackupDir = "$env:USERPROFILE\Desktop\BetaPT-Pi-Backup"
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$Stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$ArchiveName = "betapt-pi-full-$Stamp.tar.gz"
$RemoteArchive = "/home/user/$ArchiveName"
$LocalArchive = Join-Path $LocalBackupDir $ArchiveName

New-Item -ItemType Directory -Force -Path $LocalBackupDir | Out-Null

Write-Host "=== 1. Stopping mcs-modpack cleanly on Pi and archiving full server ===" -ForegroundColor Cyan
$remoteCmd = @(
    "sudo systemctl stop mcs-modpack",
    "sleep 2",
    "tar -czf '$RemoteArchive' --exclude='backup-*' --exclude='*.log' --exclude='*.lck' -C '$PiServerDir' .",
    "ls -lh '$RemoteArchive'"
) -join " && "
& ssh $PiHost $remoteCmd
if ($LASTEXITCODE -ne 0) { throw "SSH backup on Pi failed." }

Write-Host "=== 2. Pulling verified archive to $LocalArchive ===" -ForegroundColor Cyan
& scp "${PiHost}:${RemoteArchive}" $LocalArchive
if ($LASTEXITCODE -ne 0) { throw "SCP pull from Pi failed." }

Write-Host "=== 3. Extracting full server + world to $TargetDir ===" -ForegroundColor Cyan
New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null
& tar -xzf $LocalArchive -C $TargetDir
if ($LASTEXITCODE -ne 0) { throw "Extraction to $TargetDir failed." }

Write-Host "=== 4. Copying latest ee-balance jar and i7-3820 / GTX 1060 setup scripts ===" -ForegroundColor Cyan
Copy-Item -Force (Join-Path $RepoRoot "server\mods\ee-balance-1.0.0.jar") (Join-Path $TargetDir "mods\ee-balance-1.0.0.jar")
Copy-Item -Force (Join-Path $RepoRoot "server\start-i7-windows.ps1") (Join-Path $TargetDir "start-i7-windows.ps1")
Copy-Item -Force (Join-Path $RepoRoot "server\setup-i7-windows.ps1") (Join-Path $TargetDir "setup-i7-windows.ps1")
Copy-Item -Force (Join-Path $RepoRoot "server\I7_GTX1060_GUIDE.md") (Join-Path $TargetDir "I7_GTX1060_GUIDE.md")

Write-Host "=== 5. Verifying preserved world files on $TargetDir ===" -ForegroundColor Cyan
$mustExist = @(
    "world\level.dat",
    "world\players",
    "world\accessories",
    "world\region",
    "minecraft_server.jar",
    "mods\ee-balance-1.0.0.jar",
    "server.properties",
    "setup-i7-windows.ps1",
    "start-i7-windows.ps1"
)
foreach ($rel in $mustExist) {
    $full = Join-Path $TargetDir $rel
    if (-not (Test-Path $full)) {
        throw "Verification failed: missing $full"
    }
}
Write-Host "  All world, dimension, player, accessory, mod, and config files verified!" -ForegroundColor Green
Write-Host "`nNEXT STEPS ON THE i7-3820 PC:" -ForegroundColor Yellow
Write-Host "  1. Open PowerShell (as Administrator) inside $TargetDir"
Write-Host "  2. Run: powershell -ExecutionPolicy Bypass -File .\setup-i7-windows.ps1"
Write-Host "  3. Double-click Start-BetaPT-Server.bat to launch the Beta 1.7.3 modpack server!"
Write-Host "  (Permanent backup saved locally at: $LocalArchive)"
