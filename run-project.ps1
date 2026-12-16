param(
    [int]$MySqlPort = 3306,
    [int]$BackendPort = 8080,
    [int]$FrontendPort = 3000,
    [int]$AdminFrontendPort = 3001,
    [string]$DbHost = 'localhost',
    [string]$DbUser = 'root',
    [string]$MySqlExe = ''
)

$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$backendDir = Join-Path $projectRoot 'backend'
$frontendDir = Join-Path $projectRoot 'frontend'

function Test-LocalPort([int]$Port) {
    return Test-NetConnection -ComputerName 127.0.0.1 -Port $Port -InformationLevel Quiet -WarningAction SilentlyContinue
}

# Start the installed local MySQL service when it is not already listening.
if (-not (Test-LocalPort $MySqlPort)) {
    $mysqlServices = @(
        Get-Service -Name 'MySQL*' -ErrorAction SilentlyContinue
        Get-Service -Name 'MariaDB*' -ErrorAction SilentlyContinue
    ) | Sort-Object Name -Unique
    $mysqlService = $mysqlServices | Where-Object Status -eq 'Running' | Select-Object -First 1
    if (-not $mysqlService) { $mysqlService = $mysqlServices | Select-Object -First 1 }
    if (-not $mysqlService) {
        throw "No MySQL service was found and port $MySqlPort is closed. Install MySQL Server 8 or start your MySQL service, then run this script again."
    }
    if ($mysqlService.Status -ne 'Running') {
        Write-Host "Starting MySQL service '$($mysqlService.Name)'..." -ForegroundColor Cyan
        try {
            Start-Service -Name $mysqlService.Name
        }
        catch {
            # Starting a Windows service often needs an elevated token even when the
            # current account belongs to Administrators. Ask through the normal UAC prompt.
            $serviceNameForCommand = $mysqlService.Name.Replace("'", "''")
            $adminCommand = "Start-Service -Name '$serviceNameForCommand'; if ((Get-Service -Name '$serviceNameForCommand').Status -ne 'Running') { exit 1 }"
            $encodedAdminCommand = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($adminCommand))
            try {
                $elevatedStart = Start-Process -FilePath 'powershell.exe' -Verb RunAs -Wait -PassThru -ArgumentList @(
                    '-NoProfile', '-ExecutionPolicy', 'Bypass', '-EncodedCommand', $encodedAdminCommand
                )
                if ($elevatedStart.ExitCode -ne 0) {
                    throw "The elevated PowerShell process exited with code $($elevatedStart.ExitCode)."
                }
            }
            catch {
                throw "Could not start MySQL service '$($mysqlService.Name)'. Approve the Windows Administrator prompt, or start the service manually. $($_.Exception.Message)"
            }
        }
    }
    $deadline = (Get-Date).AddSeconds(30)
    while (-not (Test-LocalPort $MySqlPort) -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 1 }
    if (-not (Test-LocalPort $MySqlPort)) { throw "MySQL did not start listening on port $MySqlPort within 30 seconds." }
}

if (-not (Get-Command node -ErrorAction SilentlyContinue) -or -not (Get-Command npm -ErrorAction SilentlyContinue)) {
    throw 'Node.js and npm were not found. Install Node.js 20.19 or later and make sure node.exe and npm.cmd are on PATH.'
}
if (-not (Test-Path (Join-Path $frontendDir 'node_modules\vite\bin\vite.js'))) {
    throw "Frontend dependencies are missing. Run 'npm ci' in '$frontendDir' before starting the project."
}

$backendAlreadyRunning = Test-LocalPort $BackendPort
$restoreDbPassword = $env:DB_PASSWORD
$hadDbPassword = Test-Path Env:DB_PASSWORD

try {
    if (-not $backendAlreadyRunning) {
        Write-Host 'Applying pending database migrations...' -ForegroundColor Cyan
        $migrationScript = Join-Path $projectRoot 'database\run-migrations.ps1'
        $migrationArgs = @{
            DbHost = $DbHost
            DbPort = $MySqlPort
            DbUser = $DbUser
        }
        if ($MySqlExe) { $migrationArgs.MySqlExe = $MySqlExe }
        & $migrationScript @migrationArgs

        Write-Host "Opening backend console on port $BackendPort..." -ForegroundColor Cyan
        $backendCommand = "& .\run-local.ps1 -DbHost '$DbHost' -DbUser '$DbUser' -DbPort $MySqlPort"
        Start-Process -FilePath 'powershell.exe' -WorkingDirectory $backendDir -ArgumentList @(
            '-NoExit', '-ExecutionPolicy', 'Bypass', '-Command', $backendCommand
        )
    } else {
        Write-Host "Port $BackendPort is already in use; the running backend was left alone and migrations were skipped. Stop it and rerun this script to apply database changes." -ForegroundColor Yellow
    }
} finally {
    # Pass the password only to the backend process; don't leave it exposed to the frontend server.
    if ($hadDbPassword) { $env:DB_PASSWORD = $restoreDbPassword }
    else { Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue }
}

if (-not (Test-LocalPort $FrontendPort)) {
    Write-Host "Opening customer frontend console on port $FrontendPort..." -ForegroundColor Cyan
    Start-Process -FilePath 'powershell.exe' -WorkingDirectory $frontendDir -ArgumentList @(
        '-NoExit', '-Command', "npm run dev -- --host localhost --port $FrontendPort"
    )
} else { Write-Host "Port $FrontendPort is already in use; leaving the existing process alone." -ForegroundColor Yellow }

if (-not (Test-LocalPort $AdminFrontendPort)) {
    Write-Host "Opening admin frontend console on port $AdminFrontendPort..." -ForegroundColor Cyan
    Start-Process -FilePath 'powershell.exe' -WorkingDirectory $frontendDir -ArgumentList @(
        '-NoExit', '-Command', "npm run dev:admin -- --host localhost --port $AdminFrontendPort"
    )
} else { Write-Host "Port $AdminFrontendPort is already in use; leaving the existing process alone." -ForegroundColor Yellow }

Write-Host ''
Write-Host 'Startup requested. Check the new PowerShell windows for errors.' -ForegroundColor Green
Write-Host "Customer site: http://localhost:$FrontendPort/"
Write-Host "Admin portal:  http://localhost:$AdminFrontendPort/"
Write-Host "Backend API:   http://localhost:$BackendPort"
Write-Host 'MySQL data is not reinitialized or deleted by this script.' -ForegroundColor Green
