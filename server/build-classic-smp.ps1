<#
.SYNOPSIS
Reproducible 1-command builder for all 15 Beta 1.7.3 classic SMP server mod zips and the
server-mixin-patched Apron jar (Babric + StationAPI + Apron).

.DESCRIPTION
Wraps the three ASM 9 build tools in pack-mod/tools/:
  1. PatchApronServerMixins.java   - promotes 43 server-safe IC2/EE StationAPI mixins in Apron.
  2. BuildTwilightServerZip.java   - packages official twilightforest_server.1p4_b173.zip for Apron.
  3. TranscompileClassicServer.java - transcompiles 14 Beta 1.7.3 client ModLoader/Forge zips
                                      from clientOfficial -> serverOfficial with BaseModMp,
                                      ClassicGuiBridge, and ClassicInputBridge rewrites.

Requires JDK 17+ (javac/java on PATH or JAVA_HOME) and a prior Gradle configure/build of pack-mod
so Fabric Loom has populated %USERPROFILE%\.gradle\caches\fabric-loom\b1.7.3\.

.EXAMPLE
.\server\build-classic-smp.ps1 -ClientModsDir "$env:USERPROFILE\Desktop\MultiMC\instances\BetaPT-Modpack\.minecraft\mods"
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$ClientModsDir,

    [string]$OutModsDir = (Join-Path $PSScriptRoot "mods"),

    [string]$LoomCacheDir = (Join-Path $env:USERPROFILE ".gradle\caches\fabric-loom\b1.7.3"),

    [string]$TwilightServerZip = "",

    [string]$ApronJar = "",

    [switch]$PatchApron,

    [switch]$SyncConfigs,

    [switch]$VerboseTranscompile
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$ToolsDir = Join-Path $RepoRoot "pack-mod\tools"
$ServerLibs = Join-Path $PSScriptRoot "libraries"

function Resolve-JavaTool([string]$ToolName) {
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME "bin\$ToolName.exe"
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command $ToolName -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "Could not find $ToolName. Set JAVA_HOME to JDK 17+ or add it to PATH."
}

$JavaExe = Resolve-JavaTool "java"
$JavacExe = Resolve-JavaTool "javac"

if (-not (Test-Path $ClientModsDir)) {
    throw "ClientModsDir does not exist: $ClientModsDir"
}

$ClientJar = Join-Path $LoomCacheDir "minecraft-client.jar"
$ServerJar = Join-Path $LoomCacheDir "minecraft-server.jar"
$MappingsFile = Get-ChildItem -Path $LoomCacheDir -Filter "babric-intermediary-v2-*.tiny" -ErrorAction SilentlyContinue |
    Select-Object -First 1 -ExpandProperty FullName

foreach ($req in @($ClientJar, $ServerJar, $MappingsFile)) {
    if (-not $req -or -not (Test-Path $req)) {
        throw "Missing Loom cache input ($req). Run 'gradlew -p pack-mod compileJava' first to populate $LoomCacheDir."
    }
}

$AsmJars = Get-ChildItem -Path $ServerLibs -Filter "asm*.jar" -ErrorAction SilentlyContinue | Select-Object -ExpandProperty FullName
if (-not $AsmJars -or $AsmJars.Count -lt 3) {
    throw "Expected ASM 9 jars in $ServerLibs (found $($AsmJars.Count))."
}
$AsmClasspath = ($AsmJars -join ";")

if (-not $ApronJar) {
    $ApronJar = Get-ChildItem -Path (Join-Path $PSScriptRoot "mods") -Filter "apron-*.jar" -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $ApronJar -or -not (Test-Path $ApronJar)) {
    throw "Could not locate apron-*.jar. Pass -ApronJar explicitly."
}

New-Item -ItemType Directory -Force -Path $OutModsDir | Out-Null
$BuildClasses = Join-Path ([System.IO.Path]::GetTempPath()) ("betapt-classic-smp-tools-" + [guid]::NewGuid().ToString("N").Substring(0, 8))
New-Item -ItemType Directory -Force -Path $BuildClasses | Out-Null

