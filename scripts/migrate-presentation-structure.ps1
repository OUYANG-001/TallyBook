# 将 presentation/ui 迁移为 auth / main / feature/*（递归移动子目录）

$ErrorActionPreference = "Stop"
$root = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
if (-not (Test-Path (Join-Path $root "app"))) { $root = Split-Path $PSScriptRoot -Parent }

$base = Join-Path $root "app\src\main\java\com\example\tallybook\presentation"

function Move-Tree($srcRel, $dstRel) {
    $src = Join-Path $base $srcRel
    $dst = Join-Path $base $dstRel
    if (-not (Test-Path $src)) { return }
    New-Item -ItemType Directory -Force -Path $dst | Out-Null
    Get-ChildItem $src -Recurse | ForEach-Object {
        $rel = $_.FullName.Substring($src.Length).TrimStart('\')
        $target = Join-Path $dst $rel
        if ($_.PSIsContainer) {
            New-Item -ItemType Directory -Force -Path $target | Out-Null
        } else {
            New-Item -ItemType Directory -Force -Path (Split-Path $target) | Out-Null
            Move-Item -Force $_.FullName $target
        }
    }
    Remove-Item -Recurse -Force $src -ErrorAction SilentlyContinue
}

# 示例：Move-Tree "ui\main" "main"
Write-Host "Use Move-Tree for each migration pair. See README migration log in docs/ARCHITECTURE.md"
