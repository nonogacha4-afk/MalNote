param(
    [string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = "Stop"

$gradleFile = Join-Path $ProjectRoot "app\build.gradle.kts"
$gradleText = Get-Content -Raw -Encoding UTF8 $gradleFile
$versionName = if ($gradleText -match 'versionName\s*=\s*"([^"]+)"') { $Matches[1] } else { "0.1.0" }
$versionCode = if ($gradleText -match 'versionCode\s*=\s*(\d+)') { $Matches[1] } else { "1" }

function Get-KotlinSummary {
    param([string]$FilePath)
    $lines = Get-Content -Encoding UTF8 $FilePath
    $symbols = New-Object System.Collections.Generic.List[string]
    for ($i = 0; $i -lt $lines.Count; $i++) {
        $line = $lines[$i]
        if ($line -match '^\s*(?:internal\s+|private\s+|public\s+|open\s+|data\s+|sealed\s+|enum\s+)?(?:class|interface|object|fun)\s+([A-Za-z_][A-Za-z0-9_]*)') {
            $name = $Matches[1]
            $symbols.Add("${name}(L$($i + 1))")
        }
    }
    $rel = $FilePath.Substring($ProjectRoot.Length + 1).Replace('\', '/')
    $symText = if ($symbols.Count -gt 0) { " - " + ($symbols -join ", ") } else { "" }
    return "- ``$rel`` ($($lines.Count) L)$symText"
}

$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine("# CODEBASE_MAP.md — 말노트 (MalNote Android)")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("> Auto-indexed Line Map (``v$versionName``, ``versionCode = $versionCode``). Refresh after edits with:")
[void]$sb.AppendLine("> ``powershell -ExecutionPolicy Bypass -File scripts/update-map.ps1``")
[void]$sb.AppendLine("")
[void]$sb.AppendLine("## Docs, Config & Scripts")
[void]$sb.AppendLine("- ``DESIGN.md`` — Apple Design System tokens, springs, translucent dock, optical typography")
[void]$sb.AppendLine("- ``GLOSSARY.md`` — Shared domain vocabulary")
[void]$sb.AppendLine("- ``SPEC.md`` — Full v1.0 specification & 4-seam testing contract")
[void]$sb.AppendLine("- ``docs/adr/`` — Architecture Decision Records (ADR-0001)")
[void]$sb.AppendLine("- ``tickets/`` — Tracer-bullet vertical slice tickets (01..07)")
[void]$sb.AppendLine("- ``scripts/gdrive-folders.json`` — Google Drive ``Project/MalNote`` folder IDs")
[void]$sb.AppendLine("- ``scripts/sync-to-gdrive.ps1`` — Sync docs, tickets, map, and optional APK to Google Drive")
[void]$sb.AppendLine("")

$mainKt = Get-ChildItem -Path (Join-Path $ProjectRoot "app\src\main\java") -Recurse -Filter "*.kt" | Sort-Object FullName
[void]$sb.AppendLine("## App Sources")
foreach ($f in $mainKt) {
    [void]$sb.AppendLine((Get-KotlinSummary $f.FullName))
}
[void]$sb.AppendLine("")

$testDir = Join-Path $ProjectRoot "app\src\test\java"
if (Test-Path $testDir) {
    $testKt = Get-ChildItem -Path $testDir -Recurse -Filter "*.kt" | Sort-Object FullName
    [void]$sb.AppendLine("## Unit Tests")
    foreach ($f in $testKt) {
        [void]$sb.AppendLine((Get-KotlinSummary $f.FullName))
    }
}

$outPath = Join-Path $ProjectRoot "CODEBASE_MAP.md"
Set-Content -Path $outPath -Value $sb.ToString().TrimEnd() -Encoding UTF8
Write-Output "Updated $outPath (v$versionName, versionCode=$versionCode)"
