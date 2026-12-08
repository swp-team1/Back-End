[CmdletBinding()]
param(
    [ValidateSet('Unit', 'Postgres', 'All')]
    [string]$Suite = 'All',
    [switch]$SkipInfrastructureStartup
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$dotenvPath = Join-Path $repositoryRoot '.env'
$reportPath = Join-Path $repositoryRoot 'target\test-harness-report.json'
$startedAtUtc = [DateTime]::UtcNow
$mavenStarted = $false
$mavenExitCode = 1

function Get-ConfiguredValue {
    param(
        [string]$Name,
        [string]$DefaultValue
    )

    $processValue = [Environment]::GetEnvironmentVariable($Name, 'Process')
    if (-not [string]::IsNullOrWhiteSpace($processValue)) {
        return $processValue
    }

    if (Test-Path -LiteralPath $dotenvPath) {
        $keyPattern = '^\s*' + [Regex]::Escape($Name) + '\s*=\s*(.*)\s*$'
        foreach ($line in Get-Content -LiteralPath $dotenvPath) {
            if ($line -match $keyPattern) {
                $value = $matches[1]
                if ($value.Length -ge 2 -and
                    (($value.StartsWith('"') -and $value.EndsWith('"')) -or
                     ($value.StartsWith("'") -and $value.EndsWith("'")))) {
                    $value = $value.Substring(1, $value.Length - 2)
                }
                if (-not [string]::IsNullOrWhiteSpace($value)) {
                    return $value
                }
            }
        }
    }

    return $DefaultValue
}

function Get-ReportCounts {
    param([object[]]$Suites)

    $counts = [ordered]@{
        tests = 0
        passed = 0
        failures = 0
        errors = 0
        skipped = 0
    }

    foreach ($suite in $Suites) {
        foreach ($key in @('tests', 'failures', 'errors', 'skipped')) {
            $counts[$key] += [int]$suite.$key
        }
    }
    $counts.passed = $counts.tests - $counts.failures - $counts.errors - $counts.skipped
    return $counts
}

try {
    Set-Location -LiteralPath $repositoryRoot

    if ($Suite -eq 'Unit') {
        $env:TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:1/unit-tests-disabled'
        $env:DB_URL = $env:TEST_DB_URL
    } elseif ($SkipInfrastructureStartup) {
        $env:TEST_DB_URL = Get-ConfiguredValue 'TEST_DB_URL' ''
        if ($env:TEST_DB_URL -notmatch '^jdbc:postgresql://(localhost|127\.0\.0\.1):\d+/sports_center_test(?:\?.*)?$') {
            throw 'Set TEST_DB_URL to a local, dedicated sports_center_test database before skipping infrastructure startup.'
        }
    } else {
        $docker = Get-Command docker -ErrorAction SilentlyContinue
        if (-not $docker) {
            throw 'Docker CLI is required for the Postgres suite. Start it separately and pass -SkipInfrastructureStartup only with TEST_DB_URL pointing to sports_center_test.'
        }

        $env:TEST_DB_URL = Get-ConfiguredValue 'TEST_DB_URL' 'jdbc:postgresql://localhost:5433/sports_center_test'
        if ($env:TEST_DB_URL -notmatch '^jdbc:postgresql://(localhost|127\.0\.0\.1):5433/sports_center_test(?:\?.*)?$') {
            throw 'Docker Compose exposes its dedicated test database at localhost:5433/sports_center_test; update TEST_DB_URL or use -SkipInfrastructureStartup for another local port.'
        }

        & $docker.Source compose --profile test up -d --wait postgres-test
        if ($LASTEXITCODE -ne 0) {
            throw 'Could not start the dedicated PostgreSQL test service with Docker Compose.'
        }
    }

    if ($Suite -ne 'Unit') {
        $env:TEST_DB_USERNAME = Get-ConfiguredValue 'TEST_DB_USERNAME' 'postgres'
        $env:TEST_DB_PASSWORD = Get-ConfiguredValue 'TEST_DB_PASSWORD' 'change_me_local_test_password'
        $env:DB_URL = $env:TEST_DB_URL
        $env:DB_USERNAME = $env:TEST_DB_USERNAME
        $env:DB_PASSWORD = $env:TEST_DB_PASSWORD
    }

    $wrapperName = if ($env:OS -eq 'Windows_NT') { 'mvnw.cmd' } else { 'mvnw' }
    $mavenWrapper = Join-Path $repositoryRoot $wrapperName
    $mavenArguments = @('-B', 'test')
    if ($Suite -eq 'Unit') {
        $mavenArguments += '-Dtest=*Test,*Tests,!*Postgres*'
    } elseif ($Suite -eq 'Postgres') {
        $integrationTests = @(
            'DatabaseIntegrityPostgresTest',
            'EntityMappingPostgresTest',
            'RepositoryCrudPostgresTest',
            'AuthAndUserPostgresIntegrationTest',
            'AuthApiPostgresTest',
            'BookingApiPostgresTest',
            'PaymentApiPostgresTest',
            'MembershipSubscriptionApiPostgresTest'
        ) -join ','
        $mavenArguments += "-Dtest=$integrationTests"
    }

    $mavenStarted = $true
    if ($env:OS -eq 'Windows_NT') {
        & $mavenWrapper @mavenArguments
    } else {
        $bash = Get-Command bash -ErrorAction Stop
        & $bash.Source $mavenWrapper @mavenArguments
    }
    $mavenExitCode = $LASTEXITCODE
} finally {
    if ($mavenStarted) {
        $reportDirectory = Join-Path $repositoryRoot 'target\surefire-reports'
        $suiteReports = @()
        if (Test-Path -LiteralPath $reportDirectory) {
            foreach ($file in Get-ChildItem -LiteralPath $reportDirectory -Filter 'TEST-*.xml' -File) {
                if ($file.LastWriteTimeUtc -lt $startedAtUtc) {
                    continue
                }

                [xml]$xml = Get-Content -LiteralPath $file.FullName -Raw
                $root = $xml.DocumentElement
                $suiteReports += [pscustomobject]@{
                    name = [string]$root.name
                    tests = [int]$root.tests
                    failures = [int]$root.failures
                    errors = [int]$root.errors
                    skipped = [int]$root.skipped
                }
            }
        }

        $apiReports = @($suiteReports | Where-Object { $_.name -match '\.api\..*PostgresTest$' })
        $postgresReports = @($suiteReports | Where-Object {
            $_.name -match 'Postgres' -and $_.name -notmatch '\.api\.'
        })
        $unitReports = @($suiteReports | Where-Object { $_.name -notmatch 'Postgres' })
        $report = [ordered]@{
            generatedAtUtc = [DateTime]::UtcNow.ToString('o')
            suite = $Suite
            exitCode = $mavenExitCode
            result = if ($mavenExitCode -eq 0) { 'PASS' } else { 'FAIL' }
            totals = Get-ReportCounts $suiteReports
            unitService = Get-ReportCounts $unitReports
            postgresIntegration = Get-ReportCounts $postgresReports
            apiE2e = Get-ReportCounts $apiReports
            junitXmlDirectory = 'target/surefire-reports'
            testSuites = $suiteReports
        }

        $targetDirectory = Join-Path $repositoryRoot 'target'
        if (-not (Test-Path -LiteralPath $targetDirectory)) {
            New-Item -ItemType Directory -Path $targetDirectory | Out-Null
        }
        $report | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $reportPath -Encoding UTF8
        Write-Output ("Harness report: {0}" -f $reportPath)
        Write-Output ("Result: {0}; tests: {1}; passed: {2}; failed: {3}; skipped: {4}; API E2E: {5}" -f `
            $report.result, $report.totals.tests, $report.totals.passed,
            ($report.totals.failures + $report.totals.errors), $report.totals.skipped,
            $report.apiE2e.tests)
    }
}

exit $mavenExitCode
