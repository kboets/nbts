<#
.SYNOPSIS
    Updates the local nbts app to the newest images on Docker Hub.

.DESCRIPTION
    Backs up both databases, downloads the api and frontend images, replaces the containers that changed and waits
    until the app answers. The databases keep running and keep their data.

.PARAMETER Version
    Runs this version instead of the default (NBTS_VERSION in .env, or latest), e.g. to go back to an older one.

.PARAMETER SkipBackup
    Updates without making a backup first.

.EXAMPLE
    .\update.ps1

.EXAMPLE
    .\update.ps1 -Version 1.0.0
#>
param(
    [ValidatePattern('^(latest|\d+\.\d+\.\d+)$')]
    [string] $Version,
    [switch] $SkipBackup,
    [string] $ApiUrl = 'http://localhost:8090/nbts',
    [string] $FrontendUrl = 'http://localhost:81',
    [int] $TimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
$composeFile = Join-Path $PSScriptRoot 'docker-compose.yml'
$backupRoot = Join-Path $PSScriptRoot 'backups'
$backupsToKeep = 5

function Write-Step([string] $message) {
    Write-Host "==> $message" -ForegroundColor Cyan
}

# Runs docker compose for this project and stops the script when it fails.
function Invoke-Compose {
    # docker writes its progress to stderr: that is not an error
    $ErrorActionPreference = 'Continue'
    & docker compose -f $composeFile @args
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose $($args[0]) failed (exit code $LASTEXITCODE)"
    }
}

# The version the app reports, or $null when it does not answer.
function Get-AppVersion([string] $baseUrl) {
    try {
        return (Invoke-RestMethod -Uri "$baseUrl/api/currentVersion" -TimeoutSec 5).mavenVersion
    } catch {
        return $null
    }
}

# The ids of the images that the api and frontend containers run on.
function Get-RunningImages {
    foreach ($service in 'api', 'frontend') {
        $container = Invoke-Compose ps -q $service
        if ($container) {
            & docker inspect --format '{{.Image}}' $container
        }
    }
}

function Backup-Databases {
    $target = Join-Path $backupRoot (Get-Date -Format 'yyyyMMdd-HHmmss')
    New-Item -ItemType Directory -Path $target -Force | Out-Null

    # dump inside the containers and copy the files: PowerShell would damage binary output in a pipe
    Invoke-Compose exec -T db sh -c 'pg_dump -U $POSTGRES_USER -Fc -f /tmp/nbts-backup.dump nbts'
    Invoke-Compose cp db:/tmp/nbts-backup.dump (Join-Path $target 'postgres.dump')
    Invoke-Compose exec -T db rm /tmp/nbts-backup.dump

    Invoke-Compose exec -T mongo sh -c 'mongodump --quiet -u $MONGO_INITDB_ROOT_USERNAME -p $MONGO_INITDB_ROOT_PASSWORD --authenticationDatabase admin --db nbts --gzip --archive=/tmp/nbts-backup.archive.gz'
    Invoke-Compose cp mongo:/tmp/nbts-backup.archive.gz (Join-Path $target 'mongo.archive.gz')
    Invoke-Compose exec -T mongo rm /tmp/nbts-backup.archive.gz

    foreach ($file in 'postgres.dump', 'mongo.archive.gz') {
        if ((Get-Item (Join-Path $target $file)).Length -eq 0) {
            throw "The backup $file is empty"
        }
    }
    Write-Host "Backup: $target"

    # only folders named by this script are cleaned up
    Get-ChildItem $backupRoot -Directory |
        Where-Object { $_.Name -match '^\d{8}-\d{6}$' } |
        Sort-Object Name -Descending |
        Select-Object -Skip $backupsToKeep |
        Remove-Item -Recurse -Force
}

# Waits until the api is healthy and also reachable through the frontend.
function Wait-ForApp {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $health = Invoke-RestMethod -Uri "$ApiUrl/actuator/health" -TimeoutSec 5
            if ($health.status -eq 'UP' -and (Get-AppVersion "$FrontendUrl/nbts")) {
                return $true
            }
        } catch {
            # not started yet
        }
        Start-Sleep -Seconds 2
    }
    return $false
}

$previousSetting = $env:NBTS_VERSION
try {
    if ($Version) {
        $env:NBTS_VERSION = $Version
    }

    & docker info --format '{{.ServerVersion}}' | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Docker is not running. Start Docker Desktop and try again.'
    }

    $versionBefore = Get-AppVersion $ApiUrl
    $imagesBefore = @(Get-RunningImages)
    if ($versionBefore) {
        Write-Host "Running now: $versionBefore"
    }

    if (-not $SkipBackup) {
        Write-Step 'Backing up the databases'
        Invoke-Compose up -d --no-recreate --wait db mongo
        Backup-Databases
    }

    Write-Step 'Downloading the images'
    Invoke-Compose pull api frontend

    Write-Step 'Replacing the containers that changed'
    Invoke-Compose up -d --no-build api frontend

    Write-Step 'Waiting until the app answers'
    if (-not (Wait-ForApp)) {
        Invoke-Compose logs --tail 40 api
        if ($versionBefore) {
            Write-Host "To go back: .\update.ps1 -Version $versionBefore" -ForegroundColor Yellow
        }
        throw "The app did not answer within $TimeoutSeconds seconds; the last log lines are above"
    }

    # remove the replaced images that docker did not clean up itself; images with a tag stay, to go back to
    $imagesNow = @(Get-RunningImages)
    $untagged = @(& docker images --quiet --no-trunc --filter dangling=true)
    foreach ($image in $imagesBefore | Where-Object { $_ -notin $imagesNow } | Select-Object -Unique) {
        if ($untagged -contains $image) {
            & docker image rm $image | Out-Null
        }
    }

    $versionNow = Get-AppVersion $ApiUrl
    if ($versionBefore -and $versionBefore -eq $versionNow) {
        Write-Host "Done: version $versionNow is running (no version change)" -ForegroundColor Green
    } else {
        Write-Host "Done: version $versionNow is running" -ForegroundColor Green
    }
    Write-Host $FrontendUrl
} catch {
    Write-Host "Update failed: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
} finally {
    $env:NBTS_VERSION = $previousSetting
}
