$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$frontendDir = Join-Path $repoRoot 'frontend'
$runCount = 3

function Get-GzipBytes([string]$Path) {
    $inputBytes = [System.IO.File]::ReadAllBytes($Path)
    $output = New-Object System.IO.MemoryStream
    $gzip = New-Object System.IO.Compression.GZipStream($output, [System.IO.Compression.CompressionLevel]::Optimal, $true)
    try { $gzip.Write($inputBytes, 0, $inputBytes.Length) }
    finally { $gzip.Dispose() }
    $size = $output.Length
    $output.Dispose()
    return [long]$size
}

function Get-AssetStats([string]$DistDir) {
    $assetsDir = Join-Path $DistDir 'assets'
    $files = @(Get-ChildItem -LiteralPath $assetsDir -File | Where-Object { $_.Extension -in @('.js', '.css') })
    $indexPath = Join-Path $DistDir 'index.html'
    $html = [System.IO.File]::ReadAllText($indexPath)
    $initialNames = @{}
    foreach ($match in [regex]::Matches($html, '(?:src|href)="([^"]+\.(?:js|css))"')) {
        $initialNames[[System.IO.Path]::GetFileName($match.Groups[1].Value)] = $true
    }
    $rows = foreach ($file in $files) {
        [pscustomobject]@{
            name = $file.Name
            type = $file.Extension.TrimStart('.').ToUpperInvariant()
            rawBytes = [long]$file.Length
            gzipBytes = Get-GzipBytes $file.FullName
            initial = [bool]$initialNames.ContainsKey($file.Name)
        }
    }
    $rows = @($rows)
    $initialJs = @($rows | Where-Object { $_.type -eq 'JS' -and $_.initial })
    $initialCss = @($rows | Where-Object { $_.type -eq 'CSS' -and $_.initial })
    $allJs = @($rows | Where-Object { $_.type -eq 'JS' })
    $allCss = @($rows | Where-Object { $_.type -eq 'CSS' })
    [pscustomobject]@{
        initialJsGzipBytes = [long](($initialJs | Measure-Object -Property gzipBytes -Sum).Sum)
        initialCssGzipBytes = [long](($initialCss | Measure-Object -Property gzipBytes -Sum).Sum)
        allJsGzipBytes = [long](($allJs | Measure-Object -Property gzipBytes -Sum).Sum)
        allCssGzipBytes = [long](($allCss | Measure-Object -Property gzipBytes -Sum).Sum)
        jsAssetCount = $allJs.Count
        cssAssetCount = $allCss.Count
        assets = $rows
    }
}

Push-Location $frontendDir
try {
    $nodeVersion = (& node --version).Trim()
    $npmVersion = (& npm.cmd --version).Trim()
    $testOutput = @(& npm.cmd test 2>&1)
    if ($LASTEXITCODE -ne 0) { throw "Frontend tests failed:`n$($testOutput -join "`n")" }
    $testsPassed = [regex]::Match(($testOutput -join "`n"), 'pass\s+(\d+)', [System.Text.RegularExpressions.RegexOptions]::IgnoreCase).Groups[1].Value
    if (-not $testsPassed) { $testsPassed = 'unknown' }

    $measurements = @()
    for ($run = 1; $run -le $runCount; $run++) {
        $buildOutput = @(& npm.cmd run build 2>&1)
        if ($LASTEXITCODE -ne 0) { throw "Production build failed on run ${run}:`n$($buildOutput -join "`n")" }
        $stats = Get-AssetStats (Join-Path $frontendDir 'dist')
        $measurements += [pscustomobject]@{ run = $run; stats = $stats }
    }

    $metricNames = @('initialJsGzipBytes','initialCssGzipBytes','allJsGzipBytes','allCssGzipBytes','jsAssetCount','cssAssetCount')
    $summary = foreach ($metric in $metricNames) {
        $values = @($measurements | ForEach-Object { [double]$_.stats.$metric } | Sort-Object)
        $middle = [int][Math]::Floor($values.Count / 2)
        $median = if ($values.Count % 2) { $values[$middle] } else { ($values[$middle - 1] + $values[$middle]) / 2 }
        [pscustomobject]@{ metric = $metric; median = $median; min = $values[0]; max = $values[-1] }
    }

    $commit = (& git -C $repoRoot rev-parse --short HEAD 2>$null).Trim()
    [pscustomobject]@{
        measuredAt = (Get-Date).ToString('o')
        branch = (& git -C $repoRoot branch --show-current 2>$null).Trim()
        commit = $commit
        nodeVersion = $nodeVersion
        npmVersion = $npmVersion
        runs = $runCount
        frontendTestsPassed = [int]$testsPassed
        metrics = @($summary)
        assetsFromFinalRun = $measurements[-1].stats.assets
    } | ConvertTo-Json -Depth 8
}
finally {
    Pop-Location
}
