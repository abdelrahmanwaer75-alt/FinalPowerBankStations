param(
    [string]$DbHost = 'localhost',
    [int]$DbPort = 3306,
    [string]$DbName = 'powerbank_data_structures',
    [string]$DbUser = 'root'
)

$ErrorActionPreference = 'Stop'

$javaCommand = Get-Command java -ErrorAction SilentlyContinue
$javacCommand = Get-Command javac -ErrorAction SilentlyContinue
if (-not $javaCommand -or -not $javacCommand) {
    throw 'Java JDK was not found. Install a JDK and add its bin folder to PATH (both java and javac are required).'
}

# The GUI only needs the MySQL JDBC driver. Look for a driver already supplied
# with the folder, an explicit user path, or the local Maven cache. Maven itself
# is never invoked. If none is available, fetch this single JAR directly.
$jdbcJar = $env:DS_MYSQL_JAR
if (-not $jdbcJar -or -not (Test-Path -LiteralPath $jdbcJar -PathType Leaf)) {
    $bundledDrivers = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'lib') -Filter 'mysql-connector-j*.jar' -File -ErrorAction SilentlyContinue)
    if ($bundledDrivers.Count -gt 0) { $jdbcJar = $bundledDrivers[-1].FullName }
}

if (-not $jdbcJar -or -not (Test-Path -LiteralPath $jdbcJar -PathType Leaf)) {
    $m2Root = Join-Path $env:USERPROFILE '.m2\repository\com\mysql\mysql-connector-j'
    $cachedDrivers = @(Get-ChildItem -LiteralPath $m2Root -Recurse -Filter 'mysql-connector-j-*.jar' -File -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending)
    if ($cachedDrivers.Count -gt 0) { $jdbcJar = $cachedDrivers[0].FullName }
}

if (-not $jdbcJar -or -not (Test-Path -LiteralPath $jdbcJar -PathType Leaf)) {
    $libDirectory = Join-Path $PSScriptRoot 'lib'
    New-Item -ItemType Directory -Path $libDirectory -Force | Out-Null
    $jdbcJar = Join-Path $libDirectory 'mysql-connector-j-8.3.0.jar'
    if (-not (Test-Path -LiteralPath $jdbcJar -PathType Leaf)) {
        $driverUrl = 'https://repo.maven.apache.org/maven2/com/mysql/mysql-connector-j/8.3.0/mysql-connector-j-8.3.0.jar'
        try {
            Invoke-WebRequest -Uri $driverUrl -OutFile $jdbcJar -UseBasicParsing
        } catch {
            Remove-Item -LiteralPath $jdbcJar -Force -ErrorAction SilentlyContinue
            throw "MySQL JDBC driver is missing and could not be downloaded. Connect to the internet once, or set DS_MYSQL_JAR to the full path of mysql-connector-j.jar. Details: $($_.Exception.Message)"
        }
    }
}

$sourceFiles = @(Get-ChildItem -LiteralPath $PSScriptRoot -Recurse -File -Filter '*.java' |
    Where-Object { $_.FullName -notmatch '[\\/](out|target|\.build|\.git)[\\/]' })
if ($sourceFiles.Count -eq 0) { throw "No Java source files were found under '$PSScriptRoot'." }

$buildDirectory = Join-Path $PSScriptRoot '.build'
New-Item -ItemType Directory -Path $buildDirectory -Force | Out-Null
Write-Host "[INFO] Compiling $($sourceFiles.Count) Java source files..."
& $javacCommand.Source -encoding UTF-8 -classpath $jdbcJar -d $buildDirectory @($sourceFiles.FullName)
if ($LASTEXITCODE -ne 0) { throw "Java compilation failed with exit code $LASTEXITCODE." }

$passwordFile = Join-Path $PSScriptRoot '.datastructure-db-password.xml'
$hadDsPassword = Test-Path Env:DS_DB_PASSWORD
$oldDsPassword = $env:DS_DB_PASSWORD

try {
    $securePassword = $null
    if (-not [string]::IsNullOrWhiteSpace($env:DS_DB_PASSWORD)) {
        $securePassword = ConvertTo-SecureString $env:DS_DB_PASSWORD -AsPlainText -Force
    } elseif (-not [string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
        $securePassword = ConvertTo-SecureString $env:DB_PASSWORD -AsPlainText -Force
        $securePassword | Export-Clixml -LiteralPath $passwordFile
    } elseif (Test-Path -LiteralPath $passwordFile -PathType Leaf) {
        $securePassword = Import-Clixml -LiteralPath $passwordFile
    } else {
        $securePassword = Read-Host 'MySQL password (saved encrypted for this Windows account)' -AsSecureString
        $securePassword | Export-Clixml -LiteralPath $passwordFile
    }

    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    try { $env:DS_DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }

    $env:DS_DB_HOST = $DbHost
    $env:DS_DB_PORT = [string]$DbPort
    $env:DS_DB_NAME = $DbName
    $env:DS_DB_USER = $DbUser

    Write-Host '[INFO] Starting Data Structures Manager (without Maven)...'
    & $javaCommand.Source -classpath "$buildDirectory;$jdbcJar" datastructure.DataStructureGUI
    if ($LASTEXITCODE -ne 0) { throw "GUI launcher failed with exit code $LASTEXITCODE." }
} finally {
    if ($hadDsPassword) { $env:DS_DB_PASSWORD = $oldDsPassword }
    else { Remove-Item Env:DS_DB_PASSWORD -ErrorAction SilentlyContinue }
}
