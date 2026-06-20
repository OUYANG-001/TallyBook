$ErrorActionPreference = "Stop"
$base = "c:\AndroidStudioProject\TallyBook\app\src\main\java\com\example\tallybook\presentation\main"
$src = "c:\AndroidStudioProject\TallyBook\scripts\recovered"

$map = @{
    "HomeViewModel.kt" = "home"
    "BillViewModel.kt" = "bill"
    "BillFragment.kt" = "bill"
    "AddViewModel.kt" = "add"
    "AddFragment.kt" = "add"
    "PieCategoryChartView.kt" = "bill"
    "LineTrendChartView.kt" = "bill"
    "MonthCompareBarChartView.kt" = "bill"
}

$replacements = @(
    @("package com.example.tallybook.presentation.ui.main.home", "package com.example.tallybook.presentation.main.home"),
    @("package com.example.tallybook.presentation.ui.main.bill", "package com.example.tallybook.presentation.main.bill"),
    @("package com.example.tallybook.presentation.ui.main.add", "package com.example.tallybook.presentation.main.add"),
    @("package com.example.tallybook.presentation.ui.main.mine", "package com.example.tallybook.presentation.main.mine"),
    @("com.example.tallybook.presentation.ui.main.MainActivity", "com.example.tallybook.presentation.main.MainActivity"),
    @("com.example.tallybook.presentation.ui.functions_menu.yusuanguanli", "com.example.tallybook.presentation.feature.budget")
)

foreach ($pair in $map.GetEnumerator()) {
    $file = $pair.Key
    $subdir = $pair.Value
    $srcPath = Join-Path $src $file
    if (-not (Test-Path $srcPath)) { Write-Host "SKIP missing: $file"; continue }
    $destDir = Join-Path $base $subdir
    New-Item -ItemType Directory -Force -Path $destDir | Out-Null
    $destPath = Join-Path $destDir $file
    $content = [IO.File]::ReadAllText($srcPath)
    foreach ($r in $replacements) { $content = $content.Replace($r[0], $r[1]) }
    [IO.File]::WriteAllText($destPath, $content, [System.Text.UTF8Encoding]::new($false))
    Write-Host "Deployed $destPath"
}
