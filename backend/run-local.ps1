# Starts the PowerBank Stations backend against local MySQL.
#
# Usage (from the backend folder):
#   .\run-local.ps1
#   .\run-local.ps1 -DbHost "127.0.0.1" -DbUser "root" -DbPort 3306
#
# The database password is asked for at the prompt and is never written to a file.

param(
    [string]$DbHost = "localhost",
    [string]$DbUser = "root",
    [int]$DbPort = 3306,
    [string]$JwtSecret = $env:JWT_SECRET
)

$ErrorActionPreference = "Stop"
Set-Location -Path $PSScriptRoot

# 1) Password: reuse the launcher-provided value, or prompt when run directly.
$password = $env:DB_PASSWORD
if ([string]::IsNullOrWhiteSpace($password)) {
    $secure = Read-Host "MySQL database password" -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}
if ([string]::IsNullOrWhiteSpace($password)) { Write-Host "Password is empty." -ForegroundColor Red; exit 1 }

# Use an ephemeral local key if none was supplied; production must provide JWT_SECRET explicitly.
if ([string]::IsNullOrWhiteSpace($JwtSecret)) {
    $jwtBytes = [byte[]]::new(48)
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($jwtBytes) }
    finally { $rng.Dispose() }
    $JwtSecret = [Convert]::ToBase64String($jwtBytes)
}

# 2) Network check before starting Maven
Write-Host "Checking $DbHost`:$DbPort ..." -ForegroundColor Cyan
try {
    $dns = Resolve-DnsName -Name $DbHost -ErrorAction Stop | Select-Object -First 1
    Write-Host "  DNS ok: $($dns.IPAddress)" -ForegroundColor Green
} catch {
    Write-Host "  DNS failed: this host cannot be resolved." -ForegroundColor Red
    exit 1
}
$tcp = Test-NetConnection -ComputerName $DbHost -Port $DbPort -WarningAction SilentlyContinue
if (-not $tcp.TcpTestSucceeded) {
    Write-Host "  MySQL is not accepting connections on this host and port. Start the MySQL service and check its port." -ForegroundColor Red
    exit 1
}
Write-Host "  TCP ok" -ForegroundColor Green

# 3) Environment for Spring Boot
$env:DB_URL = "jdbc:mysql://$DbHost`:$DbPort/powerbank_stations?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USER = $DbUser
$env:DB_PASSWORD = $password
$env:JWT_SECRET = $JwtSecret

# Optional transactional email. The API key is entered as a secure prompt and
# is passed only to this Maven process; it is not written to a project file.
if ([string]::IsNullOrWhiteSpace($env:BREVO_API_KEY)) {
    $secureMailKey = Read-Host "Brevo API key (press Enter to skip email setup)" -AsSecureString
    if ($secureMailKey.Length -gt 0) {
        $mailKeyBstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureMailKey)
        try { $env:BREVO_API_KEY = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($mailKeyBstr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($mailKeyBstr) }
    }
}
if (-not [string]::IsNullOrWhiteSpace($env:BREVO_API_KEY) -and [string]::IsNullOrWhiteSpace($env:MAIL_FROM)) {
    $env:MAIL_FROM = Read-Host "Verified Brevo sender email"
}
if ([string]::IsNullOrWhiteSpace($env:BREVO_API_KEY) -or [string]::IsNullOrWhiteSpace($env:MAIL_FROM) -or $env:MAIL_ENABLED -eq "false") {
    Write-Host "Email delivery is disabled until BREVO_API_KEY and MAIL_FROM are configured for a verified sender." -ForegroundColor Yellow
}

# 4) Start the backend
Write-Host "Starting backend on http://localhost:8080 ..." -ForegroundColor Cyan
mvn clean spring-boot:run
