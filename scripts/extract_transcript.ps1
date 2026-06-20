$path = "C:\Users\33107\.cursor\projects\c-AndroidStudioProject-TallyBook\agent-transcripts\8e3071f2-87e3-4657-9446-ba15159ba80c\8e3071f2-87e3-4657-9446-ba15159ba80c.jsonl"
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

# Track latest content per file from Write and StrReplace
$fileContents = @{}

$i = 0
Get-Content $path -Encoding UTF8 | ForEach-Object {
    $i++
    if ($_ -notmatch '"tool_use"') { return }
    try {
        $obj = $_ | ConvertFrom-Json
    } catch { return }
    $content = $obj.message.content
    if ($null -eq $content) { return }
    foreach ($item in $content) {
        if ($item.type -ne "tool_use") { continue }
        $name = $item.name
        if ($name -ne "Write" -and $name -ne "StrReplace") { continue }
        $inp = $item.input
        $p = $inp.path
        if ($null -eq $p) { continue }
        $matched = $false
        foreach ($t in $targets) {
            if ($p -like "*$t") { $matched = $true; break }
        }
        if (-not $matched) { continue }
        $basename = Split-Path $p -Leaf
        if ($name -eq "Write") {
            $fileContents[$basename] = $inp.contents
            Write-Host "Write line $i : $basename"
        } elseif ($name -eq "StrReplace") {
            if ($fileContents.ContainsKey($basename)) {
                $old = $inp.old_string
                $new = $inp.new_string
                if ($fileContents[$basename] -like "*$old*") {
                    $fileContents[$basename] = $fileContents[$basename].Replace($old, $new)
                    Write-Host "StrReplace line $i : $basename"
                }
            }
        }
    }
}

foreach ($key in $fileContents.Keys) {
    $outPath = Join-Path $outDir $key
    [System.IO.File]::WriteAllText($outPath, $fileContents[$key], [System.Text.UTF8Encoding]::new($false))
    Write-Host "Saved $outPath ($($fileContents[$key].Length) chars)"
}

Write-Host "Total recovered: $($fileContents.Keys.Count)"
