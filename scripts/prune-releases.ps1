param(
    [int]$Keep = 5
)

$ErrorActionPreference = "Stop"

$allReleases = gh release list --limit 100 --json tagName,createdAt | ConvertFrom-Json
# Only prune versioned app releases; preserve asset pack tags such as kanana-pack-v1
$releases = @($allReleases | Where-Object { $_.tagName -match '^v\d+\.\d+\.\d+-debug$' })
if (-not $releases -or $releases.Count -le $Keep) {
    Write-Output "Retained releases ($($releases.Count)/$Keep): no pruning needed."
    exit 0
}

$sorted = $releases | Sort-Object -Property createdAt -Descending
$toKeep = $sorted | Select-Object -First $Keep
$toDelete = $sorted | Select-Object -Skip $Keep

foreach ($rel in $toDelete) {
    Write-Output "Deleting old release: $($rel.tagName)"
    gh release delete $rel.tagName --cleanup-tag --yes | Out-Null
}

git fetch --prune --prune-tags origin | Out-Null
Write-Output "Retained releases ($($toKeep.Count)/$Keep): $(($toKeep | ForEach-Object { $_.tagName }) -join ', ')"
