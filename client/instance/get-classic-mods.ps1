# Downloads the classic Beta 1.7.3 mods that can't be re-shared (IndustrialCraft 2, BuildCraft, RedPower,
# Equivalent Exchange, Twilight Forest) from the Internet Archive into this instance. MultiMC runs it before
# every launch; it only downloads files that are missing.
$ErrorActionPreference = 'Stop'
$mods = Join-Path $PSScriptRoot '.minecraft\mods'
New-Item -ItemType Directory -Force -Path $mods | Out-Null
$base = 'https://archive.org/download/minecraftbeta1.7.3modarchive/Minecraft%20Beta%201.7.3%20Mod%20Archive.zip/'
$files = @('IndustrialCraft%C2%B2_v1.00_b173.zip', 'buildcraft-client-A-core-2.1.1_b173.zip', 'buildcraft-client-B-builders-2.1.1_b173.zip', 'buildcraft-client-B-energy-2.1.1_b173.zip', 'buildcraft-client-B-factory-2.1.1_b173.zip', 'buildcraft-client-B-transport-2.1.1_b173.zip', 'RedPowerCore-1.7.1_b173.zip', 'RedPowerLogic-1.7.1_b173.zip', 'RedPowerLighting-1.7.1_b173.zip', 'RedPowerWiring-1.7.1_b173.zip', 'RedPowerArray-1.7.1_b173.zip', 'EquivalentExchange_Forge_3.55_b173.zip', 'twilightforest.1p4_b173.zip')
foreach ($f in $files) {
  $dest = Join-Path $mods ([uri]::UnescapeDataString($f))
  if (-not (Test-Path -LiteralPath $dest)) {
    Write-Host "Downloading $([uri]::UnescapeDataString($f))"
    Invoke-WebRequest -UseBasicParsing -Uri ($base + $f) -OutFile $dest
  }
}
