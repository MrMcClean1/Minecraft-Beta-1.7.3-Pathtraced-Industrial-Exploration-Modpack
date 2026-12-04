# Launches the Through the Ages 5-era Hub (GUI by default; pass -Status or -Launch <era> for CLI).
param(
    [switch]$Status,
    [string]$Launch = '',
    [switch]$SetupGroup
)
$hub = Join-Path $PSScriptRoot 'hub.py'
$argsList = @($hub)
if ($Status) { $argsList += '--status' }
if ($Launch) { $argsList += @('--launch', $Launch) }
if ($SetupGroup) { $argsList += '--setup-group' }
python @argsList
