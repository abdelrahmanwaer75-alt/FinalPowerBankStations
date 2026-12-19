$ErrorActionPreference = 'Stop'
$java = Get-Command java -ErrorAction SilentlyContinue
$javac = Get-Command javac -ErrorAction SilentlyContinue
if (-not $java -or -not $javac) { throw 'JDK 17+ not found. Add its bin folder to PATH.' }
$root = $PSScriptRoot
$out = Join-Path $root 'out'
New-Item -ItemType Directory -Path $out -Force | Out-Null
$sources = @(Get-ChildItem -LiteralPath $root -Recurse -File -Filter '*.java' |
    Where-Object { $_.FullName -notmatch '[\\/](out|target|\.build|\.git)[\\/]' })
if ($sources.Count -eq 0) { throw 'No Java source files found.' }
Write-Host "[INFO] Compiling $($sources.Count) Java files..."
& $javac.Source -encoding UTF-8 -d $out @($sources.FullName)
if ($LASTEXITCODE -ne 0) { throw "Compilation failed: $LASTEXITCODE" }
Write-Host '[INFO] Launching in-memory console...'
& $java.Source -cp $out datastructure.Main
if ($LASTEXITCODE -ne 0) { throw "Console exited: $LASTEXITCODE" }
