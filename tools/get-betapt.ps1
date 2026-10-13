# Gets or updates the two Beta PT repos on this PC with git, into C:\MinecraftBetaRaytracing:
#   modpack-repo\  the modpack (mods, EE Balance source, server, tests)
#   betapt\        the path tracer's source
# Usage: get-betapt.bat            (the branch with the newest work, claude/practical-curie-epgb7h)
#        get-betapt.bat main       (the released state)
# Your own changes are never overwritten: if a folder has any, the script stops and tells you.
param([string]$Branch = 'claude/practical-curie-epgb7h')
$ROOT = 'C:\MinecraftBetaRaytracing'
$repos = @(
  @{ Dir = 'modpack-repo'; Url = 'https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtraced-Industrial-Exploration-Modpack.git' },
  @{ Dir = 'betapt';       Url = 'https://github.com/MrMcClean1/Minecraft-Beta-1.7.3-Pathtracing-Mod.git' }
)
if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
  Write-Host 'Git is not installed. Install it from https://git-scm.com/download/win and run this again.' -ForegroundColor Red
  exit 1
}
New-Item -ItemType Directory -Force $ROOT | Out-Null
foreach ($r in $repos) {
  $dir = Join-Path $ROOT $r.Dir
  Write-Host "`n== $($r.Dir) ($Branch)" -ForegroundColor Cyan
  if (-not (Test-Path (Join-Path $dir '.git'))) {
    git clone --branch $Branch $r.Url $dir
    continue
  }
  Push-Location $dir
  if (git status --porcelain) {
    Write-Host "$dir has changes of your own. Commit or stash them first (git stash), then run this again." -ForegroundColor Yellow
    Pop-Location; continue
  }
  git fetch origin
  git checkout $Branch
  git pull --ff-only origin $Branch
  Pop-Location
}
Write-Host "`nDone. Next: tools\install-betapt.bat in modpack-repo (installs the client into Prism Launcher)." -ForegroundColor Green
