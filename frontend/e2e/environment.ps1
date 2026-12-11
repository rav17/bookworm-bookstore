param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('start', 'stop')]
    [string] $Action,

    [Parameter(Mandatory = $false)]
    [ValidatePattern('^[a-f0-9]{32}$')]
    [string] $RunId
)

$ErrorActionPreference = 'Stop'
$stateDirectory = Join-Path $PSScriptRoot '.state'
$statePath = Join-Path $stateDirectory 'run.json'

function Stop-RunResources {
    param(
        [int] $BackendPid = 0,
        [string] $ContainerName
    )

    # PowerShell unwraps nullable values, so a positive PID (not .HasValue) marks a started backend.
    if ($BackendPid -gt 0) {
        $backend = Get-Process -Id $BackendPid -ErrorAction SilentlyContinue
        $details = Get-CimInstance Win32_Process -Filter "ProcessId = $BackendPid"
        if ($null -ne $backend -and $null -ne $details) {
            if ($details.Name -ne 'java.exe' -or $details.CommandLine -notmatch 'bookworm-backend[^\\/]*\.jar') {
                throw "PID $BackendPid is not the run-owned backend; refusing to stop it."
            }
            Stop-Process -Id $BackendPid
            # A killed process can stay listed while handles to it are open, so wait on its exit state.
            if (-not $backend.WaitForExit(30000)) {
                Stop-Process -Id $BackendPid -Force
                if (-not $backend.WaitForExit(15000)) {
                    throw "Backend PID $BackendPid did not stop."
                }
            }
        }
    }

    if (-not [string]::IsNullOrWhiteSpace($ContainerName)) {
        & podman container exists $ContainerName
        if ($LASTEXITCODE -eq 0) {
            & podman stop --time 10 $ContainerName | Out-Null
            if ($LASTEXITCODE -ne 0) {
                throw "Could not stop the run-owned PostgreSQL container '$ContainerName'."
            }
            & podman rm $ContainerName | Out-Null
            if ($LASTEXITCODE -ne 0) {
                throw "Could not remove the run-owned PostgreSQL container '$ContainerName'."
            }
        }
    }
}

if ($Action -eq 'stop') {
    if (-not (Test-Path -LiteralPath $statePath)) {
        Write-Output 'No active E2E environment state was found.'
        exit 0
    }

    $state = Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json
    if ($state.RunId -notmatch '^[a-f0-9]{32}$' -or
        $state.ContainerName -ne "bw-e2e-$($state.RunId)") {
        throw 'E2E state does not identify a run-owned container; refusing cleanup.'
    }

    Stop-RunResources -BackendPid $state.BackendPid -ContainerName $state.ContainerName
    Remove-Item -LiteralPath $statePath
    Write-Output "Stopped backend PID $($state.BackendPid) and removed the isolated PostgreSQL container."
    exit 0
}

if ([string]::IsNullOrWhiteSpace($RunId)) {
    throw 'A generated run ID is required for startup.'
}
if (Test-Path -LiteralPath $statePath) {
    throw "An E2E state file already exists at '$statePath'; inspect and stop that exact run before starting another."
}

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$backendRoot = Join-Path $repoRoot 'backend'
$databaseName = 'bw_e2e_' + $RunId.Substring(0, 16)
$containerName = "bw-e2e-$RunId"
$databaseUser = 'bookworm_app'
$databasePassword = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
$backendPid = $null
$containerStarted = $false

