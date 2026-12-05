$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

# Tuned for i7-3820 + 16 GB DDR3 RAM (Windows) running the 37-mod Beta 1.7.3 modpack at 20 TPS.
$jar = if ($args.Count -gt 0) { $args[0] } else { "fabric-server-launch.jar" }
& java `
  -Xms4G -Xmx6G `
  -XX:+UseG1GC `
  -XX:+ParallelRefProcEnabled `
  -XX:MaxGCPauseMillis=30 `
  -XX:+UnlockExperimentalVMOptions `
  -XX:+DisableExplicitGC `
  -XX:G1NewSizePercent=30 `
  -XX:G1MaxNewSizePercent=40 `
  -XX:G1HeapRegionSize=8M `
  -XX:G1ReservePercent=20 `
  -jar $jar nogui
