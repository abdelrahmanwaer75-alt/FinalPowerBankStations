param(
    [string]$DbHost = 'localhost',
    [int]$DbPort = 3306,
    [string]$DbName = 'powerbank_data_structures',
    [string]$DbUser = 'root'
)

$ErrorActionPreference = 'Stop'
$backendRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..\..'))
$passwordFile = Join-Path $backendRoot '.datastructure-db-password.xml'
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
    Set-Location -LiteralPath $backendRoot
    mvn -DskipTests spring-boot:run '-Dspring-boot.run.main-class=datastructure.DataStructureGUI'
    if ($LASTEXITCODE -ne 0) { throw "GUI launcher failed with exit code $LASTEXITCODE." }
} finally {
    if ($hadDsPassword) { $env:DS_DB_PASSWORD = $oldDsPassword }
    else { Remove-Item Env:DS_DB_PASSWORD -ErrorAction SilentlyContinue }
}