try {
    $podman = Get-Command podman -ErrorAction Stop
    & $podman.Source info | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Podman is unavailable. Start the repository-supported Podman machine before running E2E tests.'
    }

    $listeners = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue
    if ($listeners) {
        throw 'Port 8080 is already in use; refusing to attach E2E tests to an existing backend.'
    }

    New-Item -ItemType Directory -Path $stateDirectory -Force | Out-Null
    & $podman.Source run --detach --name $containerName `
        --env "POSTGRES_DB=$databaseName" `
        --env "POSTGRES_USER=$databaseUser" `
        --env "POSTGRES_PASSWORD=$databasePassword" `
        --publish '127.0.0.1::5432' `
        'postgres:18' | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Podman could not create the run-owned PostgreSQL 18 container.'
    }
    $containerStarted = $true

    $publishedPort = (& $podman.Source port $containerName '5432/tcp' | Select-Object -First 1)
    if ($LASTEXITCODE -ne 0 -or $publishedPort -notmatch '127\.0\.0\.1:(\d+)$') {
        throw 'Could not resolve the isolated PostgreSQL container port.'
    }
    $databasePort = [int] $Matches[1]

    $databaseReady = $false
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        & $podman.Source exec $containerName pg_isready -U $databaseUser -d $databaseName | Out-Null
        if ($LASTEXITCODE -eq 0) {
            $databaseReady = $true
            break
        }
        Start-Sleep -Seconds 1
    }
    if (-not $databaseReady) {
        throw 'The isolated PostgreSQL 18 container did not become ready within 60 seconds.'
    }

    Push-Location $backendRoot
    try {
        & (Join-Path $backendRoot 'mvnw.cmd') -B -ntp '-DskipTests' package
        if ($LASTEXITCODE -ne 0) {
            throw 'The backend package build failed; see Maven output above.'
        }
    } finally {
        Pop-Location
    }

    $jars = @(Get-ChildItem -LiteralPath (Join-Path $backendRoot 'target') -Filter 'bookworm-backend*.jar' -File |
        Where-Object { $_.Name -notlike '*.original' })
    if ($jars.Count -ne 1) {
        throw "Expected one executable backend JAR, found $($jars.Count)."
    }

    $stdoutPath = Join-Path $env:TEMP "bookworm-e2e-$RunId-stdout.log"
    $stderrPath = Join-Path $env:TEMP "bookworm-e2e-$RunId-stderr.log"
    $env:BOOKWORM_DB_URL = "jdbc:postgresql://127.0.0.1:${databasePort}/${databaseName}?connectTimeout=3&tcpKeepAlive=true"
    $env:BOOKWORM_DB_USER = $databaseUser
    $env:BOOKWORM_DB_PASSWORD = $databasePassword
    $env:SERVER_PORT = '8080'
    # The disposable run is served over loopback HTTP, so the session cookie cannot require HTTPS.
    $env:BOOKWORM_SESSION_COOKIE_SECURE = 'false'
    # Return requests fail closed without operator-approved instructions; this value exists only in the run-owned backend.
    $env:BOOKWORM_SHIPPING_RETURNINSTRUCTIONS = 'E2E run-owned return desk: pack the item securely and await collection.'
    $java = (Get-Command java -ErrorAction Stop).Source
    $backend = Start-Process -FilePath $java `
        -ArgumentList @('-jar', ('"{0}"' -f $jars[0].FullName)) `
        -WorkingDirectory $backendRoot `
        -RedirectStandardOutput $stdoutPath `
        -RedirectStandardError $stderrPath `
        -PassThru
    $backendPid = $backend.Id

    $deadline = [DateTime]::UtcNow.AddMinutes(3)
    $backendReady = $false
    while ([DateTime]::UtcNow -lt $deadline) {
        if (-not (Get-Process -Id $backendPid -ErrorAction SilentlyContinue)) {
            throw "Backend PID $backendPid exited during startup; inspect '$stdoutPath' and '$stderrPath'."
        }
        try {
            $response = Invoke-WebRequest -Uri 'http://127.0.0.1:8080/api/v1/health' -TimeoutSec 2 -UseBasicParsing
            if ($response.StatusCode -eq 200) {
                $backendReady = $true
                break
            }
        } catch {
            Start-Sleep -Seconds 2
        }
    }
    if (-not $backendReady) {
        throw "Backend readiness timed out; inspect '$stdoutPath' and '$stderrPath'."
    }

    # Migrations have run once the backend is healthy. Add an entitlement-only title to this run's
    # database only; IDs must match `restrictedBook` in e2e/fixtures.ts.
    $restrictedFixtureSql = @'
