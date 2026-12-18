param(
    [string]$ContainerName = "sports-center-db",
    [string]$Database = "sports_center",
    [string]$Username = "postgres",
    [string]$DemoDate = ""
)

$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$sqlFile = Join-Path $scriptDir "seed-demo-all-scenarios.sql"

if (-not (Test-Path $sqlFile)) {
    throw "Seed SQL file not found: $sqlFile"
}

Write-Host "Checking Docker container '$ContainerName'..." -ForegroundColor Cyan
$running = docker ps --filter "name=^/${ContainerName}$" --format "{{.Names}}" 2>$null
if (-not $running) {
    throw "Docker container '$ContainerName' is not running. Start Docker Desktop and run 'docker start $ContainerName' first."
}

Write-Host "Applying full demo seed to $ContainerName/$Database..." -ForegroundColor Cyan
if ($DemoDate) {
    Write-Host "Pinned DemoDate: $DemoDate" -ForegroundColor Yellow
}
$containerSqlPath = "/tmp/seed-demo-all-scenarios.sql"
docker cp $sqlFile "${ContainerName}:${containerSqlPath}"
if ($LASTEXITCODE -ne 0) {
    throw "Failed to copy seed SQL file into container '$ContainerName'"
}

try {
    docker exec -e PGCLIENTENCODING=UTF8 $ContainerName psql -v ON_ERROR_STOP=1 -v demo_date="$DemoDate" -U $Username -d $Database -f $containerSqlPath
    if ($LASTEXITCODE -ne 0) {
        throw "Seed execution failed with exit code $LASTEXITCODE"
    }
} finally {
    docker exec $ContainerName rm -f $containerSqlPath 2>$null | Out-Null
}

Write-Host ""
Write-Host "Demo seed applied successfully! Quick summary:" -ForegroundColor Green
docker exec $ContainerName psql -U $Username -d $Database -c "
SELECT 'users' AS table_name, COUNT(*) AS rows FROM users
UNION ALL SELECT 'membership_packages', COUNT(*) FROM membership_packages
UNION ALL SELECT 'member_subscriptions', COUNT(*) FROM member_subscriptions
UNION ALL SELECT 'payments', COUNT(*) FROM payments
UNION ALL SELECT 'invoices', COUNT(*) FROM invoices
UNION ALL SELECT 'class_sessions', COUNT(*) FROM class_sessions
UNION ALL SELECT 'class_bookings', COUNT(*) FROM class_bookings
UNION ALL SELECT 'pt_bookings', COUNT(*) FROM pt_bookings
UNION ALL SELECT 'support_requests', COUNT(*) FROM support_requests
ORDER BY table_name;
"
Write-Host "See docs\DEMO_SCENARIO_GUIDE.txt for all accounts (password: 12345678) and step-by-step demo scripts." -ForegroundColor Yellow
