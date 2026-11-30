# Puts mod jars from the pack's server\mods on the Raspberry Pi server (added, or replacing an older version of the
# same mod), then restarts it. Every jar it replaces is copied into a backup folder on the Pi first, and the script
# prints how to go back. Asks for the Pi's password twice (copy, then install), and sudo's for the restart.
#   & C:\MinecraftBetaRaytracing\modpack-repo\tools\update-pi-mods.ps1 InventoryTweaks-2.6.2.jar
# A jar replaces the Pi's jars whose name starts the same up to its version (InventoryTweaks-*.jar here).
param(
    [Parameter(Mandatory, Position = 0)][string[]]$Mods,
    [string]$Pi = "user@YOUR_SERVER_IP",
    [string]$Dir = "/home/user/minecraft-beta-modded/betapt-server",
    [string]$Service = "mcs-modpack"
)
$ErrorActionPreference = "Stop"
$from = Join-Path $PSScriptRoot "..\server\mods"
$files = @(); $lines = @()
foreach ($m in $Mods) {
    $p = Join-Path $from $m
    if (-not (Test-Path $p)) { throw "No $m in $from" }
    $prefix = ($m -replace '[-_+]?\d[\w.+-]*\.(jar|zip)$', '')
    if (-not $prefix -or $prefix -eq $m) { throw "Can't tell the mod's name from $m" }
    $files += (Resolve-Path $p).Path
    $lines += "$((Get-FileHash $p -Algorithm SHA256).Hash.ToLower()) $m $prefix"
}

# the Pi side, as a bash script (LF line endings)
$sh = @'
set -e
DIR="__DIR__"; SERVICE="__SERVICE__"
cd "$DIR"
echo "== server folder: $DIR"
ls mods/ee-balance*.jar >/dev/null 2>&1 || { echo "No ee-balance jar in $DIR/mods: wrong folder? Nothing changed."; exit 1; }
while read -r HASH NAME PREFIX; do
  echo "$HASH  /tmp/pimods/$NAME" | sha256sum -c - >/dev/null || { echo "The copied $NAME is damaged. Nothing changed."; exit 1; }
done < /tmp/pimods/list
B="backup-mods-$(date +%Y%m%d-%H%M%S)"
mkdir "$B"
cp -a server.properties "$B/"
sudo systemctl stop "$SERVICE"
while read -r HASH NAME PREFIX; do
  for old in mods/"$PREFIX"[-_+]*; do [ -e "$old" ] && mv "$old" "$B/" && echo "== replaced $(basename "$old") (kept in $B)"; done
  cp "/tmp/pimods/$NAME" mods/ && echo "== added $NAME"
done < /tmp/pimods/list
rm -rf /tmp/pimods
echo "== mods on the Pi:"; ls mods
sudo systemctl start "$SERVICE"
echo "== waiting for the server to start..."
sleep 60
systemctl --no-pager --lines=0 status "$SERVICE" | head -4
grep -ah "Done (" logs/latest.log 2>/dev/null | tail -1 || true
echo "== to go back: cd $DIR && sudo systemctl stop $SERVICE && (remove the added jars from mods) && cp $B/*.jar mods/ 2>/dev/null; sudo systemctl start $SERVICE"
'@
$sh = $sh.Replace("__DIR__", $Dir).Replace("__SERVICE__", $Service).Replace("`r`n", "`n")
$stage = Join-Path $env:TEMP "pimods"
Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory $stage | Out-Null
foreach ($f in $files) { Copy-Item $f $stage }
[IO.File]::WriteAllText((Join-Path $stage "list"), (($lines -join "`n") + "`n"), (New-Object Text.UTF8Encoding($false)))
$tmp = Join-Path $env:TEMP "update-pi-mods.sh"
[IO.File]::WriteAllText($tmp, $sh, (New-Object Text.UTF8Encoding($false)))

Write-Host "Copying to $Pi (password 1 of 2)"
scp -r $stage $tmp "${Pi}:/tmp/"
if ($LASTEXITCODE -ne 0) { throw "Copying to the Pi failed. Nothing changed there." }
Write-Host "Installing (password 2 of 2, then sudo's)"
ssh -t $Pi "bash /tmp/update-pi-mods.sh; r=`$?; rm -f /tmp/update-pi-mods.sh; exit `$r"
if ($LASTEXITCODE -ne 0) { throw "The Pi side stopped with an error (see above)" }
Remove-Item $tmp -ErrorAction SilentlyContinue; Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
Write-Host "Done."
