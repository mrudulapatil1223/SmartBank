param([string]$Path = '.env')
$ErrorActionPreference = 'Stop'
foreach ($line in Get-Content -LiteralPath $Path) {
    if ($line -match '^(DB_NAME|DB_USER|DB_PASSWORD|DB_ROOT_PASSWORD|DEMO_PASSWORD)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
