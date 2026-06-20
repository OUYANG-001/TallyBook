$ErrorActionPreference = "Stop"
# Re-extract only from 8e3071 transcript (MVVM versions)
$path = "C:\Users\33107\.cursor\projects\c-AndroidStudioProject-TallyBook\agent-transcripts\8e3071f2-87e3-4657-9446-ba15159ba80c\8e3071f2-87e3-4657-9446-ba15159ba80c.jsonl"
$outDir = "C:\AndroidStudioProject\TallyBook\scripts\recovered"
$targets = @("HomeViewModel.kt","BillViewModel.kt","BillFragment.kt","AddViewModel.kt","AddFragment.kt")
$files = @{}

Get-Content $path -Encoding UTF8 | ForEach-Object {
    if ($_ -notmatch 'tool_use') { return }
    try { $obj = $_ | ConvertFrom-Json } catch { return }
    foreach ($item in $obj.message.content) {
        if ($item.type -ne "tool_use") { continue }
        $inp = $item.input
        if ($item.name -eq "Write") {
            $p = $inp.path
            $base = Split-Path $p -Leaf
            if ($targets -contains $base) { $files[$base] = $inp.contents }
        }
        elseif ($item.name -eq "StrReplace") {
            $p = $inp.path
            $base = Split-Path $p -Leaf
            if ($targets -contains $base -and $files.ContainsKey($base)) {
                $files[$base] = $files[$base].Replace($inp.old_string, $inp.new_string)
            }
        }
    }
}

foreach ($k in $files.Keys) {
    [IO.File]::WriteAllText((Join-Path $outDir $k), $files[$k], [System.Text.UTF8Encoding]::new($false))
    Write-Host "$k : $($files[$k].Length) chars"
}
