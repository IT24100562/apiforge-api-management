# APIForge automated MySQL logical backup.
#
# Runs mysqldump against the healthy Compose MySQL service using the container's own
# MYSQL_ROOT_PASSWORD and MYSQL_DATABASE environment variables. .env secrets are never
# read or printed on the host. The dump is written to a temp file inside the MySQL
# container, copied to the host, verified, and saved as a timestamped backup.
# The latest 7 timestamped backups are retained; database-backups/apiforge_db_backup.sql
# is never deleted.

[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$scriptRoot = Resolve-Path -Path $PSScriptRoot
$projectRoot = Resolve-Path -Path (Join-Path -Path $scriptRoot -ChildPath '..')
$backupDir = Join-Path -Path $projectRoot -ChildPath 'database-backups'

$hostTemp = $null
$containerTemp = $null
$pushed = $false

try {
    if (-not (Test-Path -Path $backupDir)) {
        New-Item -ItemType Directory -Path $backupDir -Force | Out-Null
    }

    Push-Location -Path $projectRoot | Out-Null
    $pushed = $true

    # Check Compose MySQL is running and healthy.
    $containerId = (& docker compose ps -q mysql 2>$null).Trim()
    if (-not $containerId) {
        throw 'MySQL service is not defined or not created in Docker Compose.'
    }

    $running = (& docker inspect --format '{{.State.Running}}' $containerId 2>$null).Trim()
    if ($running -ne 'True') {
        throw 'MySQL container is not running.'
    }

    $health = (& docker inspect --format '{{.State.Health.Status}}' $containerId 2>$null).Trim()
    if ($health -ne 'healthy') {
        throw "MySQL container is not healthy (current health: $health)."
    }

    $guid = [guid]::NewGuid().ToString('N')
    $timestamp = Get-Date -Format 'yyyyMMdd_HHmmss'
    $containerTemp = "/tmp/apiforge_db_dump_$guid.sql"
    $hostTemp = Join-Path -Path ([System.IO.Path]::GetTempPath()) -ChildPath ("apiforge_db_dump_$guid.sql")

    # Fail safely if the timestamped backup already exists (never overwrite).
    $finalName = "apiforge_db_$timestamp.sql"
    $finalPath = Join-Path -Path $backupDir -ChildPath $finalName
    if (Test-Path -Path $finalPath) {
        throw "Backup file already exists: $finalPath"
    }

    # Run mysqldump inside the container; SQL goes to a container temp file, never
    # to PowerShell stdout. The password is supplied via MYSQL_PWD from the
    # container's existing environment, never on the command line.
    $dumpCommand = 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump --single-transaction --routines --triggers --events --hex-blob --set-gtid-purged=OFF --databases "$MYSQL_DATABASE" -u root > '
    $dumpCommand += "'$containerTemp'"
    & docker compose exec -T mysql sh -c $dumpCommand
    if ($LASTEXITCODE -ne 0) {
        throw 'mysqldump failed inside the MySQL container.'
    }

    # Copy the SQL file from the container to a temporary host file.
    & docker compose cp "mysql:$containerTemp" $hostTemp
    if ($LASTEXITCODE -ne 0) {
        throw 'Failed to copy the dump file from the MySQL container.'
    }

    # Verify before finalizing: non-empty and contains the dump-completed marker.
    $fileInfo = Get-Item -Path $hostTemp
    if ($fileInfo.Length -eq 0) {
        throw 'Dump file is empty.'
    }

    $markerFound = Select-String -Path $hostTemp -Pattern '-- Dump completed on' -Quiet
    if (-not $markerFound) {
        throw 'Dump file is missing the "-- Dump completed on" marker.'
    }

    # Save as a verified timestamped backup (no overwrite).
    Move-Item -Path $hostTemp -Destination $finalPath

    # Retain latest 7 verified timestamped backups; never delete apiforge_db_backup.sql.
    # Only consider non-empty timestamped files that contain the dump-completed marker.
    $verifiedBackups = Get-ChildItem -Path $backupDir -File |
        Where-Object { $_.Name -match '^apiforge_db_\d{8}_\d{6}\.sql$' } |
        Where-Object { $_.Length -gt 0 } |
        Where-Object { Select-String -Path $_.FullName -Pattern '-- Dump completed on' -Quiet } |
        Sort-Object -Property LastWriteTime -Descending
    foreach ($oldBackup in ($verifiedBackups | Select-Object -Skip 7)) {
        Remove-Item -Path $oldBackup.FullName -Force
    }

    # Report final path, size, and SHA-256.
    $final = Get-Item -Path $finalPath
    $hash = Get-FileHash -Path $finalPath -Algorithm SHA256
    Write-Host "Backup saved: $finalPath"
    Write-Host "Size: $($final.Length) bytes"
    Write-Host "SHA-256: $($hash.Hash)"
}
catch {
    Write-Host "ERROR: $($_.Exception.Message)"
    exit 1
}
finally {
    # Container-temp cleanup runs first while we are still in the project root,
    # so `docker compose` resolves the Compose file. Best-effort; never mask error.
    if ($containerTemp) {
        & docker compose exec -T mysql rm -f $containerTemp 2>$null | Out-Null
    }

    # Restore the caller's original working directory, including on failure.
    if ($pushed) {
        Pop-Location
    }

    # Host temp cleanup needs no project root. Best-effort; never mask error.
    if ($hostTemp -and (Test-Path -Path $hostTemp)) {
        Remove-Item -Path $hostTemp -Force -ErrorAction SilentlyContinue
    }
}
