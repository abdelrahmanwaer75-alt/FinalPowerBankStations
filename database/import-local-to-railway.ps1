[CmdletBinding()]
param(
    [string]$MySqlClient = 'G:\Appl\vs\bin\mysql.exe',
    [string]$MySqlDump = 'G:\Appl\vs\bin\mysqldump.exe',
    [string]$LocalDatabase = 'powerbank_stations',
    [string]$RailwayHost = 'iriguchi.proxy.rlwy.net',
    [int]$RailwayPort = 25000,
    [string]$RailwayUser = 'root',
    [string]$RailwayDatabase = 'railway',
    [switch]$InspectOnly,
    [switch]$MergeLocalAuthoritative
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $MySqlClient -PathType Leaf)) {
    throw "MySQL client not found: $MySqlClient"
}
if (-not (Test-Path -LiteralPath $MySqlDump -PathType Leaf)) {
    throw "MySQL dump utility not found: $MySqlDump"
}

function ConvertFrom-SecurePassword {
    param([Security.SecureString]$SecurePassword)

    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($SecurePassword)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
}

function New-MySqlDefaultsFile {
    param(
        [string]$Path,
        [string]$HostName,
        [int]$Port,
        [string]$UserName,
        [string]$Password,
        [ValidateSet('PREFERRED', 'REQUIRED')][string]$SslMode
    )

    $escapedPassword = $Password.Replace('\', '\\').Replace('"', '\"')
    $contents = @"
[client]
host=$HostName
port=$Port
user=$UserName
password="$escapedPassword"
protocol=tcp
default-character-set=utf8mb4
ssl-mode=$SslMode
"@

    $encoding = [System.Text.UTF8Encoding]::new($false)
    [System.IO.File]::WriteAllText($Path, $contents, $encoding)

    $acl = Get-Acl -LiteralPath $Path
    $acl.SetAccessRuleProtection($true, $false)
    $acl.Access | ForEach-Object { [void]$acl.RemoveAccessRule($_) }
    $currentUserSid = [Security.Principal.WindowsIdentity]::GetCurrent().User
    $rule = [Security.AccessControl.FileSystemAccessRule]::new(
        $currentUserSid,
        [Security.AccessControl.FileSystemRights]::FullControl,
        [Security.AccessControl.AccessControlType]::Allow
    )
    [void]$acl.AddAccessRule($rule)
    Set-Acl -LiteralPath $Path -AclObject $acl
}

function Invoke-MySqlScalar {
    param(
        [string]$DefaultsFile,
        [string]$Database,
        [string]$Sql
    )

    $arguments = @(
        "--defaults-extra-file=$DefaultsFile",
        '--batch',
        '--skip-column-names',
        "--database=$Database",
        "--execute=$Sql"
    )
    $result = & $MySqlClient @arguments
    if ($LASTEXITCODE -ne 0) {
        throw 'MySQL preflight query failed. Check the connection details and passwords.'
    }
    return ([string]($result | Select-Object -Last 1)).Trim()
}

function Invoke-MySqlLines {
    param(
        [string]$DefaultsFile,
        [string]$Database,
        [string]$Sql
    )

    $arguments = @(
        "--defaults-extra-file=$DefaultsFile",
        '--batch',
        '--skip-column-names',
        "--database=$Database",
        "--execute=$Sql"
    )
    $result = @(& $MySqlClient @arguments)
    if ($LASTEXITCODE -ne 0) {
        throw 'MySQL inspection query failed. Check the connection details and passwords.'
    }
    return $result
}

function Copy-DatabaseDirectly {
    param(
        [string]$SourceDefaults,
        [string]$TargetDefaults
    )

    $dumpArguments = '--defaults-extra-file="{0}" --single-transaction --quick --hex-blob --no-tablespaces --skip-add-drop-table --skip-lock-tables --default-character-set=utf8mb4 "{1}"' -f $SourceDefaults, $LocalDatabase
    $mysqlArguments = '--defaults-extra-file="{0}" --batch --default-character-set=utf8mb4 --database="{1}"' -f $TargetDefaults, $RailwayDatabase

    $dumpInfo = [Diagnostics.ProcessStartInfo]::new()
    $dumpInfo.FileName = $MySqlDump
    $dumpInfo.Arguments = $dumpArguments
    $dumpInfo.UseShellExecute = $false
    $dumpInfo.CreateNoWindow = $true
    $dumpInfo.RedirectStandardOutput = $true
    $dumpInfo.RedirectStandardError = $true

    $mysqlInfo = [Diagnostics.ProcessStartInfo]::new()
    $mysqlInfo.FileName = $MySqlClient
    $mysqlInfo.Arguments = $mysqlArguments
    $mysqlInfo.UseShellExecute = $false
    $mysqlInfo.CreateNoWindow = $true
    $mysqlInfo.RedirectStandardInput = $true
    $mysqlInfo.RedirectStandardError = $true

    $dumpProcess = [Diagnostics.Process]::new()
    $dumpProcess.StartInfo = $dumpInfo
    $mysqlProcess = [Diagnostics.Process]::new()
    $mysqlProcess.StartInfo = $mysqlInfo

    try {
        if (-not $mysqlProcess.Start()) {
            throw 'Could not start the Railway MySQL client.'
        }
        $mysqlErrorTask = $mysqlProcess.StandardError.ReadToEndAsync()

        if (-not $dumpProcess.Start()) {
            throw 'Could not start mysqldump.'
        }
        $dumpErrorTask = $dumpProcess.StandardError.ReadToEndAsync()

        $copyTask = $dumpProcess.StandardOutput.BaseStream.CopyToAsync(
            $mysqlProcess.StandardInput.BaseStream
        )
        $copyTask.GetAwaiter().GetResult()
        $mysqlProcess.StandardInput.Close()
        $dumpProcess.WaitForExit()
        $mysqlProcess.WaitForExit()

        $dumpError = $dumpErrorTask.GetAwaiter().GetResult()
        $mysqlError = $mysqlErrorTask.GetAwaiter().GetResult()

        if ($dumpProcess.ExitCode -ne 0) {
            throw "Local database export failed: $dumpError"
        }
        if ($mysqlProcess.ExitCode -ne 0) {
            throw "Railway import failed: $mysqlError"
        }
    }
    catch {
        if (-not $dumpProcess.HasExited) { $dumpProcess.Kill() }
        if (-not $mysqlProcess.HasExited) { $mysqlProcess.Kill() }
        throw
    }
    finally {
        $dumpProcess.Dispose()
        $mysqlProcess.Dispose()
    }
}

function Copy-DatabaseDataDirectly {
    param(
        [string]$SourceDefaults,
        [string]$TargetDefaults
    )

    $dumpArguments = '--defaults-extra-file="{0}" --single-transaction --quick --hex-blob --no-tablespaces --no-create-info --insert-ignore --ignore-table="{1}.schema_migrations" --skip-lock-tables --skip-triggers --default-character-set=utf8mb4 "{1}"' -f $SourceDefaults, $LocalDatabase
    $mysqlArguments = '--defaults-extra-file="{0}" --batch --default-character-set=utf8mb4 --database="{1}"' -f $TargetDefaults, $RailwayDatabase

    $dumpInfo = [Diagnostics.ProcessStartInfo]::new()
    $dumpInfo.FileName = $MySqlDump
    $dumpInfo.Arguments = $dumpArguments
    $dumpInfo.UseShellExecute = $false
    $dumpInfo.CreateNoWindow = $true
    $dumpInfo.RedirectStandardOutput = $true
    $dumpInfo.RedirectStandardError = $true

    $mysqlInfo = [Diagnostics.ProcessStartInfo]::new()
    $mysqlInfo.FileName = $MySqlClient
    $mysqlInfo.Arguments = $mysqlArguments
    $mysqlInfo.UseShellExecute = $false
    $mysqlInfo.CreateNoWindow = $true
    $mysqlInfo.RedirectStandardInput = $true
    $mysqlInfo.RedirectStandardError = $true

    $dumpProcess = [Diagnostics.Process]::new()
    $dumpProcess.StartInfo = $dumpInfo
    $mysqlProcess = [Diagnostics.Process]::new()
    $mysqlProcess.StartInfo = $mysqlInfo

    try {
        if (-not $mysqlProcess.Start()) { throw 'Could not start the Railway MySQL client.' }
        $mysqlErrorTask = $mysqlProcess.StandardError.ReadToEndAsync()
        if (-not $dumpProcess.Start()) { throw 'Could not start mysqldump.' }
        $dumpErrorTask = $dumpProcess.StandardError.ReadToEndAsync()
        $dumpProcess.StandardOutput.BaseStream.CopyToAsync($mysqlProcess.StandardInput.BaseStream).GetAwaiter().GetResult()
        $mysqlProcess.StandardInput.Close()
        $dumpProcess.WaitForExit()
        $mysqlProcess.WaitForExit()
        $dumpError = $dumpErrorTask.GetAwaiter().GetResult()
        $mysqlError = $mysqlErrorTask.GetAwaiter().GetResult()
        if ($dumpProcess.ExitCode -ne 0) { throw "Local database export failed: $dumpError" }
        if ($mysqlProcess.ExitCode -ne 0) { throw "Railway data import failed: $mysqlError" }
    }
    catch {
        if (-not $dumpProcess.HasExited) { $dumpProcess.Kill() }
        if (-not $mysqlProcess.HasExited) { $mysqlProcess.Kill() }
        throw
    }
    finally {
        $dumpProcess.Dispose()
        $mysqlProcess.Dispose()
    }
}

$localPasswordSecure = Read-Host 'Local MySQL root password' -AsSecureString
$railwayPasswordSecure = Read-Host 'Railway MySQL root password' -AsSecureString
$localPassword = ConvertFrom-SecurePassword $localPasswordSecure
$railwayPassword = ConvertFrom-SecurePassword $railwayPasswordSecure

$tempPrefix = Join-Path $env:TEMP ('powerbank-migration-' + [guid]::NewGuid().ToString('N'))
$localDefaults = "$tempPrefix-local.cnf"
$railwayDefaults = "$tempPrefix-railway.cnf"

try {
    New-MySqlDefaultsFile -Path $localDefaults -HostName '127.0.0.1' -Port 3306 -UserName 'root' -Password $localPassword -SslMode PREFERRED
    New-MySqlDefaultsFile -Path $railwayDefaults -HostName $RailwayHost -Port $RailwayPort -UserName $RailwayUser -Password $railwayPassword -SslMode REQUIRED
    $localPassword = $null
    $railwayPassword = $null

    $sourceTables = [int](Invoke-MySqlScalar -DefaultsFile $localDefaults -Database $LocalDatabase -Sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE'")
    $sourceUsers = [int](Invoke-MySqlScalar -DefaultsFile $localDefaults -Database $LocalDatabase -Sql 'SELECT COUNT(*) FROM users')
    $targetTables = [int](Invoke-MySqlScalar -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE'")

    $baseTablesQuery = "SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE' ORDER BY table_name"
    $sourceTableNames = @(Invoke-MySqlLines -DefaultsFile $localDefaults -Database $LocalDatabase -Sql $baseTablesQuery)
    $targetTableNames = @(Invoke-MySqlLines -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql $baseTablesQuery)
    $sourceOnlyTables = @($sourceTableNames | Where-Object { $_ -notin $targetTableNames })
    $targetOnlyTables = @($targetTableNames | Where-Object { $_ -notin $sourceTableNames })

    $sourceRowCountSql = ($sourceTableNames | ForEach-Object {
        "SELECT '$_' AS table_name, COUNT(*) AS row_count FROM ``$_``"
    }) -join ' UNION ALL '
    $targetRowCountSql = ($targetTableNames | ForEach-Object {
        "SELECT '$_' AS table_name, COUNT(*) AS row_count FROM ``$_``"
    }) -join ' UNION ALL '
    $sourceRowCounts = @(Invoke-MySqlLines -DefaultsFile $localDefaults -Database $LocalDatabase -Sql $sourceRowCountSql)
    $targetRowCounts = @(Invoke-MySqlLines -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql $targetRowCountSql)

    $accountsQuery = "SELECT id, LOWER(email), COALESCE(phone, '') FROM users ORDER BY id"
    $sourceAccountLines = @(Invoke-MySqlLines -DefaultsFile $localDefaults -Database $LocalDatabase -Sql $accountsQuery)
    $targetAccountLines = @(Invoke-MySqlLines -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql $accountsQuery)

    $sourceAccounts = foreach ($line in $sourceAccountLines) {
        $fields = $line -split "`t", 3
        [pscustomobject]@{ Id = [long]$fields[0]; Email = $fields[1].Trim().ToLowerInvariant(); Phone = $fields[2].Trim() }
    }
    $targetAccounts = foreach ($line in $targetAccountLines) {
        $fields = $line -split "`t", 3
        [pscustomobject]@{ Id = [long]$fields[0]; Email = $fields[1].Trim().ToLowerInvariant(); Phone = $fields[2].Trim() }
    }

    $sourceAccountsById = @{}
    $sourceAccountsByEmail = @{}
    $sourceAccountsByPhone = @{}
    foreach ($account in $sourceAccounts) {
        $sourceAccountsById[[string]$account.Id] = $account
        $sourceAccountsByEmail[$account.Email] = $account
        if ($account.Phone) { $sourceAccountsByPhone[$account.Phone] = $account }
    }
    $targetAccountsById = @{}
    $targetAccountsByEmail = @{}
    $targetAccountsByPhone = @{}
    foreach ($account in $targetAccounts) {
        $targetAccountsById[[string]$account.Id] = $account
        $targetAccountsByEmail[$account.Email] = $account
        if ($account.Phone) { $targetAccountsByPhone[$account.Phone] = $account }
    }

    $sameIdAndEmail = 0
    $idConflicts = 0
    $emailConflicts = 0
    $phoneConflicts = 0
    $conflictingTargetIds = [System.Collections.Generic.HashSet[long]]::new()
    foreach ($account in $sourceAccounts) {
        $idKey = [string]$account.Id
        if ($targetAccountsById.ContainsKey($idKey)) {
            if ($targetAccountsById[$idKey].Email -eq $account.Email) { $sameIdAndEmail++ }
            else { $idConflicts++; [void]$conflictingTargetIds.Add($targetAccountsById[$idKey].Id) }
        }
        if ($targetAccountsByEmail.ContainsKey($account.Email) -and $targetAccountsByEmail[$account.Email].Id -ne $account.Id) {
            $emailConflicts++
            [void]$conflictingTargetIds.Add($targetAccountsByEmail[$account.Email].Id)
        }
        if ($account.Phone -and $targetAccountsByPhone.ContainsKey($account.Phone) -and $targetAccountsByPhone[$account.Phone].Id -ne $account.Id) {
            $phoneConflicts++
            [void]$conflictingTargetIds.Add($targetAccountsByPhone[$account.Phone].Id)
        }
    }

    if ($InspectOnly) {
        $sourceColumnsQuery = "SELECT CONCAT(table_name, CHAR(9), column_name, CHAR(9), column_type, CHAR(9), is_nullable, CHAR(9), COALESCE(column_default, ''), CHAR(9), extra) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name <> 'schema_migrations' ORDER BY table_name, ordinal_position"
        $sourceColumnLines = @(Invoke-MySqlLines -DefaultsFile $localDefaults -Database $LocalDatabase -Sql $sourceColumnsQuery)
        $targetColumnLines = @(Invoke-MySqlLines -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql $sourceColumnsQuery)
        $sourceColumnsByKey = @{}
        $targetColumnsByKey = @{}
        foreach ($line in $sourceColumnLines) {
            $fields = $line -split "`t", 6
            $sourceColumnsByKey["$($fields[0]).$($fields[1])"] = ($fields[2..5] -join "`t")
        }
        foreach ($line in $targetColumnLines) {
            $fields = $line -split "`t", 6
            $targetColumnsByKey["$($fields[0]).$($fields[1])"] = ($fields[2..5] -join "`t")
        }
        $schemaDifferences = @(
            foreach ($key in $sourceColumnsByKey.Keys) {
                if (-not $targetColumnsByKey.ContainsKey($key)) {
                    "Railway missing column: $key"
                } elseif ($sourceColumnsByKey[$key] -ne $targetColumnsByKey[$key]) {
                    "Column definition differs: $key"
                }
            }
            foreach ($key in $targetColumnsByKey.Keys) {
                if (-not $sourceColumnsByKey.ContainsKey($key)) {
                    "Railway-only column: $key"
                }
            }
        )

        Write-Host "Local source: $LocalDatabase ($sourceTables tables; $sourceUsers customer accounts)"
        Write-Host "Railway destination: $RailwayDatabase ($targetTables tables)"
        Write-Host 'Source table row counts (table<TAB>rows):'
        $sourceRowCounts | ForEach-Object { Write-Host $_ }
        Write-Host 'Railway table row counts (table<TAB>rows):'
        $targetRowCounts | ForEach-Object { Write-Host $_ }
        Write-Host "Tables only in source: $(if ($sourceOnlyTables.Count) { $sourceOnlyTables -join ', ' } else { 'none' })"
        Write-Host "Tables only in Railway: $(if ($targetOnlyTables.Count) { $targetOnlyTables -join ', ' } else { 'none' })"
        Write-Host "User accounts with same ID and email: $sameIdAndEmail"
        Write-Host "User ID conflicts (same ID, different email): $idConflicts"
        Write-Host "Email conflicts (same email, different ID): $emailConflicts"
        Write-Host "Phone conflicts (same phone, different ID): $phoneConflicts"
        Write-Host "Schema differences: $(if ($schemaDifferences.Count) { $schemaDifferences -join '; ' } else { 'none' })"
        return
    }

    if ($MergeLocalAuthoritative) {
        if ($targetOnlyTables.Count -ne 0) {
            throw "Railway has tables absent from the local source ($($targetOnlyTables -join ', ')); merge stopped without changes."
        }
        if (@($sourceOnlyTables | Where-Object { $_ -ne 'schema_migrations' }).Count -ne 0) {
            throw "Source has additional tables beyond schema_migrations ($($sourceOnlyTables -join ', ')); merge stopped without changes."
        }

        $sourceColumnsQuery = "SELECT CONCAT(table_name, CHAR(9), column_name, CHAR(9), column_type, CHAR(9), is_nullable, CHAR(9), COALESCE(column_default, ''), CHAR(9), extra) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name <> 'schema_migrations' ORDER BY table_name, ordinal_position"
        $sourceColumnLines = @(Invoke-MySqlLines -DefaultsFile $localDefaults -Database $LocalDatabase -Sql $sourceColumnsQuery)
        $targetColumnLines = @(Invoke-MySqlLines -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql $sourceColumnsQuery)
        $sourceColumnsByKey = @{}
        $targetColumnsByKey = @{}
        foreach ($line in $sourceColumnLines) {
            $fields = $line -split "`t", 6
            $sourceColumnsByKey["$($fields[0]).$($fields[1])"] = ($fields[2..5] -join "`t")
        }
        foreach ($line in $targetColumnLines) {
            $fields = $line -split "`t", 6
            $targetColumnsByKey["$($fields[0]).$($fields[1])"] = ($fields[2..5] -join "`t")
        }
        $schemaDifferences = @(
            foreach ($key in $sourceColumnsByKey.Keys) {
                if ($key.StartsWith('schema_migrations.')) { continue }
                if (-not $targetColumnsByKey.ContainsKey($key) -or $sourceColumnsByKey[$key] -ne $targetColumnsByKey[$key]) { $key }
            }
            foreach ($key in $targetColumnsByKey.Keys) {
                if (-not $sourceColumnsByKey.ContainsKey($key)) { "Railway-only column: $key" }
            }
        )
        if ($schemaDifferences.Count -gt 0) {
            throw "Schema differences found ($($schemaDifferences -join ', ')); merge stopped without changes."
        }

        $unexpectedTargetRows = @($targetRowCounts | ForEach-Object {
            $parts = $_ -split "`t", 2
            if ([long]$parts[1] -gt 0 -and $parts[0] -notin @('users', 'auth_tokens')) { $parts[0] }
        })
        if ($unexpectedTargetRows.Count -gt 0) {
            throw "Railway contains existing application rows outside users/auth_tokens ($($unexpectedTargetRows -join ', ')); merge stopped without changes."
        }

        $conflictingIds = @($conflictingTargetIds | Sort-Object)
        $tokensToDelete = 0
        if ($conflictingIds.Count -gt 0) {
            $idList = $conflictingIds -join ','
            $tokensToDelete = [int](Invoke-MySqlScalar -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql "SELECT COUNT(*) FROM auth_tokens WHERE user_id IN ($idList)")
        }

        Write-Host "Conflicting Railway accounts to remove: $($conflictingIds.Count)"
        Write-Host "Their Railway auth tokens to remove: $tokensToDelete"
        Write-Host "Non-conflicting Railway accounts will be retained. All local application rows will be merged; schema_migrations is skipped."
        $confirmation = Read-Host 'Type MERGE-LOCAL to remove only these conflicting Railway accounts and continue'
        if ($confirmation -cne 'MERGE-LOCAL') { throw 'Merge cancelled; Railway was not changed.' }

        if ($conflictingIds.Count -gt 0) {
            $idList = $conflictingIds -join ','
            [void](Invoke-MySqlScalar -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql "DELETE FROM auth_tokens WHERE user_id IN ($idList); SELECT ROW_COUNT()")
            [void](Invoke-MySqlScalar -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql "DELETE FROM users WHERE id IN ($idList); SELECT ROW_COUNT()")
        }

        Write-Host 'Streaming local table data directly to Railway; no SQL dump file will be saved.'
        Copy-DatabaseDataDirectly -SourceDefaults $localDefaults -TargetDefaults $railwayDefaults

        $targetUsersAfter = [int](Invoke-MySqlScalar -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql 'SELECT COUNT(*) FROM users')
        $targetRowsAfter = @(Invoke-MySqlLines -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql $targetRowCountSql)
        Write-Host "Railway users after merge: $targetUsersAfter"
        Write-Host 'Railway table row counts after merge (table<TAB>rows):'
        $targetRowsAfter | ForEach-Object { Write-Host $_ }
        Write-Host 'Merge finished. Review counts above; auth_tokens are temporary login/reset tokens.'
        return
    }

    if ($sourceTables -lt 1) {
        throw "The local database '$LocalDatabase' has no tables. Nothing was imported."
    }
    if ($sourceUsers -lt 1) {
        throw "The local database '$LocalDatabase' has no customer accounts. Nothing was imported."
    }
    if ($targetTables -ne 0) {
        throw "Railway database '$RailwayDatabase' already has $targetTables table(s). To avoid overwriting anything, this script stopped without importing."
    }

    Write-Host "Source: $LocalDatabase ($sourceTables tables, $sourceUsers customer accounts)"
    Write-Host "Destination: Railway $RailwayDatabase (empty)"
    Write-Host 'Streaming directly to Railway; no SQL dump file will be saved.'
    Copy-DatabaseDirectly -SourceDefaults $localDefaults -TargetDefaults $railwayDefaults

    $targetTablesAfter = [int](Invoke-MySqlScalar -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE'")
    $targetUsersAfter = [int](Invoke-MySqlScalar -DefaultsFile $railwayDefaults -Database $RailwayDatabase -Sql 'SELECT COUNT(*) FROM users')

    if ($targetTablesAfter -ne $sourceTables -or $targetUsersAfter -ne $sourceUsers) {
        throw "Import ran, but verification differs. Local: $sourceTables tables/$sourceUsers users; Railway: $targetTablesAfter tables/$targetUsersAfter users. Do not rerun until the database is inspected."
    }

    Write-Host "Migration completed and verified: $targetTablesAfter tables, $targetUsersAfter customer accounts."
}
finally {
    Remove-Item -LiteralPath $localDefaults, $railwayDefaults -Force -ErrorAction SilentlyContinue
    $localPassword = $null
    $railwayPassword = $null
    $localPasswordSecure.Dispose()
    $railwayPasswordSecure.Dispose()
}
