param(
    [ValidateSet('Start', 'Stop', 'Status')][string]$Action = 'Start',
    [string]$PostgresBin
)
$ErrorActionPreference = 'Stop'
$workspace = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$runtime = Join-Path $workspace 'output/uc40-migration-check'
$pgData = Join-Path $runtime 'pgdata'
if (-not $PostgresBin) {
    $bundled = Join-Path $workspace 'output/uc36-tests/runtime/pgsql/bin'
    if (Test-Path -LiteralPath (Join-Path $bundled 'pg_ctl.exe')) { $PostgresBin = $bundled }
    else { $PostgresBin = Split-Path (Get-Command pg_ctl.exe -ErrorAction Stop).Source -Parent }
}
$PostgresBin = (Resolve-Path -LiteralPath $PostgresBin).Path
$pgCtl = Join-Path $PostgresBin 'pg_ctl.exe'
if ($Action -ne 'Start') {
    if (-not (Test-Path -LiteralPath (Join-Path $pgData 'PG_VERSION'))) { throw 'Local database has not been initialized.' }
    if ($Action -eq 'Stop') { & $pgCtl -D $pgData -w stop } else { & $pgCtl -D $pgData status }
    exit $LASTEXITCODE
}
New-Item -ItemType Directory -Path $runtime -Force | Out-Null
if (-not (Test-Path -LiteralPath (Join-Path $pgData 'PG_VERSION'))) {
    # This cluster accepts only local development connections. No shared .env is read.
    & (Join-Path $PostgresBin 'initdb.exe') -D $pgData -U uc40_test --auth=trust --encoding=UTF8 --locale=C
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL initialization failed.' }
}
& $pgCtl -D $pgData status *> $null
if ($LASTEXITCODE -ne 0) {
    $connection = New-Object System.Net.Sockets.TcpClient
    try {
        $attempt = $connection.ConnectAsync('127.0.0.1', 55440)
        try { $occupied = $attempt.Wait(1000) -and $connection.Connected } catch { $occupied = $false }
        if ($occupied) { throw 'Port 55440 belongs to another server. Stop that server or choose another local configuration.' }
    } finally { $connection.Dispose() }
    $pgLog = Join-Path $runtime 'postgres.log'
    $process = Start-Process -FilePath $pgCtl -ArgumentList @('-D', ('"' + $pgData + '"'), '-l', ('"' + $pgLog + '"'), '-o', '"-h 127.0.0.1 -p 55440"', '-w', 'start') -WindowStyle Hidden -PassThru
    # Start-Process -Wait waits for descendants as well, including the database.
    if (-not $process.WaitForExit(30000)) { throw 'PostgreSQL startup timed out. Check the local postgres.log.' }
    if ($process.ExitCode -ne 0) { throw 'PostgreSQL did not start. Check the local postgres.log.' }
}
$connectedDataDir = & (Join-Path $PostgresBin 'psql.exe') -h 127.0.0.1 -p 55440 -U uc40_test -d postgres -w -At -c 'show data_directory'
if ($LASTEXITCODE -ne 0 -or -not $connectedDataDir) { throw 'Could not identify the local server.' }
if (-not [string]::Equals([IO.Path]::GetFullPath($connectedDataDir.Trim()), [IO.Path]::GetFullPath($pgData), [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Port 55440 belongs to a different PostgreSQL cluster. No database was created.'
}
$exists = & (Join-Path $PostgresBin 'psql.exe') -h 127.0.0.1 -p 55440 -U uc40_test -d postgres -w -At -c "select 1 from pg_database where datname='rentops_uc40_local'"
if ($LASTEXITCODE -ne 0) { throw 'Could not check the local database.' }
if ($exists -ne '1') {
    & (Join-Path $PostgresBin 'createdb.exe') -h 127.0.0.1 -p 55440 -U uc40_test -w rentops_uc40_local
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the local database.' }
}
Write-Output 'Local PostgreSQL ready: 127.0.0.1:55440/rentops_uc40_local'
Write-Output 'Start RentOps with: mvn -Plocal spring-boot:run'
