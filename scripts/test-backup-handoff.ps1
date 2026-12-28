#requires -Version 7.3
[CmdletBinding()]
param([switch]$Fixture)

# Exercise the PowerShell rollback path on two disposable databases only.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (!$Fixture) { throw 'Explicit -Fixture required. No external target is supported.' }
$root = Split-Path $PSScriptRoot -Parent
$project = 'doan1-dr-transfer-' + [guid]::NewGuid().ToString('N').Substring(0,12)
$dir = Join-Path $root "target/recovery-drills/$project"
$null = New-Item -ItemType Directory -Path $dir
$dc = @('compose','-p',$project,'-f',(Join-Path $PSScriptRoot 'recovery-drill/handoff.yml'))
$schemas = 'doan1_identity','doan1_profile','doan1_catalog','doan1_booking','doan1_notification','doan1_review'
$report = [ordered]@{project=$project; status='FAIL'; startedUtc=[datetime]::UtcNow.ToString('o')
    powershell=$PSVersionTable.PSVersion.ToString(); rows=[ordered]@{}; cleaned=$false}
$credentials = @{ TEST_SOURCE_SECRET=[guid]::NewGuid().ToString('N')
    TEST_TARGET_SECRET=[guid]::NewGuid().ToString('N'); TEST_BACKUP_SECRET=[guid]::NewGuid().ToString('N')
    COMPOSE_DISABLE_ENV_FILE='1'; MYSQL_PWD=$null }
$previous = @{}
foreach ($key in $credentials.Keys) {
    $previous[$key] = [Environment]::GetEnvironmentVariable($key)
    [Environment]::SetEnvironmentVariable($key,$credentials[$key])
}

function Assert-Handoff([bool]$Condition,[string]$Reason) {
    if (!$Condition) { throw $Reason }
}

function Invoke-HandoffDocker([string[]]$Arguments) {
    $output = & docker @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Docker failed with exit $LASTEXITCODE at line $($MyInvocation.ScriptLineNumber)" }
    return $output
}

function Invoke-HandoffQuery([string]$Service,[string]$Query) {
    $env:MYSQL_PWD = if ($Service -ceq 'mysql') { $env:TEST_SOURCE_SECRET } else { $env:TEST_TARGET_SECRET }
    Invoke-HandoffDocker ($dc + @('exec','-T','-e','MYSQL_PWD',$Service,'mysql','--protocol=socket',
        '-uroot','--default-character-set=utf8mb4','-N','-B','-e',$Query))
}

function Get-HandoffContainer([string]$Service) {
    $ids = @(Invoke-HandoffDocker ($dc + @('ps','-q',$Service)))
    Assert-Handoff ($ids.Count -eq 1 -and $ids[0] -match '^[a-f0-9]{64}$') 'Unexpected container count or ID'
    return $ids[0]
}

function Get-HandoffUuid([string]$Service) {
    $pin = Invoke-HandoffDocker ($dc + @('exec','-T',$Service,'cat','/var/lib/mysql/auto.cnf')) |
        Select-String '^server-uuid=([a-f0-9-]{36})$'
    Assert-Handoff (@($pin).Count -eq 1) 'Missing UUID'
    return $pin.Matches[0].Groups[1].Value
}

function Get-FrozenSourceMark {
    Assert-Handoff ((Get-HandoffContainer 'mysql') -ceq $sourceId) 'Source container changed'
    $state = @(Invoke-HandoffQuery 'mysql' 'SELECT @@server_uuid,@@global.super_read_only,@@global.read_only; SHOW MASTER STATUS')
    Assert-Handoff ($state.Count -eq 2 -and $state[0] -ceq "$sourceUuid`t1`t1") 'Source changed or not frozen'
    return $state[1]
}