INSERT INTO book (id, title, description, language_code, publisher_id, access_policy)
VALUES ('4e2e0000-0000-4000-8000-000000000001', 'E2E Restricted Edition',
        'An entitlement-only title used to verify that restricted books are concealed.', 'en',
        '20000000-0000-0000-0000-000000000001', 'ENTITLEMENT_ONLY');
INSERT INTO book_stock (book_id, available_quantity)
VALUES ('4e2e0000-0000-4000-8000-000000000001', 5);
INSERT INTO book_format (id, book_id, format_code, price_amount, currency_code)
VALUES ('4e2e0000-0000-4000-8000-000000000002', '4e2e0000-0000-4000-8000-000000000001', 'PAPERBACK', 299.00, 'INR');
INSERT INTO book_author (book_id, author_id, display_order)
VALUES ('4e2e0000-0000-4000-8000-000000000001', '30000000-0000-0000-0000-000000000001', 0);
'@
    $restrictedFixtureSql | & $podman.Source exec --interactive $containerName `
        psql --quiet --no-psqlrc --set ON_ERROR_STOP=1 --username $databaseUser --dbname $databaseName | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Could not add the restricted-book fixture to the isolated database.'
    }
    # Both restricted and missing IDs return 404, so prove the fixture exists rather than trusting stdin.
    $restrictedCount = & $podman.Source exec $containerName psql --no-psqlrc --tuples-only --no-align `
        --username $databaseUser --dbname $databaseName `
        --command "SELECT count(*) FROM book WHERE id = '4e2e0000-0000-4000-8000-000000000001' AND access_policy = 'ENTITLEMENT_ONLY'"
    if ($LASTEXITCODE -ne 0 -or "$restrictedCount".Trim() -ne '1') {
        throw 'The restricted-book fixture was not found in the isolated database after insertion.'
    }

    $zeroPayableFixtureSql = @'
INSERT INTO book (id, title, description, language_code, publisher_id, access_policy)
VALUES ('4e2e0000-0000-4000-8000-000000000003', 'E2E Zero Payable Book',
        'A public zero-price ebook used to verify checkout without payment credentials.', 'en',
        '20000000-0000-0000-0000-000000000001', 'PUBLIC');
INSERT INTO book_stock (book_id, available_quantity)
VALUES ('4e2e0000-0000-4000-8000-000000000003', 5);
INSERT INTO book_format (id, book_id, format_code, price_amount, currency_code, delivery_class)
VALUES ('4e2e0000-0000-4000-8000-000000000004', '4e2e0000-0000-4000-8000-000000000003', 'EBOOK', 0.00, 'INR', 'DIGITAL');
'@
    $zeroPayableFixtureSql | & $podman.Source exec --interactive $containerName `
        psql --quiet --no-psqlrc --set ON_ERROR_STOP=1 --username $databaseUser --dbname $databaseName | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Could not add the zero-payable fixture to the isolated database.'
    }
    $zeroPayableCount = & $podman.Source exec $containerName psql --no-psqlrc --tuples-only --no-align `
        --username $databaseUser --dbname $databaseName `
        --command "SELECT count(*) FROM book_format WHERE id = '4e2e0000-0000-4000-8000-000000000004' AND price_amount = 0"
    if ($LASTEXITCODE -ne 0 -or "$zeroPayableCount".Trim() -ne '1') {
        throw 'The zero-payable format fixture was not found in the isolated database after insertion.'
    }

    # Keep the merge regression independent of catalogue inventory changed by checkout journeys.
    # IDs must match `lowStockBook` in e2e/fixtures.ts.
    $lowStockFixtureSql = @'
INSERT INTO book (id, title, description, language_code, publisher_id, access_policy)
VALUES ('4e2e0000-0000-4000-8000-000000000005', 'E2E Low-Stock Merge Book',
        'A public low-stock title used to verify unavailable merged basket quantities.', 'en',
        '20000000-0000-0000-0000-000000000001', 'PUBLIC');
