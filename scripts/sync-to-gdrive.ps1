param(
    [string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot),
    [string]$ApkPath = ""
)

$ErrorActionPreference = "Stop"

$foldersPath = Join-Path $ProjectRoot "scripts\gdrive-folders.json"
$folders = Get-Content -Raw -Encoding UTF8 $foldersPath | ConvertFrom-Json

function Get-DriveFolderIndex {
    param([string]$FolderId)
    $map = @{}
    $lines = gdrive readonly ls $FolderId --max 200
    foreach ($line in $lines) {
        if ($line -match '^([A-Za-z0-9_-]{20,})\s{2,}(.+?)\s{2,}(?:application|text|folder|image|video|audio|binary)') {
            $id = $Matches[1].Trim()
            $name = $Matches[2].Trim()
            $map[$name] = $id
        }
    }
    return $map
}

function Sync-FileToDrive {
    param(
        [string]$LocalPath,
        [string]$ParentFolderId,
        [hashtable]$ExistingMap
    )
    $name = Split-Path -Leaf $LocalPath
    if ($ExistingMap.ContainsKey($name)) {
        $existingId = $ExistingMap[$name]
        Write-Output "Updating $name ($existingId)..."
        gdrive mutate update $existingId $LocalPath | Out-Null
    } else {
        Write-Output "Uploading $name..."
        gdrive mutate upload $LocalPath --parent $ParentFolderId | Out-Null
    }
    Start-Sleep -Milliseconds 1200
}

$malNoteIndex = Get-DriveFolderIndex $folders.malNote
Start-Sleep -Milliseconds 800
$docsIndex = Get-DriveFolderIndex $folders.docs
Start-Sleep -Milliseconds 800
$ticketsIndex = Get-DriveFolderIndex $folders.tickets
Start-Sleep -Milliseconds 800

# Root docs
foreach ($doc in @("DESIGN.md", "GLOSSARY.md", "SPEC.md", "CODEBASE_MAP.md")) {
    $full = Join-Path $ProjectRoot $doc
    if (Test-Path $full) {
        Sync-FileToDrive -LocalPath $full -ParentFolderId $folders.malNote -ExistingMap $malNoteIndex
    }
}

# ADRs inside docs/
$adrDir = Join-Path $ProjectRoot "docs\adr"
if (Test-Path $adrDir) {
    Get-ChildItem -Path $adrDir -Filter "*.md" | Sort-Object Name | ForEach-Object {
        Sync-FileToDrive -LocalPath $_.FullName -ParentFolderId $folders.docs -ExistingMap $docsIndex
    }
}

# Tickets inside tickets/
$ticketsDir = Join-Path $ProjectRoot "tickets"
if (Test-Path $ticketsDir) {
    Get-ChildItem -Path $ticketsDir -Filter "*.md" | Sort-Object Name | ForEach-Object {
        Sync-FileToDrive -LocalPath $_.FullName -ParentFolderId $folders.tickets -ExistingMap $ticketsIndex
    }
}

# Optional APK upload into releases/
if ($ApkPath -and (Test-Path $ApkPath)) {
    $releasesIndex = Get-DriveFolderIndex $folders.releases
    Start-Sleep -Milliseconds 800
    Sync-FileToDrive -LocalPath $ApkPath -ParentFolderId $folders.releases -ExistingMap $releasesIndex
}

Write-Output "Google Drive sync completed for Project/MalNote ($($folders.malNote))"