function Test-HandoffTarget([string]$ExpectedUuid,[string]$ExpectedHash) {
    if ((Get-HandoffContainer 'mysql-recovery') -cne $targetId) { return $false }
    $check = Invoke-HandoffQuery 'mysql-recovery' "SELECT @@hostname,@@server_uuid,@@server_id,COUNT(*) FROM information_schema.schemata WHERE schema_name NOT IN ('mysql','information_schema','performance_schema','sys')"
    if ($check -cne "$targetName`t$ExpectedUuid`t62`t0" -or $ExpectedUuid -eq $sourceUuid) { return $false }
    $actual = Invoke-HandoffDocker @('exec',$targetId,'sha256sum',$inside)
    return ($actual -split ' ')[0] -eq $ExpectedHash
}

$started = $false
try {
    Write-Host "Evidence $dir/report.json"
    Invoke-HandoffDocker ($dc + @('config','-q'))
    Assert-Handoff (!(Invoke-HandoffDocker ($dc + @('ps','-a','-q')))) 'Project is not empty'
    $started = $true
    Invoke-HandoffDocker ($dc + @('up','--pull','never','--no-build','-d','--wait'))
    $sourceId = Get-HandoffContainer 'mysql'
    $targetId = Get-HandoffContainer 'mysql-recovery'
    $sourceUuid = Get-HandoffUuid 'mysql'
    $targetUuid = Get-HandoffUuid 'mysql-recovery'
    $targetName = "mysql-recovery-$project"
    Assert-Handoff ($sourceUuid -ne $targetUuid -and $sourceId -ne $targetId) 'Same source and target'
    $report.sourceUuid = $sourceUuid
    $report.targetUuid = $targetUuid
    $report.targetName = $targetName
    $report.mysql = Invoke-HandoffQuery 'mysql' 'SELECT VERSION()'
    $grants = Invoke-HandoffQuery 'mysql' "SHOW GRANTS FOR 'fixture_backup'@'%'"
    $global = @($grants | Where-Object {$_ -match ' ON \*\.\* TO '}) -join ' '
    foreach ($privilege in 'LOCK TABLES','RELOAD','REPLICATION CLIENT','SHOW_ROUTINE') {
        Assert-Handoff ($global.Contains($privilege)) "Missing $privilege"
    }
    $sample = 'Tiếng Việt – Đặng Thị Ánh 🧪'
    $utf8Hex = [Convert]::ToHexString([Text.Encoding]::UTF8.GetBytes($sample))
    $binaryHex = '00FF0D0A1A5C2780FE'
    foreach ($schema in $schemas) {
        $grant = @($grants | Where-Object { $_.Replace('\','').Contains($schema) }) -join ' '
        foreach ($privilege in 'SELECT','SHOW VIEW','TRIGGER','EVENT') {
            Assert-Handoff ($grant.Contains($privilege)) "Missing $privilege on $schema"
        }
        Invoke-HandoffQuery 'mysql' "CREATE TABLE $schema.transfer_probe(id INT PRIMARY KEY, label VARCHAR(100), payload VARBINARY(32)) CHARACTER SET utf8mb4; INSERT INTO $schema.transfer_probe VALUES(1,'$sample',X'$binaryHex'),(2,'$schema',X'00')"
    }
    $report.grantsVerified = $true
    Invoke-HandoffQuery 'mysql' 'SET GLOBAL super_read_only=ON'
    $mark = Get-FrozenSourceMark
    $id = [guid]::NewGuid().ToString('N')
    $inside = "/tmp/rollback-$id.sql"
    $dump = Join-Path $dir "rollback-$id.sql"
    $env:MYSQL_PWD = $env:TEST_SOURCE_SECRET
    Invoke-HandoffDocker ($dc + @('exec','-T','-e','MYSQL_PWD','mysql','mysqldump','-uroot',
        '--single-transaction','--source-data=2','--set-gtid-purged=OFF','--default-character-set=utf8mb4',
        '--no-tablespaces','--routines','--triggers','--events','--hex-blob','--skip-add-drop-table',
        "--result-file=$inside",'--databases') + $schemas)
    Assert-Handoff ((Get-FrozenSourceMark) -ceq $mark) 'Source moved during dump'
    $sha = ((Invoke-HandoffDocker @('exec',$sourceId,'sha256sum',$inside)) -split ' ')[0]
    Invoke-HandoffDocker @('cp',"${sourceId}:$inside",$dump)
    Assert-Handoff ($sha -match '^[a-f0-9]{64}$' -and (Get-FileHash -LiteralPath $dump -Algorithm SHA256).Hash -eq $sha) 'SHA256 mismatch on host'
    $text = [IO.File]::ReadAllText($dump,[Text.UTF8Encoding]::new($false,$true))
    $coords = [regex]::Matches($text,"(?m)^-- CHANGE (?:REPLICATION SOURCE TO SOURCE|MASTER TO MASTER)_LOG_FILE='([^']+)', (?:SOURCE|MASTER)_LOG_POS=(\d+);")
    Assert-Handoff ($coords.Count -eq 1 -and $mark.StartsWith("$($coords[0].Groups[1].Value)`t$($coords[0].Groups[2].Value)`t")) 'Unexpected coordinates'
    Assert-Handoff ($text.Contains($sample) -and $text.TrimEnd().Split("`n")[-1].StartsWith('-- Dump completed on')) 'Incomplete or damaged dump'
    $report.sha256 = $sha
    $report.bytes = (Get-Item -LiteralPath $dump).Length
    $report.coordinates = ($mark.Split("`t")[0..1] -join ':')
    Invoke-HandoffDocker @('cp',$dump,"${targetId}:$inside")
    $report.rejectedWrongUuid = !(Test-HandoffTarget $sourceUuid $sha)
    Assert-Handoff $report.rejectedWrongUuid 'Wrong UUID accepted'
    $report.rejectedWrongHash = !(Test-HandoffTarget $targetUuid ('0'*64))
    Assert-Handoff $report.rejectedWrongHash 'Wrong SHA256 accepted'
    Assert-Handoff (Test-HandoffTarget $targetUuid $sha) 'Wrong target, existing data or hash mismatch'
    $env:MYSQL_PWD = $env:TEST_TARGET_SECRET
    Invoke-HandoffDocker ($dc + @('exec','-T','-e','MYSQL_PWD','mysql-recovery','sh','-ec',
        'test ! -t 0 && test ! -t 1 && exec mysql --protocol=socket -uroot --binary-mode --default-character-set=utf8mb4 < "$1"','sh',$inside))
    $report.rejectedNonempty = !(Test-HandoffTarget $targetUuid $sha)
    Assert-Handoff $report.rejectedNonempty 'Non-empty target accepted'
    foreach ($schema in $schemas) {
        $query = "SELECT id,HEX(label),HEX(payload) FROM $schema.transfer_probe ORDER BY id"
        $before = @(Invoke-HandoffQuery 'mysql' $query)
        $after = @(Invoke-HandoffQuery 'mysql-recovery' $query)
        Assert-Handoff ($before.Count -eq 2 -and ($before -join '|') -ceq ($after -join '|') -and
            $after[0] -ceq "1`t$utf8Hex`t$binaryHex") "Row, UTF-8 or binary mismatch on $schema"
        $report.rows[$schema] = $after.Count
    }
    $report.utf8AndBinaryVerified = $true
    $report.status = 'PASS'
} finally {
    try {
        if ($started) {
            Invoke-HandoffDocker ($dc + @('down','--timeout','15'))
            $report.cleaned = !(Invoke-HandoffDocker ($dc + @('ps','-a','-q')))
        }
    } finally {
        foreach ($key in $previous.Keys) { [Environment]::SetEnvironmentVariable($key,$previous[$key]) }
        if (!$report.cleaned) { $report.status = 'FAIL' }
        $report.finishedUtc = [datetime]::UtcNow.ToString('o')
        $report | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $dir 'report.json') -Encoding utf8NoBOM
        Write-Host "$($report.status) $project"
    }
}
if ($report.status -ne 'PASS') { throw 'Handoff check failed' }
