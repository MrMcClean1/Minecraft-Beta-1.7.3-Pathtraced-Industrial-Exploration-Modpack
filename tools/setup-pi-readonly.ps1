# Gives Claude READ-ONLY access to the Beta modpack server on the Pi: a new SSH key that can only run one report
# script there (no shell, no file copies, no forwarding; whatever is sent with it, the report is all that runs).
#   & C:\MinecraftBetaRaytracing\modpack-repo\tools\setup-pi-readonly.ps1
# Asks for the Pi's password twice. To take the access away again, run with -Remove.
param(
    [string]$Pi = "user@YOUR_SERVER_IP",
    [string]$Dir = "/home/user/minecraft-beta-modded/betapt-server",
    [string]$Service = "mcs-modpack",
    [switch]$Remove
)
$ErrorActionPreference = "Stop"
$key = "$env:USERPROFILE\.ssh\claude_pi_readonly"

if ($Remove) {
    ssh $Pi "sed -i '/claude-readonly/d' ~/.ssh/authorized_keys && rm -rf ~/.claude-report.sh ~/.claude-scan && echo access removed"
    if ($LASTEXITCODE -eq 0) { Remove-Item $key, "$key.pub" -ErrorAction SilentlyContinue }
    return
}

if (-not (Test-Path $key)) { ssh-keygen -q -t ed25519 -N "" -C claude-readonly -f $key; if ($LASTEXITCODE -ne 0) { throw "ssh-keygen failed" } }

$report = @'
#!/bin/sh
# Read-only report for Claude. It only reads.
D="__DIR__"
cd "$D" || exit 1
echo "== date: $(date)"
echo "== service: $(systemctl is-active __SERVICE__ 2>/dev/null)"
echo "== mods:"; ls -l mods | awk 'NR>1{print $5, $9}'
echo "== ee-balance sha256:"; sha256sum mods/ee-balance*.jar
echo "== server.properties:"; grep -v '^#' server.properties
echo "== Mo' Creatures spawn settings:"; grep -E '^[[:space:]]*([a-z]+freq|spawnpiranha):' config/mocreatures/MocreaturesCFG.yml 2>/dev/null || echo "(no MocreaturesCFG.yml)"
L=$(grep '^level-name=' server.properties | cut -d= -f2); L=${L:-world}
echo "== world $L:"; du -sh "$L" 2>/dev/null; ls "$L" "$L/players" "$L/data" "$L/accessories" 2>/dev/null
echo "== python: $(python3 --version 2>&1)"; echo "== disk:"; df -h . | tail -1; echo "== memory:"; free -m | head -2
echo "== last log lines:"; tail -n 60 server.log 2>/dev/null
echo "== backups:"; ls -d backup* mods-backup* 2>/dev/null
echo "== log errors (whole server.log):"; grep -nE "Exception|SEVERE|\[ERROR\]|^\s+at " server.log 2>/dev/null | grep -vE "ban list|banned-|ops\.txt|white-list|ClassNotFound" | tail -40
echo "== bots (owner, where, doing):"; for f in "$L"/classicbots-state*.properties; do [ -f "$f" ] && echo "-- $f" && grep -E '^bot\.[0-9]+\.(name|owner|x|z|mode|job)=' "$f" | sed -E 's/^bot\.([0-9]+)\./\1 /' | sort -n | awk '{split($2,a,"="); v[$1]=v[$1]" "a[1]"="substr(a[2],1,12)} END{for(k in v) print "  bot " k ":" v[k]}'; done
echo "== bot log lines:"; grep -aE "ClassicBots\)|Classic Bots" logs/latest.log 2>/dev/null | grep -avE "\(quiet\)" | tail -15 | cut -c1-200
echo "== last world reset report:"; cat "$HOME/reset-world-report.txt" 2>/dev/null
echo "== world contents:"; PYTHONDONTWRITEBYTECODE=1 python3 "$HOME/.claude-scan/scan_world.py" "$D/$L" 2>&1
'@
$report = $report.Replace("__DIR__", $Dir).Replace("__SERVICE__", $Service).Replace("`r`n", "`n")
$tmp = Join-Path $env:TEMP "claude-report.sh"
[IO.File]::WriteAllText($tmp, $report, (New-Object Text.UTF8Encoding($false)))
$pub = Join-Path $env:TEMP "claude-ro.pub"
Copy-Item "$key.pub" $pub -Force

Write-Host "Copying to $Pi (password 1 of 2)"
scp $tmp $pub (Join-Path $PSScriptRoot "scan_world.py") (Join-Path $PSScriptRoot "reset_world.py") "${Pi}:/tmp/"
if ($LASTEXITCODE -ne 0) { throw "Copying failed. Nothing changed on the Pi." }
Write-Host "Installing (password 2 of 2)"
$install = 'set -e; mkdir -p ~/.claude-scan; mv /tmp/scan_world.py /tmp/reset_world.py ~/.claude-scan/; mv /tmp/claude-report.sh ~/.claude-report.sh; chmod 700 ~/.claude-report.sh; mkdir -p ~/.ssh; chmod 700 ~/.ssh; touch ~/.ssh/authorized_keys; sed -i /claude-readonly/d ~/.ssh/authorized_keys; printf ''restrict,command="%s/.claude-report.sh" %s\n'' "$HOME" "$(cat /tmp/claude-ro.pub)" >> ~/.ssh/authorized_keys; chmod 600 ~/.ssh/authorized_keys; rm /tmp/claude-ro.pub; echo read-only access set up'
ssh $Pi $install
if ($LASTEXITCODE -ne 0) { throw "Installing failed" }
Remove-Item $tmp, $pub -ErrorAction SilentlyContinue
Write-Host "Done. Tell Claude it's set up."
