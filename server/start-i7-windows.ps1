$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

# Tuned for i7-3820 + 16 GB DDR3 RAM (Windows) running the 37-mod Beta 1.7.3 Babric modpack at 20 TPS.
# Leaves ~10 GB RAM free for Windows + Ollama on GTX 1060 6GB VRAM.
if (-not (Test-Path "minecraft_server.jar") -or -not (Test-Path "libraries")) {
    Write-Error "Missing minecraft_server.jar or libraries/ in $PSScriptRoot"
    exit 1
}

# Prefer JDK 21 (required by Aether AccessoryAPI / StationAPI)
$java = "java"
$jdk21 = Get-ChildItem "C:\Program Files\Eclipse Adoptium\jdk-21*","C:\Program Files\Java\jdk-21*" -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
if ($jdk21) {
    $java = Join-Path $jdk21.FullName "bin\java.exe"
}

# Apply Pack Mods preset/toggles before server boot (matches server/start.sh)
& $java -cp "mods/*" com.mrmcclean.eebalance.packmods.PackMods mods config/packmods.properties 2>$null

& $java `
  -Xms4G -Xmx6G `
  -XX:+UseG1GC `
  -XX:+ParallelRefProcEnabled `
  -XX:MaxGCPauseMillis=25 `
  -XX:+UnlockExperimentalVMOptions `
  -XX:+DisableExplicitGC `
  -XX:G1NewSizePercent=30 `
  -XX:G1MaxNewSizePercent=40 `
  -XX:G1HeapRegionSize=8M `
  -XX:G1ReservePercent=20 `
  "-cp" "libraries/*;minecraft_server.jar" `
  "-Dfabric.gameJarPath=minecraft_server.jar" `
  "-Dmixin.ignoreRequired=true" `
  net.fabricmc.loader.impl.launch.knot.KnotServer nogui
