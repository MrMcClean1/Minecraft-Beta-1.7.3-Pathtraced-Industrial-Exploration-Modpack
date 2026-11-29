# Puts the new pack mod (EE Balance, with the death chest) on the Raspberry Pi server and turns the death chest on.
#   powershell -ExecutionPolicy Bypass -File update-pi-death-chest.ps1
# Changes only the ee-balance jar and the death-chest line in server.properties; both are copied into a backup folder
# on the Pi first, and the script prints how to go back. Asks for the Pi's password twice (copy, then install), and
# sudo's for the restart.
param(
    [string]$Pi = "user@YOUR_SERVER_IP",
    [string]$Dir = "/home/user/minecraft-beta-modded/betapt-server",
    [string]$Service = "mcs-modpack",
    [string]$Jar = (Join-Path $PSScriptRoot "..\server\mods\ee-balance-1.0.0.jar")
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path $Jar)) { throw "No jar at $Jar" }
$Jar = (Resolve-Path $Jar).Path
$hash = (Get-FileHash $Jar -Algorithm SHA256).Hash.ToLower()

# the Pi side, as a bash script (LF line endings)
$sh = @'
set -e
DIR="__DIR__"; SERVICE="__SERVICE__"; HASH="__HASH__"
cd "$DIR"
echo "== server folder: $DIR"
ls mods/ee-balance*.jar >/dev/null 2>&1 || { echo "No ee-balance jar in $DIR/mods: wrong folder? Nothing changed."; exit 1; }
echo "$HASH  /tmp/ee-balance-new.jar" | sha256sum -c - >/dev/null || { echo "The copied jar is damaged. Nothing changed."; exit 1; }
B="backup-death-chest-$(date +%Y%m%d-%H%M%S)"
mkdir "$B"
cp -a mods/ee-balance*.jar server.properties "$B/"
echo "== backup in $DIR/$B: $(ls "$B" | tr '\n' ' ')"
echo "== mods on the Pi:"; ls mods
ls mods | grep -qi mocreatures || echo "!! WARNING: no Mo' Creatures jar in mods. The current client has it; without it on the server the client can't join (saddle registry mismatch). Tell Claude."
sudo systemctl stop "$SERVICE"
rm mods/ee-balance*.jar
cp /tmp/ee-balance-new.jar mods/ee-balance-1.2.0.jar
rm /tmp/ee-balance-new.jar
if grep -q '^death-chest=' server.properties; then sed -i 's/^death-chest=.*/death-chest=true/' server.properties
else printf '\ndeath-chest=true\n' >> server.properties; fi
grep '^death-chest=' server.properties
sudo systemctl start "$SERVICE"
echo "== waiting for the server to start..."
sleep 60
systemctl --no-pager --lines=0 status "$SERVICE" | head -4
grep -ah "Extras:" server.log logs/latest.log 2>/dev/null | tail -1 || true
echo "== to go back: cd $DIR && sudo systemctl stop $SERVICE && rm mods/ee-balance*.jar && cp $B/ee-balance*.jar mods/ && cp $B/server.properties . && sudo systemctl start $SERVICE"
'@
$sh = $sh.Replace("__DIR__", $Dir).Replace("__SERVICE__", $Service).Replace("__HASH__", $hash).Replace("`r`n", "`n")
$tmp = Join-Path $env:TEMP "update-death-chest.sh"
[IO.File]::WriteAllText($tmp, $sh, (New-Object Text.UTF8Encoding($false)))
$jarCopy = Join-Path $env:TEMP "ee-balance-new.jar"
Copy-Item $Jar $jarCopy -Force

Write-Host "Copying to $Pi (password 1 of 2)"
scp $jarCopy $tmp "${Pi}:/tmp/"
if ($LASTEXITCODE -ne 0) { throw "Copying to the Pi failed. Nothing changed there." }
Write-Host "Installing (password 2 of 2, then sudo's)"
ssh -t $Pi "bash /tmp/update-death-chest.sh; r=`$?; rm -f /tmp/update-death-chest.sh; exit `$r"
if ($LASTEXITCODE -ne 0) { throw "The Pi side stopped with an error (see above)" }
Remove-Item $tmp, $jarCopy -ErrorAction SilentlyContinue
Write-Host "Done."
