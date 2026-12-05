<#
.SYNOPSIS
  One-time setup script to run ON the i7-3820 + GTX 1060 6GB + 16 GB DDR3 Windows PC.
  - Verifies Java 21 (Temurin)
  - Opens Windows Firewall ports 35002 (Beta 1.7.3 server) and 11434 (Ollama LAN)
  - Optimizes Ollama env vars for GTX 1060 6GB VRAM and pulls qwen3.5:4b
  - Wires server config/classicbots.properties to local Ollama (127.0.0.1:11434)
  - Creates a Start-BetaPT-Server.bat launcher next to the server
#>
param(
    [string]$ModelName = "qwen3.5:4b",
    [int]$ServerPort = 35002,
    [switch]$SkipOllama
)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

Write-Host "=== 1. Checking Java 21 ===" -ForegroundColor Cyan
$jdk21 = Get-ChildItem "C:\Program Files\Eclipse Adoptium\jdk-21*","C:\Program Files\Java\jdk-21*" -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
if ($jdk21) {
    Write-Host "  Found JDK 21 at $($jdk21.FullName)"
} else {
    $ver = (& java -version 2>&1 | Select-Object -First 1) -join ""
    Write-Host "  Active java: $ver"
    if ($ver -notmatch '"21\.') {
        Write-Warning "Java 21 is recommended (Aether AccessoryAPI requires Java 21). Install with: winget install EclipseAdoptium.Temurin.21.JDK"
    }
}

Write-Host "=== 2. Tuning server.properties for i7-3820 + 16 GB DDR3 ===" -ForegroundColor Cyan
$propsPath = Join-Path $PSScriptRoot "server.properties"
if (Test-Path $propsPath) {
    $lines = Get-Content $propsPath
    $overrides = @{
        "view-distance"           = "10"
        "lighting-budget-ms"      = "20"
        "entity-activation-range" = "48"
        "max-players"             = "12"
        "nct-leaf-drops"          = "false"
        "timber-tropicraft-trees" = "true"
        "server-port"             = "$ServerPort"
    }
    $seen = @{}
    $out = foreach ($line in $lines) {
        if ($line -match '^([A-Za-z0-9_.-]+)=(.*)$') {
            $k = $Matches[1]
            if ($overrides.ContainsKey($k)) {
                $seen[$k] = $true
                "$k=$($overrides[$k])"
                continue
            }
        }
        $line
    }
    foreach ($k in $overrides.Keys) {
        if (-not $seen.ContainsKey($k)) { $out += "$k=$($overrides[$k])" }
    }
    Set-Content -Path $propsPath -Value $out -Encoding UTF8
    Write-Host "  Updated server.properties (view-distance=10, lighting-budget-ms=20, entity-activation-range=48, port=$ServerPort)"
}

Write-Host "=== 3. Configuring classicbots.properties for local GTX 1060 Ollama ===" -ForegroundColor Cyan
$cfgDir = Join-Path $PSScriptRoot "config"
New-Item -ItemType Directory -Force -Path $cfgDir | Out-Null
$botCfg = Join-Path $cfgDir "classicbots.properties"
$botOverrides = @{
    "model.enabled"   = "true"
    "model.url"       = "http://127.0.0.1:11434"
    "model.name"      = $ModelName
    "model.api"       = "ollama"
    "model.timeoutMs" = "20000"
    "model.perMinute" = "24"
}
$bLines = if (Test-Path $botCfg) { Get-Content $botCfg } else { @() }
$bSeen = @{}
$bOut = foreach ($line in $bLines) {
    if ($line -match '^([A-Za-z0-9_.-]+)=(.*)$') {
        $k = $Matches[1]
        if ($botOverrides.ContainsKey($k)) {
            $bSeen[$k] = $true
            "$k=$($botOverrides[$k])"
            continue
        }
    }
    $line
}
foreach ($k in $botOverrides.Keys) {
    if (-not $bSeen.ContainsKey($k)) { $bOut += "$k=$($botOverrides[$k])" }
}
Set-Content -Path $botCfg -Value $bOut -Encoding UTF8
Write-Host "  Configured config\classicbots.properties -> http://127.0.0.1:11434 ($ModelName)"

if (-not $SkipOllama) {
    Write-Host "=== 4. Configuring Ollama for GTX 1060 6GB VRAM (LAN enabled) ===" -ForegroundColor Cyan
    # Q8_0 KV cache + Flash Attention keeps qwen3.5:4b (~3.0 GB) + 2 parallel bot threads cleanly inside 6 GB VRAM
    $envVars = @{
        "OLLAMA_HOST"              = "0.0.0.0:11434"
        "OLLAMA_FLASH_ATTENTION"   = "1"
        "OLLAMA_KV_CACHE_TYPE"     = "q8_0"
        "OLLAMA_KEEP_ALIVE"        = "30m"
        "OLLAMA_NUM_PARALLEL"      = "2"
        "OLLAMA_MAX_LOADED_MODELS" = "1"
    }
    foreach ($kv in $envVars.GetEnumerator()) {
        [Environment]::SetEnvironmentVariable($kv.Key, $kv.Value, "User")
        Set-Item -Path "Env:$($kv.Key)" -Value $kv.Value
    }
    if (Get-Command ollama -ErrorAction SilentlyContinue) {
        Write-Host "  Restarting Ollama with GTX 1060 6GB tuning and pulling $ModelName..."
        Get-Process ollama* -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
        Start-Sleep -Seconds 2
        Start-Process -FilePath "ollama" -ArgumentList "serve" -WindowStyle Hidden
        Start-Sleep -Seconds 3
        & ollama pull $ModelName
    } else {
        Write-Warning "Ollama not found yet. Install it with: winget install Ollama.Ollama  (then re-run this script)."
    }
}

Write-Host "=== 5. Windows Firewall rules (run as Admin if skipped) ===" -ForegroundColor Cyan
try {
    New-NetFirewallRule -DisplayName "BetaPT Modpack Server ($ServerPort)" -Direction Inbound -Protocol TCP -LocalPort $ServerPort -Action Allow -ErrorAction Stop | Out-Null
    New-NetFirewallRule -DisplayName "Ollama LAN AI Bots (11434)" -Direction Inbound -Protocol TCP -LocalPort 11434 -Action Allow -ErrorAction Stop | Out-Null
    Write-Host "  Firewall ports $ServerPort and 11434 opened."
} catch {
    Write-Warning "Run PowerShell as Administrator once to open ports $ServerPort and 11434 automatically, or allow Java & Ollama when Windows Firewall prompts."
}

Write-Host "=== 6. Creating Start-BetaPT-Server.bat launcher ===" -ForegroundColor Cyan
$bat = "@echo off`r`ncd /d `"%~dp0`"`r`npowershell -ExecutionPolicy Bypass -File `"%~dp0start-i7-windows.ps1`"`r`npause`r`n"
Set-Content -Path (Join-Path $PSScriptRoot "Start-BetaPT-Server.bat") -Value $bat -Encoding ASCII

$ip = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } | Select-Object -First 1).IPAddress
Write-Host "`nDONE!" -ForegroundColor Green
Write-Host "  1. Double-click Start-BetaPT-Server.bat to start the Beta 1.7.3 modpack server."
Write-Host "  2. In Minecraft Multiplayer, connect to: ${ip}:${ServerPort}"
Write-Host "  3. Optional: On your gaming PC, point single-player bots to http://${ip}:11434"