try {
    Write-Host "[1/4] Compiling ASM 9 SMP tools..."
    & $JavacExe -cp $AsmClasspath -d $BuildClasses `
        (Join-Path $ToolsDir "BuildTwilightServerZip.java") `
        (Join-Path $ToolsDir "TranscompileClassicServer.java") `
        (Join-Path $ToolsDir "PatchApronServerMixins.java")
    if ($LASTEXITCODE -ne 0) { throw "javac failed with exit code $LASTEXITCODE" }

    $RunClasspath = "$BuildClasses;$AsmClasspath"

    if ($PatchApron) {
        Write-Host "[2/4] Patching Apron server mixins..."
        $ApronOut = Join-Path $OutModsDir (Split-Path -Leaf $ApronJar)
        $ApronTmp = "$ApronOut.tmp"
        & $JavaExe -cp $RunClasspath PatchApronServerMixins $ApronJar $ApronTmp
        if ($LASTEXITCODE -ne 0) { throw "PatchApronServerMixins failed" }
        Move-Item -Path $ApronTmp -Destination $ApronOut -Force
    } else {
        Write-Host "[2/4] Skipping Apron patch (pass -PatchApron to regenerate patched apron jar)."
    }

    if ($TwilightServerZip) {
        if (-not (Test-Path $TwilightServerZip)) {
            throw "TwilightServerZip not found: $TwilightServerZip"
        }
        Write-Host "[3/4] Packaging Twilight Forest 1.4 SMP server zip..."
        $TfOut = Join-Path $OutModsDir "twilightforest-server-1.4.zip"
        & $JavaExe -cp $RunClasspath BuildTwilightServerZip $TwilightServerZip $TfOut
        if ($LASTEXITCODE -ne 0) { throw "BuildTwilightServerZip failed" }
    } else {
        Write-Host "[3/4] Skipping Twilight Forest (pass -TwilightServerZip <twilightforest_server.1p4_b173.zip> to rebuild)."
    }

    Write-Host "[4/4] Transcompiling 14 classic client zips -> serverOfficial zips..."

    function Find-ClientZip([string]$Pattern) {
        $match = Get-ChildItem -Path $ClientModsDir -Filter $Pattern -ErrorAction SilentlyContinue | Select-Object -First 1
        if (-not $match) { throw "Missing client zip matching '$Pattern' in $ClientModsDir" }
        return $match.FullName
    }

    $Ic2Client = Find-ClientZip "IndustrialCraft*_v1.00_b173.zip"
    $WrClient = Find-ClientZip "WirelessRedstone14.zip"

    $Specs = @(
        @{ In = Find-ClientZip "elevator-v16_b173.zip";                              Out = "elevator-server-v16.zip";                             Deps = @();          ServerDeps = @() },
        @{ In = Find-ClientZip "ForceField_1-0_b173.zip";                            Out = "ForceField-server-1.0.zip";                           Deps = @();          ServerDeps = @() },
        @{ In = Find-ClientZip "LogicalGates-4.1.2-betapt.zip";                      Out = "LogicalGates-server-4.1.2.zip";                       Deps = @();          ServerDeps = @() },
        @{ In = Find-ClientZip "WeaponMod-5.2.1-betapt.zip";                         Out = "WeaponMod-server-5.2.1.zip";                          Deps = @();          ServerDeps = @() },
        @{ In = $WrClient;                                                           Out = "WirelessRedstone-server-1.4.zip";                     Deps = @();          ServerDeps = @() },
        @{ In = Find-ClientZip "WirelessRedstoneClocker02.zip";                      Out = "WirelessRedstoneClocker-server-0.2.zip";              Deps = @($WrClient); ServerDeps = @("WirelessRedstone-server-1.4.zip") },
        @{ In = Find-ClientZip "WirelessRedstonePowerConfigurator05.zip";            Out = "WirelessRedstonePowerConfigurator-server-0.5.zip";    Deps = @($WrClient); ServerDeps = @("WirelessRedstone-server-1.4.zip") },
        @{ In = Find-ClientZip "WirelessRemote04.zip";                               Out = "WirelessRemote-server-0.4.zip";                       Deps = @($WrClient); ServerDeps = @("WirelessRedstone-server-1.4.zip") },
        @{ In = Find-ClientZip "WirelessSniffer05.zip";                              Out = "WirelessSniffer-server-0.5.zip";                      Deps = @($WrClient); ServerDeps = @("WirelessRedstone-server-1.4.zip") },
        @{ In = Find-ClientZip "WirelessTriangulator04.zip";                         Out = "WirelessTriangulator-server-0.4.zip";                 Deps = @($WrClient); ServerDeps = @("WirelessRedstone-server-1.4.zip") },
        @{ In = $Ic2Client;                                                          Out = "IndustrialCraft2-server-1.00.zip";                    Deps = @();          ServerDeps = @() },
        @{ In = Find-ClientZip "zAdvanced_Machines_b173.zip";                        Out = "zAdvanced_Machines-server.zip";                       Deps = @($Ic2Client); ServerDeps = @("IndustrialCraft2-server-1.00.zip") },
        @{ In = Find-ClientZip "MinefactoryReloaded_Client_1.1.2-IC2Compat_b173.zip"; Out = "MinefactoryReloaded-server-1.1.2.zip";               Deps = @($Ic2Client); ServerDeps = @("IndustrialCraft2-server-1.00.zip") },
        @{ In = Find-ClientZip "EquivalentExchange_Forge_3.55_b173.zip";             Out = "EquivalentExchange-server-3.55.zip";                  Deps = @();          ServerDeps = @() }
    )

    $BuiltOutputs = New-Object System.Collections.Generic.List[string]
    if ($TwilightServerZip) {
        $BuiltOutputs.Add((Join-Path $OutModsDir "twilightforest-server-1.4.zip"))
    }

    foreach ($spec in $Specs) {
        $outPath = Join-Path $OutModsDir $spec.Out
        $argList = New-Object System.Collections.Generic.List[string]
        $argList.Add("-cp"); $argList.Add($RunClasspath)
        $argList.Add("TranscompileClassicServer")
        $argList.Add("--mappings");   $argList.Add($MappingsFile)
        $argList.Add("--client-jar"); $argList.Add($ClientJar)
        $argList.Add("--server-jar"); $argList.Add($ServerJar)
        $argList.Add("--apron-jar");  $argList.Add($ApronJar)
        $argList.Add("--in");         $argList.Add($spec.In)
        $argList.Add("--out");        $argList.Add($outPath)
        foreach ($d in $spec.Deps) {
            $argList.Add("--dep"); $argList.Add($d)
        }
        foreach ($sd in $spec.ServerDeps) {
            $argList.Add("--server-dep"); $argList.Add((Join-Path $OutModsDir $sd))
        }
        if ($VerboseTranscompile) { $argList.Add("--verbose") }

        Write-Host "  -> $($spec.Out)"
        & $JavaExe @argList
        if ($LASTEXITCODE -ne 0) {
            throw "TranscompileClassicServer failed for $($spec.Out) (exit $LASTEXITCODE)"
        }
        $BuiltOutputs.Add($outPath)
    }

    if ($SyncConfigs) {
        $ClientRoot = Split-Path -Parent $ClientModsDir
        $ServerRoot = Split-Path -Parent $OutModsDir
        $RootConfigs = @("elevatorOptions.txt", "forcefield.properties", "weaponmod.properties", "wirelessRedstone.properties")
        foreach ($cfg in $RootConfigs) {
            $src = Join-Path $ClientRoot $cfg
            if (Test-Path $src) {
                Copy-Item -Path $src -Destination (Join-Path $ServerRoot $cfg) -Force
            }
        }
        $SubConfigs = @("IC2.cfg", "IC2AdvMachine.cfg", "BlockHelper.cfg", "MoareAI's Logical Gates.cfg", "mod_MineFactory.cfg")
        $ServerCfgDir = Join-Path $ServerRoot "config"
        New-Item -ItemType Directory -Force -Path $ServerCfgDir | Out-Null
        foreach ($cfg in $SubConfigs) {
            $src = Join-Path $ClientRoot "config\$cfg"
            if (Test-Path $src) {
                Copy-Item -Path $src -Destination (Join-Path $ServerCfgDir $cfg) -Force
            }
        }
        Write-Host "Synced matching client block/item ID configs to $ServerRoot."
    }

    Write-Host "`n=== Build Verification (SHA-256) ==="
    foreach ($p in $BuiltOutputs) {
        $h = (Get-FileHash -Path $p -Algorithm SHA256).Hash.Substring(0, 16)
        $len = (Get-Item $p).Length
        Write-Host ("  {0,-50} {1,9} bytes  sha256:{2}" -f (Split-Path -Leaf $p), $len, $h)
    }
    Write-Host "Done: built $($BuiltOutputs.Count) server mod zips cleanly into $OutModsDir."
} finally {
    if (Test-Path $BuildClasses) {
        Remove-Item -Recurse -Force $BuildClasses -ErrorAction SilentlyContinue
    }
}
