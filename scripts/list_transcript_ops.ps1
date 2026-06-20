$path = "C:\Users\33107\.cursor\projects\c-AndroidStudioProject-TallyBook\agent-transcripts\8e3071f2-87e3-4657-9446-ba15159ba80c\8e3071f2-87e3-4657-9446-ba15159ba80c.jsonl"
$targets = @(
    "HomeFragment.kt", "HomeViewModel.kt",
    "BillFragment.kt", "BillViewModel.kt",
    "AddFragment.kt", "AddViewModel.kt",
    "MineFragment.kt", "MineViewModel.kt",
    "FeatureAdapter.kt", "SettingAdapter.kt",
    "PieCategoryChartView.kt", "LineTrendChartView.kt", "MonthCompareBarChartView.kt"
)

$i = 0
Get-Content $path -Encoding UTF8 | ForEach-Object {
    $i++
    if ($_ -notmatch 'main\\(home|bill|add|mine)') { return }
    try { $obj = $_ | ConvertFrom-Json } catch { return }
    $content = $obj.message.content
    if ($null -eq $content) { return }
    foreach ($item in $content) {
        if ($item.type -ne "tool_use") { continue }
        $inp = $item.input
        $p = $inp.path
        if ($null -eq $p) { continue }
        foreach ($t in $targets) {
            if ($p -like "*$t") {
                Write-Host "Line $i : $($item.name) : $p"
            }
        }
    }
}
