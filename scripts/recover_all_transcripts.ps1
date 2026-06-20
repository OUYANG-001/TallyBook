$ErrorActionPreference = "Stop"
$transcriptRoot = "C:\Users\33107\.cursor\projects\c-AndroidStudioProject-TallyBook\agent-transcripts"
$outDir = "C:\AndroidStudioProject\TallyBook\scripts\recovered"
$targets = @(
    "HomeFragment.kt", "HomeViewModel.kt",
    "BillFragment.kt", "BillViewModel.kt",
    "AddFragment.kt", "AddViewModel.kt",
    "MineFragment.kt", "MineViewModel.kt",
    "FeatureAdapter.kt", "SettingAdapter.kt",
    "PieCategoryChartView.kt", "LineTrendChartView.kt", "MonthCompareBarChartView.kt"
)

New-Item -ItemType Directory -Force -Path $outDir | Out-Null

# Virtual file store keyed by basename
$files = @{}

function Get-BasenameFromPath($path) {
    if ($path -match '[\\/]') { return Split-Path $path -Leaf }
    return $path
}

function Is-TargetFile($path) {
    $base = Get-BasenameFromPath $path
    return $targets -contains $base
}

function Apply-UnifiedHunk($content, $hunkLines) {
    # Parse @@ line for context
    $oldLines = @()
    $newLines = @()
    foreach ($line in $hunkLines) {
        if ($line.StartsWith("-")) { $oldLines += $line.Substring(1) }
        elseif ($line.StartsWith("+")) { $newLines += $line.Substring(1) }
        elseif ($line.StartsWith(" ")) {
            $oldLines += $line.Substring(1)
            $newLines += $line.Substring(1)
        }
    }
    $oldBlock = ($oldLines -join "`n")
    if ($content.Contains($oldBlock)) {
        return $content.Replace($oldBlock, ($newLines -join "`n"))
    }
    # Try line-by-line fuzzy match
    $contentLines = $content -split "`n"
    $firstOld = $oldLines[0]
    for ($i = 0; $i -lt $contentLines.Length; $i++) {
        if ($contentLines[$i] -eq $firstOld) {
            $match = $true
            for ($j = 0; $j -lt $oldLines.Length; $j++) {
                if ($i + $j -ge $contentLines.Length -or $contentLines[$i + $j] -ne $oldLines[$j]) {
                    $match = $false; break
                }
            }
            if ($match) {
                $before = $contentLines[0..($i-1)]
                $after = $contentLines[($i + $oldLines.Length)..($contentLines.Length-1)]
                $result = @()
                if ($before) { $result += $before }
                $result += $newLines
                if ($after) { $result += $after }
                return ($result -join "`n")
            }
        }
    }
    Write-Host "WARN: hunk not applied for block starting: $firstOld"
    return $content
}

function Apply-Patch($patchText) {
    $lines = $patchText -split "`n"
    $i = 0
    while ($i -lt $lines.Length) {
        $line = $lines[$i]
        if ($line -match '^\*\*\* (Add File|Update File): (.+)$') {
            $op = $matches[1]
            $path = $matches[2].Trim()
            $base = Get-BasenameFromPath $path
            if (-not (Is-TargetFile $path)) { $i++; continue }

            $i++
            if ($op -eq "Add File") {
                $addLines = @()
                while ($i -lt $lines.Length -and $lines[$i] -notmatch '^\*\*\*') {
                    if ($lines[$i].StartsWith("+")) {
                        $addLines += $lines[$i].Substring(1)
                    }
                    $i++
                }
                $files[$base] = ($addLines -join "`n")
                Write-Host "Add File: $base"
                continue
            }

            # Update File
            $hunkLines = @()
            while ($i -lt $lines.Length -and $lines[$i] -notmatch '^\*\*\*') {
                $l = $lines[$i]
                if ($l.StartsWith("@@")) {
                    if ($hunkLines.Count -gt 0) {
                        if ($files.ContainsKey($base)) {
                            $files[$base] = Apply-UnifiedHunk $files[$base] $hunkLines
                        }
                        $hunkLines = @()
                    }
                } elseif ($l.StartsWith("-") -or $l.StartsWith("+") -or $l.StartsWith(" ")) {
                    $hunkLines += $l
                }
                $i++
            }
            if ($hunkLines.Count -gt 0 -and $files.ContainsKey($base)) {
                $files[$base] = Apply-UnifiedHunk $files[$base] $hunkLines
            }
            Write-Host "Update File: $base"
            continue
        }
        $i++
    }
}

# Process all jsonl files in chronological order
$jsonlFiles = Get-ChildItem $transcriptRoot -Recurse -Filter "*.jsonl" | Sort-Object FullName
foreach ($jsonl in $jsonlFiles) {
    $lineNum = 0
    Get-Content $jsonl.FullName -Encoding UTF8 | ForEach-Object {
        $lineNum++
        if ($_ -notmatch 'tool_use') { return }
        try { $obj = $_ | ConvertFrom-Json } catch { return }
        $content = $obj.message.content
        if ($null -eq $content) { return }
        foreach ($item in $content) {
            if ($item.type -ne "tool_use") { continue }
            $name = $item.name
            $inp = $item.input
            if ($null -eq $inp) { continue }

            if ($name -eq "Write") {
                $p = $inp.path
                if ($null -eq $p -or -not (Is-TargetFile $p)) { continue }
                $base = Get-BasenameFromPath $p
                $files[$base] = $inp.contents
                Write-Host "$($jsonl.Name):$lineNum Write $base"
            }
            elseif ($name -eq "StrReplace") {
                $p = $inp.path
                if ($null -eq $p -or -not (Is-TargetFile $p)) { continue }
                $base = Get-BasenameFromPath $p
                if ($files.ContainsKey($base)) {
                    $old = $inp.old_string
                    $new = $inp.new_string
                    if ($files[$base].Contains($old)) {
                        $files[$base] = $files[$base].Replace($old, $new)
                        Write-Host "$($jsonl.Name):$lineNum StrReplace $base"
                    }
                }
            }
            elseif ($name -eq "ApplyPatch") {
                $patch = $inp
                if ($patch -match 'HomeFragment|BillFragment|MineFragment|AddFragment|PieCategory|LineTrend|MonthCompare|FeatureAdapter|SettingAdapter|MineViewModel|HomeViewModel') {
                    Apply-Patch $patch
                    Write-Host "$($jsonl.Name):$lineNum ApplyPatch"
                }
            }
        }
    }
}

foreach ($key in $files.Keys) {
    $outPath = Join-Path $outDir $key
    [System.IO.File]::WriteAllText($outPath, $files[$key], [System.Text.UTF8Encoding]::new($false))
    Write-Host "Saved $key ($($files[$key].Length) chars)"
}

Write-Host "Total: $($files.Keys.Count) files"