INSERT INTO book_stock (book_id, available_quantity)
VALUES ('4e2e0000-0000-4000-8000-000000000005', 12);
INSERT INTO book_format (id, book_id, format_code, price_amount, currency_code)
VALUES ('4e2e0000-0000-4000-8000-000000000006', '4e2e0000-0000-4000-8000-000000000005', 'PAPERBACK', 299.00, 'INR');
INSERT INTO book_author (book_id, author_id, display_order)
VALUES ('4e2e0000-0000-4000-8000-000000000005', '30000000-0000-0000-0000-000000000001', 0);
'@
    $lowStockFixtureSql | & $podman.Source exec --interactive $containerName `
        psql --quiet --no-psqlrc --set ON_ERROR_STOP=1 --username $databaseUser --dbname $databaseName | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Could not add the low-stock merge fixture to the isolated database.'
    }
    $lowStockCount = & $podman.Source exec $containerName psql --no-psqlrc --tuples-only --no-align `
        --username $databaseUser --dbname $databaseName `
        --command "SELECT count(*) FROM book_format WHERE id = '4e2e0000-0000-4000-8000-000000000006' AND book_id = '4e2e0000-0000-4000-8000-000000000005' AND format_code = 'PAPERBACK'"
    if ($LASTEXITCODE -ne 0 -or "$lowStockCount".Trim() -ne '1') {
        throw 'The low-stock merge format was not found in the isolated database after insertion.'
    }

    # Lifecycle setup places several orders and Playwright reruns beforeAll after a worker restart,
    # so it must not consume shared catalogue stock. IDs must match `lifecycleBook` in e2e/fixtures.ts.
    $lifecycleFixtureSql = @'
INSERT INTO book (id, title, description, language_code, publisher_id, access_policy)
VALUES ('4e2e0000-0000-4000-8000-000000000007', 'E2E Lifecycle Edition',
        'A public title with digital and physical formats used to verify customer order lifecycle journeys.', 'en',
        '20000000-0000-0000-0000-000000000001', 'PUBLIC');
INSERT INTO book_stock (book_id, available_quantity)
VALUES ('4e2e0000-0000-4000-8000-000000000007', 500);
INSERT INTO book_format (id, book_id, format_code, price_amount, currency_code, delivery_class)
VALUES ('4e2e0000-0000-4000-8000-000000000008', '4e2e0000-0000-4000-8000-000000000007', 'EBOOK', 149.00, 'INR', 'DIGITAL'),
       ('4e2e0000-0000-4000-8000-000000000009', '4e2e0000-0000-4000-8000-000000000007', 'PAPERBACK', 299.00, 'INR', 'PHYSICAL');
INSERT INTO book_author (book_id, author_id, display_order)
VALUES ('4e2e0000-0000-4000-8000-000000000007', '30000000-0000-0000-0000-000000000001', 0);
'@
    $lifecycleFixtureSql | & $podman.Source exec --interactive $containerName `
        psql --quiet --no-psqlrc --set ON_ERROR_STOP=1 --username $databaseUser --dbname $databaseName | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Could not add the order-lifecycle fixture to the isolated database.'
    }
    $lifecycleCount = & $podman.Source exec $containerName psql --no-psqlrc --tuples-only --no-align `
        --username $databaseUser --dbname $databaseName `
        --command "SELECT count(*) FROM book_format WHERE book_id = '4e2e0000-0000-4000-8000-000000000007' AND delivery_class IN ('DIGITAL', 'PHYSICAL')"
    if ($LASTEXITCODE -ne 0 -or "$lifecycleCount".Trim() -ne '2') {
        throw 'The order-lifecycle formats were not found in the isolated database after insertion.'
    }

    [ordered]@{
        RunId = $RunId
        ContainerName = $containerName
        BackendPid = $backendPid
        StdoutPath = $stdoutPath
        StderrPath = $stderrPath
    } | ConvertTo-Json | Set-Content -LiteralPath $statePath -Encoding UTF8
    Write-Output "E2E environment ready for run $RunId."
} catch {
    if ($backendPid -or $containerStarted) {
        Stop-RunResources -BackendPid $backendPid -ContainerName $(if ($containerStarted) { $containerName } else { $null })
    }
    throw
}
