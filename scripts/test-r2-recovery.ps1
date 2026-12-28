#requires -Version 7.3
[CmdletBinding()]
param(
    [switch]$Fixture,
    [switch]$CoreOnly,
    [ValidatePattern('^[A-Za-z0-9_-]{1,48}$')][string]$Operator = 'local'
)

# Only an explicitly selected synthetic HTTPS fixture is supported. Never source .env.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (!$Fixture) { throw 'Select -Fixture explicitly. Live buckets are not accepted.' }
$root = Split-Path $PSScriptRoot -Parent
$run = 'doan1-dr-d-' + [guid]::NewGuid().ToString('N').Substring(0,12)
$folder = Join-Path $root "target/recovery-drills/$run"
$bucket = Join-Path $folder 'fixture'
$reportFile = Join-Path $folder 'report.json'
$mysqlImage = 'mysql:8.0.46'
$tables = [ordered]@{identity='accounts';profile='provider_profiles';catalog='service_packages';booking='bookings';notification='notifications';review='reviews'}
$context = @{
    COMPOSE_DISABLE_ENV_FILE='1'
    DR_MYSQL_ROOT_PASSWORD=[guid]::NewGuid().ToString('N')
    DR_MYSQL_IMPORT_PASSWORD=[guid]::NewGuid().ToString('N')
    R2_REGION='auto';R2_ACCOUNT_ID='';R2_ENDPOINT='https://fixture-r2:8443'
    R2_RESTORE_ACCESS_KEY_ID='drill-read';R2_RESTORE_SECRET_ACCESS_KEY=[guid]::NewGuid().ToString('N')
    R2_BUCKET='drill-only';DRILL_IMAGE="$run-cli";DRILL_BUCKET_DIR=$bucket
    DRILL_TRUST=(Join-Path $folder 'trust.p12');RECOVERY_EXPECTED_UUID=''
}
$report = [ordered]@{
    id=$run; operator=$Operator; startedUtc=[DateTime]::UtcNow.ToString('o'); status='RUNNING'
    suite=$(if($CoreOnly){'core'}else{'all'}); storage='HTTPS S3 fixture'; liveR2Verified=$false
    lossInterval='fixture only, per target'; serviceReopenTime='not measured'; applicationWritesApproved=$false
    verificationVersion=1
    source=$null; targets=@(); cases=[ordered]@{}; checks=@()
}
$projects = @()
$timer = [Diagnostics.Stopwatch]::StartNew()
New-Item -ItemType Directory -Path $bucket -Force | Out-Null
Write-Host "Evidence $reportFile"

function Save-Evidence {
    $report | ConvertTo-Json -Depth 14 | Set-Content -LiteralPath $reportFile -Encoding utf8NoBOM
}

function Assert-Drill([bool]$Condition, [string]$Reason) {
    if (!$Condition) {
        $report.failureReason=$Reason
        throw $Reason
    }
}

# Independent processes and pipes allow two real CLI contenders, no credentials on argv.
function Start-DrillTool([string]$Tool, [string[]]$Arguments, [hashtable]$Extra=@{}) {
    $info = [Diagnostics.ProcessStartInfo]::new($Tool)
    $info.WorkingDirectory = $root
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $info.RedirectStandardError = $true
    $info.StandardOutputEncoding = $info.StandardErrorEncoding = [Text.Encoding]::UTF8
    foreach ($key in @($info.Environment.Keys)) {
        if ($key -match '^(COMPOSE_|R2_|DR_|RECOVERY_|BACKUP_|MYSQL_|JWT_|DRILL_|JAVA_TOOL_OPTIONS|JDK_JAVA_OPTIONS)') {
            [void]$info.Environment.Remove($key)
        }
    }
    if ($Tool -eq 'docker') {
        foreach ($key in $context.Keys) { $info.Environment[$key] = $context[$key] }
    }
    foreach ($key in $Extra.Keys) { $info.Environment[$key] = $Extra[$key] }
    foreach ($arg in $Arguments) { $info.ArgumentList.Add($arg) }
    $proc = [Diagnostics.Process]::Start($info)
    return @{proc=$proc; stdout=$proc.StandardOutput.ReadToEndAsync(); stderr=$proc.StandardError.ReadToEndAsync()}
}

function Complete-DrillTool($Task, [int]$Timeout=240) {
    $proc = $Task.proc
    try {
        if (!$proc.WaitForExit($Timeout * 1000)) { $proc.Kill($true); throw 'Drill subprocess timeout' }
        return @{ code=$proc.ExitCode; out=$Task.stdout.Result.Trim(); err=$Task.stderr.Result.Trim()
            ms=[long]($proc.ExitTime - $proc.StartTime).TotalMilliseconds }
    } finally { $proc.Dispose() }
}

function Invoke-DrillTool([string]$Tool,[string[]]$Arguments,[hashtable]$Extra=@{}) {
    $res = Complete-DrillTool (Start-DrillTool $Tool $Arguments $Extra) 600
    if ($res.code -ne 0) {
        # Exclude raw SQL, stderr and environment values from the drill report.
        Assert-Drill $false "$Tool $($Arguments[0]) failed with exit $($res.code) at script line $($MyInvocation.ScriptLineNumber)"
    }
    return $res.out
}

function Invoke-DrillDocker([string[]]$Arguments,[hashtable]$Extra=@{}) {
    Invoke-DrillTool 'docker' $Arguments $Extra
}

. (Join-Path $PSScriptRoot 'recovery-drill/fixture.ps1')

function Set-Scenario([string]$Scenario) {
    Set-Content "$bucket/scenario" -Value $Scenario -Encoding ascii
}

function Invoke-TargetSql([string]$Sql) {
    $auth = @{MYSQL_PWD=$context.DR_MYSQL_ROOT_PASSWORD}
    Invoke-DrillDocker ($script:dc + @('exec','-T','-e','MYSQL_PWD','recovery-db','mysql','--protocol=socket',
        '-uroot','--batch','--skip-column-names','-e',$Sql)) $auth
}

function Assert-EmptyTarget {
    $count = Invoke-TargetSql "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name NOT IN ('mysql','sys','information_schema','performance_schema')"
    Assert-Drill ($count -eq '0') 'Refusal left application schemas on a clean target'
}

function New-DrillTarget([string]$Suffix,[string]$Mode) {
    $project = "$run-$Suffix"
    Write-Host "Create $project ($Mode)"
    Set-Scenario normal
    $context.RECOVERY_EXPECTED_UUID=''
    $context.DR_MYSQL_ROOT_PASSWORD=[guid]::NewGuid().ToString('N')
    $context.DR_MYSQL_IMPORT_PASSWORD=[guid]::NewGuid().ToString('N')
    $script:dc = @('compose','-p',$project,'-f','docker/recovery/compose.yml','-f','docker/recovery/compose.r2.yml')
    if ($Mode -eq 'PITR') { $script:dc += @('-f','docker/recovery/compose.pitr.yml') }
    $script:dc += @('-f','scripts/recovery-drill/compose.yml')
    $old = Invoke-DrillDocker @('volume','ls','--filter',"name=$project",'--format','{{.Name}}')
    Assert-Drill (!$old) 'Refusing an existing project volume'
    $script:projects += ,$script:dc
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $script:targetClock = $clock
    $null = Invoke-DrillDocker ($script:dc + @('--profile','check','config','-q'))
    $null = Invoke-DrillDocker ($script:dc + @('up','--no-build','-d','--wait','recovery-db','fixture'))
    $pin = Invoke-DrillDocker ($script:dc + @('exec','-T','recovery-db','cat','/var/lib/mysql/auto.cnf'))
    Assert-Drill ($pin -match '(?m)^server-uuid=([0-9a-f-]{36})\r?$') 'Cannot pin UUID'
    $uuid = $Matches[1]
    $context.RECOVERY_EXPECTED_UUID=$uuid
    $dbId = Invoke-DrillDocker ($script:dc + @('ps','-q','recovery-db'))
    $fixtureId = Invoke-DrillDocker ($script:dc + @('ps','-q','fixture'))
    foreach ($role in @('isolated','r2')) {
        $network = (Invoke-DrillDocker @('network','inspect',"$($project)_$role") | ConvertFrom-Json)[0]
        $id = if ($role -eq 'isolated') { $dbId } else { $fixtureId }
        Assert-Drill ($network.Internal -and (@($network.Containers.PSObject.Properties.Name) -join ',') -eq $id) 'Network is not isolated'
    }
    $ports = Invoke-DrillDocker @('port',$dbId)
    Assert-Drill (!$ports) 'MySQL must not publish any ports'
    Assert-EmptyTarget
    $null = Invoke-TargetSql "UPDATE performance_schema.setup_consumers SET ENABLED='YES' WHERE NAME='events_statements_history_long'"
    $inventory = foreach ($db in $tables.Keys) { "doan1_$db.$($tables[$db])"; "doan1_$db.flyway_schema_history" }
    $script:target = [ordered]@{project=$project;mode=$Mode;uuid=$uuid;fresh=$true;networksInternal=$true
        setupMs=$clock.ElapsedMilliseconds;tablesChecked=@();tablesUnchecked=$inventory}
    $report.targets += $script:target
    Save-Evidence
}

function Save-DrillRequests {
    $fixtureId = Invoke-DrillDocker ($script:dc + @('ps','-q','fixture'))
    $log = Invoke-DrillDocker @('logs',$fixtureId)
    $lines = @($log -split '\r?\n' | Where-Object {$_})
    $requests = @($lines | Where-Object {
        $_ -cmatch '^(GET|HEAD) (metadata|full|binlogs)/[a-zA-Z0-9.-]+ [0-9]{3} \d+$' -and $_ -notmatch 'manifest'
    })
    $requests | Set-Content "$folder/$($script:target.project)-requests.log"
    $script:target.unexpectedRequests=$lines.Count-$requests.Count
    $totalUs = 0L
    $methods = @{GET=0;HEAD=0}
    foreach ($line in $requests) {
        $parts = $line.Split(' ')
        $methods[$parts[0]]++
        if ($parts[0] -eq 'GET') { $totalUs += [long]$parts[3] }
    }
    $script:target.http=$methods
    $script:target.getServerUs=$totalUs
    $script:target.binlogRequests=@($requests -cmatch '^(GET|HEAD) binlogs/').Count
}

function Close-DrillTarget {
    Save-DrillRequests
    Assert-Drill ($script:target.http.GET -gt 0 -and $script:target.http.HEAD -gt 0) 'Missing independent fixture log'
    Assert-Drill ($script:target.unexpectedRequests -eq 0) 'Unexpected request to fixture'
    if ($script:target.mode -eq 'FULL_ONLY') {
        Assert-Drill ($script:target.binlogRequests -eq 0) 'FULL_ONLY accessed a binlog'
    }
    $script:target.mysqlKiB=[long](Invoke-DrillDocker ($script:dc+@('exec','-T','recovery-db','du','-sk','/var/lib/mysql'))).Split([char]9)[0]
    $null = Invoke-DrillDocker ($script:dc + @('--profile','check','down','--timeout','15'))
    $script:target.stopped=$true
    Save-Evidence
}

function Start-DrillCli([string]$Verb,[string]$Cutoff='', [string]$Approval='', [switch]$LowSpace) {
    $command = $script:dc + @('run','--rm','--no-deps','-T')
    if ($LowSpace) { $command += @('-e','DR_LOW_SPACE=1') }
    $command += @('recovery-cli','recovery',$Verb,$script:target.mode,$report.source.backupId)
    if ($script:target.mode -eq 'PITR') {
        if (!$Cutoff) { $Cutoff = $report.source.stop }
        $command += @('--target',$Cutoff)
    }
    if ($Verb -eq 'restore') {
        $command += @('--confirm-plan',$Approval,'--confirm-target',$context.RECOVERY_EXPECTED_UUID)
    }
    $job = Start-DrillTool 'docker' $command
    $job.requested=$Cutoff
    $job.verb=$Verb
    return $job
}

function Confirm-DrillCli($Task,[string]$Case,[string]$Name,[string]$Expected='OK') {
    $result = Complete-DrillTool $Task
    $errorText=$result.err
    $peak=[regex]::Match($errorText,'DR_TMP_BYTES=(\d+)')
    $entry = [ordered]@{case=$Case;test=$Name;project=$script:target.project;verb=$Task.verb
        requested=$Task.requested;exit=$result.code;elapsedMs=$result.ms;tmpPeakBytes=[long]$peak.Groups[1].Value
        expected=$Expected;status='FAIL'}
    $report.checks += $entry
    $isolated = $peak.Success -and $errorText.Contains('DR_ISOLATED')
    $entry.isolated=$isolated
    $entry.reason=@([regex]::Matches($errorText,'(?m)^RECOVERY_[A-Z_]+ [A-Za-z0-9_ .,-]+') |
        ForEach-Object { $_.Value.Trim() })
    # Only the import deliberately disconnected in DR-06 may report an incomplete attempt.
    $shouldWarn = $Case -eq 'DR-06' -and $Name -eq 'interrupted'
    Assert-Drill ($errorText.Contains('RECOVERY_INCOMPLETE') -eq $shouldWarn) "Wrong RECOVERY_INCOMPLETE warning in $Name"
    $success = $result.code -eq 0
    $json = $null
    if ($success -and $Expected -eq 'OK') {
        $json=$result.out | ConvertFrom-Json
        $plan = if ($Task.verb -eq 'plan') {$json} else {$json.plan}
        Assert-Drill ($plan.targetUuid -eq $script:target.uuid -and $plan.project -eq $script:target.project -and
            $plan.backupId -eq $report.source.backupId -and $plan.mode -eq $script:target.mode -and
            $plan.planId -cmatch '^[0-9a-f]{64}$' -and
            "$($plan.binlogStartFile):$($plan.binlogStartPosition)" -eq $report.source.start) "Unbound plan in $Name"
        $entry.planId=$plan.planId
        $entry.sha256=$plan.sha256
        $entry.files=@($plan.files)
        if ($script:target.mode -eq 'PITR') {
            $end="$($plan.replay.stopFile):$($plan.replay.stopPosition)"
            Assert-Drill ($end -eq $report.source.stop -and $plan.replay.archives.Count -eq 3 -and
                $plan.replay.transactions -eq 3) "Wrong PITR boundary in $Name"
            foreach ($i in 0..2) {
                Assert-Drill ($plan.replay.archives[$i].file -ceq $report.source.files[$i].name -and
                    $plan.replay.archives[$i].sha256 -ceq $report.source.files[$i].sha256) 'Binlog differs from source'
            }
            $entry.proven=$end
        } else { $entry.proven='SNAPSHOT' }
        if ($Task.verb -eq 'restore') {
            Assert-Drill ($json.status -eq 'STRUCTURE_VERIFIED' -and $json.appliedThrough -eq $entry.proven) 'Restore failed readback'
            $script:target.restoredSha256=$plan.sha256
        }
    }
    if (!$isolated -or ($Expected -eq 'OK' -and !$success) -or
        ($Expected -ne 'OK' -and ($result.code -ne 1 -or $errorText -notmatch $Expected -or $result.out))) {
        Assert-Drill $false "Unexpected $Name result, exit $($result.code) $($entry.reason)"
    }
    $entry.status='PASS'
    Write-Host "$Case $Name PASS ($($result.ms) ms)"
    Save-Evidence
    return $json
}

function Confirm-Audit([string]$PlanId, [switch]$Interrupted) {
    $path = "/var/lib/backup-worker/attempt-$($script:target.uuid).log"
    $audit = Invoke-DrillDocker ($script:dc + @('run','--rm','--no-deps','-T','--entrypoint','cat','recovery-cli',$path))
    $ids = "$($report.source.backupId) $PlanId"
    $expected = "INCOMPLETE $ids"
    if (!$Interrupted) {
        $expected += "$([char]10)STRUCTURE_VERIFIED $ids"
        if ($script:target.mode -eq 'PITR') { $expected += " PITR $($report.source.stop)" }
    }
    Assert-Drill ($audit.Replace([string][char]13,'') -ceq $expected) 'Unexpected audit history'
    $script:target.audit = @($audit -split '\r?\n')
}

function Confirm-Rows {
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $pitr = $script:target.mode -eq 'PITR'
    $checked = @()
    $counts = [ordered]@{}
    $sql = foreach ($db in $tables.Keys) {
        $name="doan1_$db.$($tables[$db])"
        $history="doan1_$db.flyway_schema_history"
        $checked += @($name,$history)
        $counts[$history]=1
        $counts[$name]=1
        $match="(id=1 AND note='A-$db')"
        if ($pitr -and $db -eq 'identity') {
            $match += " OR (id=2 AND note='B')"
            $counts[$name]=2
        }
        if ($pitr -and $db -eq 'review') {
            $match="($match AND rating=4) OR (id=2 AND note='before-B' AND rating IS NULL)"
            $counts[$name]=2
        }
        "SELECT COUNT(*)=$($counts[$name]) AND SUM($match)=$($counts[$name]) FROM $name;
         SELECT COUNT(*)=1 AND SUM(installed_rank=1 AND version='1' AND checksum=12345 AND success=1)=1 FROM $history;"
    }
    $sql += "SELECT COUNT(*)=$([int]$pitr) FROM information_schema.columns WHERE table_schema='doan1_review' AND table_name='reviews' AND column_name='rating';"
    $readback = (Invoke-TargetSql ($sql -join ' ')) -split '\r?\n'
    Assert-Drill ($readback.Count -eq 13 -and @($readback | Where-Object {$_ -ne '1'}).Count -eq 0) 'Independent verification of A/B/C/D or DDL failed'
    $script:target.tablesChecked=$checked
    $script:target.tablesUnchecked=@()
    $script:target.verifiedCounts=$counts
    $script:target.independentCheckMs=$clock.ElapsedMilliseconds
    $script:target.setupThroughReadbackMs=$script:targetClock.ElapsedMilliseconds
    $script:target.verifiedUtc=[DateTime]::UtcNow.ToString('o')
    # Timers in performance_schema are picoseconds. Only the successful import thread releases the lock.
    $times = Invoke-TargetSql @"
SELECT ROUND((COALESCE(replay_at,check_at)-load_at)/1e9,3),
       ROUND((check_at-COALESCE(replay_at,check_at))/1e9,3),
       ROUND((finish_at-check_at)/1e9,3)
FROM (
 SELECT THREAD_ID,
    MIN(IF(UPPER(SQL_TEXT) LIKE 'CREATE DATABASE%',TIMER_START,NULL)) load_at,
    MIN(IF(UPPER(SQL_TEXT) LIKE '%PSEUDO_SLAVE_MODE=1%',TIMER_START,NULL)) replay_at,
    MIN(IF(UPPER(SQL_TEXT) LIKE 'SET TRANSACTION READ ONLY%',TIMER_START,NULL)) check_at,
    MAX(IF(UPPER(SQL_TEXT) LIKE 'SELECT RELEASE_LOCK%',TIMER_END,NULL)) finish_at
 FROM performance_schema.events_statements_history_long
 GROUP BY THREAD_ID HAVING load_at IS NOT NULL AND check_at IS NOT NULL AND finish_at IS NOT NULL
) timing
"@
    $parts = $times.Split([char]9)
    Assert-Drill ($parts.Count -eq 3 -and [double]$parts[0] -gt 0 -and ([double]$parts[1] -gt 0) -eq $pitr -and
        [double]$parts[2] -gt 0) "Missing MySQL phase measurements ($times)"
    $script:target.importMs=[double]$parts[0]
    $script:target.replayMs=[double]$parts[1]
    $script:target.structureCheckMs=[double]$parts[2]
    $script:target.FULL_RESTORE = if ($pitr) { 'IMPORTED' } else { 'PASS' }
    $script:target.PITR_REPLAY = if ($pitr) { 'PASS' } else { 'NOT_RUN' }
    $script:target.verificationLevel='FIXTURE_CONTENT'
    $script:target.excludedChanges = if ($pitr) { @('delete-C','insert-D') } else {
        @('rating-DDL','before-B','transaction-B','delete-C','insert-D')
    }
    $boundary = if ($pitr) { $report.source.goodMicros } else { $report.source.snapshotObservedMicros }
    $script:target.excludedTailMs = [math]::Round(($report.source.lastCommitMicros-$boundary)/1000.0,3)
}

function Confirm-ServingProbe {
    # A fixture-only service account, without DDL or access to another schema.
    $generated = Invoke-TargetSql "CREATE USER 'drill_probe'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
        GRANT SELECT,INSERT ON doan1_booking.bookings TO 'drill_probe'@'localhost';"
    $secret = $generated.Split([char]9)[2]
    Assert-Drill (![string]::IsNullOrWhiteSpace($secret)) 'Missing probe credentials'
    $probe = "USE doan1_booking; START TRANSACTION;
        SELECT COUNT(*) FROM bookings WHERE id=1 AND note='A-booking';
        INSERT INTO bookings VALUES(900,'probe');
        SELECT COUNT(*) FROM bookings WHERE id=900; ROLLBACK;
        SELECT COUNT(*) FROM bookings WHERE id=900;"
    $readback = Invoke-DrillDocker ($script:dc + @('exec','-T','-e','MYSQL_PWD','recovery-db','mysql',
        '--protocol=socket','-udrill_probe','-B','-N','-e',$probe)) @{MYSQL_PWD=$secret}
    Assert-Drill ($readback -match '^1\r?\n1\r?\n0$') 'Read, write and rollback probe failed'
    $script:target.setupToServiceProbeMs=$script:targetClock.ElapsedMilliseconds
    $script:target.probe='BOOKING_READ_INSERT_ROLLBACK'
    $null = Invoke-TargetSql "DROP USER 'drill_probe'@'localhost'"
}

function Invoke-DrillCase([string]$Id, [scriptblock]$Body) {
    $report.cases[$Id]='RUNNING'
    Save-Evidence
    & $Body
    $report.cases[$Id]='PASS'
    Write-Host "$Id PASS"
    Save-Evidence
}

function Invoke-CleanRestore([string]$Id) {
    $approved = Confirm-DrillCli (Start-DrillCli plan) $Id 'plan'
    Assert-Drill ($approved.sha256 -ceq $report.source.sha256) 'Full SHA differs from source'
    $result = Confirm-DrillCli (Start-DrillCli restore -Approval $approved.planId) $Id 'restore'
    Assert-Drill ($result.plan.planId -ceq $approved.planId) 'Plan changed'
    Confirm-Rows
    Confirm-Audit $approved.planId
    Confirm-ServingProbe
    Close-DrillTarget
}

function Confirm-Refusal([string]$Case, [string]$Scenario, [string]$Reason, [string]$Cutoff='') {
    Set-Scenario $Scenario
    $label = if ($Cutoff) { 'beyond-archive' } else { $Scenario }
    Confirm-DrillCli (Start-DrillCli plan -Cutoff $Cutoff) $Case $label $Reason
    Assert-EmptyTarget
}

function Invoke-FailureCases {
    New-DrillTarget controls PITR
    Invoke-DrillCase DR-04 {
        Confirm-Refusal DR-04 "omit-binlogs/$($report.source.files[0].name)" 'MISSING_START '
        Confirm-Refusal DR-04 "omit-binlogs/$($report.source.files[1].name)" 'BINLOG_GAP_OR_UNPROVEN_TARGET'
        Confirm-Refusal DR-04 wrong-sha 'BINLOG_SHA256_MISMATCH'
        Confirm-Refusal DR-04 corrupt-gzip 'INVALID_GZIP_OR_INSUFFICIENT_SPACE'
        Confirm-Refusal DR-04 normal 'BINLOG_GAP_OR_UNPROVEN_TARGET' $report.source.beyond
    }
    Invoke-DrillCase DR-07 {
        Assert-Drill ($report.cases['DR-01'] -eq 'PASS') 'Missing full-only proof'
        Confirm-Refusal DR-07 full-only 'MISSING_START '
        Confirm-Refusal DR-07 unknown-history 'SOURCE_HISTORY_UNCERTAIN'
    }
    $report.cases['DR-05']='RUNNING'
    Set-Scenario normal
    $context.RECOVERY_EXPECTED_UUID=[guid]::NewGuid().ToString()
    try {
        Confirm-DrillCli (Start-DrillCli plan) DR-05 wrong-uuid 'Server UUID, hostname or account mismatch'
    } finally { $context.RECOVERY_EXPECTED_UUID=$script:target.uuid }
    Assert-EmptyTarget
    $original = Confirm-DrillCli (Start-DrillCli plan) DR-05 before-change
    Set-Scenario changed
    Confirm-DrillCli (Start-DrillCli restore -Approval $original.planId) DR-05 stale-plan 'PLAN_OR_TARGET_CHANGED'
    Assert-EmptyTarget

    $report.cases['DR-06']='RUNNING'
    Confirm-Refusal DR-06 unreadable 'RECOVERY_FAILED Cannot read R2 objects'
    Set-Scenario normal
    Confirm-DrillCli (Start-DrillCli plan -LowSpace) DR-06 exhausted-tmpfs 'INSUFFICIENT_TEMP_SPACE'
    Assert-EmptyTarget
    Set-Scenario slow
    $slow = Confirm-DrillCli (Start-DrillCli plan) DR-06 before-disconnect
    Assert-Drill ($slow.sha256 -ceq $report.source.delayedDumpSha256) 'Wrong delayed dump'
    $report.interruptedUuid=$script:target.uuid
    $job = Start-DrillCli restore -Approval $slow.planId
    $deadline=[DateTime]::UtcNow.AddSeconds(30)
    do {
        Start-Sleep -Milliseconds 400
        $conn = Invoke-TargetSql "SELECT ID FROM information_schema.PROCESSLIST WHERE USER='doan1_import' AND INFO LIKE '%SLEEP(12)%'"
    } until ($conn -or $job.proc.HasExited -or [DateTime]::UtcNow -gt $deadline)
    Assert-Drill ($conn -cmatch '^[1-9][0-9]*$') 'Cannot identify sleeping synthetic import session'
    $null = Invoke-TargetSql "KILL CONNECTION $conn"
    Confirm-DrillCli $job DR-06 interrupted 'RECOVERY_INCOMPLETE'
    Confirm-Audit $slow.planId -Interrupted
    $partial = Invoke-TargetSql 'SELECT COUNT(*) FROM doan1_identity.accounts'
    Assert-Drill ($partial -eq '1') 'Partial import not demonstrated'
    Confirm-DrillCli (Start-DrillCli restore -Approval $slow.planId) DR-06 reuse 'Recovery instance is not empty|Previous import attempt'
    Confirm-Audit $slow.planId -Interrupted
    Close-DrillTarget
}

function Complete-FailureCases {
    Invoke-DrillCase DR-05 {
        New-DrillTarget sentinel PITR
        $plan = Confirm-DrillCli (Start-DrillCli plan) DR-05 before-sentinel
        $null = Invoke-TargetSql 'CREATE DATABASE sentinel; CREATE TABLE sentinel.guard(id INT PRIMARY KEY); INSERT INTO sentinel.guard VALUES (1234);'
        Confirm-DrillCli (Start-DrillCli restore -Approval $plan.planId) DR-05 sentinel 'Recovery instance is not empty'
        $guard = Invoke-TargetSql "SELECT GROUP_CONCAT(id) FROM sentinel.guard; SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name LIKE 'doan1%';"
        Assert-Drill ($guard -match '^1234\r?\n0$') 'Sentinel changed or overlay detected'
        $script:target.sentinelPreserved=$true
        Close-DrillTarget

        New-DrillTarget race PITR
        Set-Scenario slow
        $plan = Confirm-DrillCli (Start-DrillCli plan) DR-05 before-race
        $jobs = @((Start-DrillCli restore -Approval $plan.planId),(Start-DrillCli restore -Approval $plan.planId))
        foreach ($task in $jobs) { Assert-Drill ($task.proc.WaitForExit(120000)) 'Race timeout' }
        $winner, $loser = $jobs | Sort-Object { $_.proc.ExitCode }
        $result = Confirm-DrillCli $winner DR-05 winner
        Assert-Drill ($result.plan.planId -ceq $plan.planId) 'Unexpected concurrent writer'
        Confirm-DrillCli $loser DR-05 blocked 'RECOVERY_TARGET_REJECTED Recovery lock unavailable'
        Confirm-Audit $plan.planId
        Confirm-Rows
        Close-DrillTarget
    }
    Invoke-DrillCase DR-06 {
        Assert-Drill ($script:target.uuid -ne $report.interruptedUuid -and
            $script:target.restoredSha256 -ceq $report.source.delayedDumpSha256) 'Fresh retry of the interrupted dump required'
        $report.retryProject=$script:target.project
    }
    Invoke-DrillCase DR-03 {
        Assert-Drill ($report.source.removed -and $report.targets.Count -eq 5 -and
            $report.cases['DR-01'] -eq 'PASS' -and $report.cases['DR-02'] -eq 'PASS') 'Missing isolation evidence'
        foreach ($dest in $report.targets) {
            Assert-Drill ($dest.stopped -and $dest.fresh -and $dest.networksInternal -and $dest.http.GET -gt 0 -and
                $dest.http.HEAD -gt 0) 'Missing read-only request evidence'
        }
    }
}

foreach ($n in 1..7) { $report.cases["DR-0$n"]='NOT_RUN' }
Save-Evidence
try {
    Initialize-DrillBucket
    $null = Invoke-DrillDocker @('build','-t',$context.DRILL_IMAGE,'--target','backup','--build-arg','SERVICE_MODULE=backup-service','back-end')
    $report.cliImage = Invoke-DrillDocker @('image','inspect','--format','{{.Id}}',$context.DRILL_IMAGE)
    New-DrillSource
    $report.mysqlImage = $mysqlImage
    $report.mysqlImageId = Invoke-DrillDocker @('image','inspect','--format','{{.Id}}',$mysqlImage)
    Save-Evidence
    Invoke-DrillCase DR-01 {
        New-DrillTarget full FULL_ONLY
        Set-Scenario full-only
        Invoke-CleanRestore DR-01
    }
    if (!$CoreOnly) { Invoke-FailureCases }
    Invoke-DrillCase DR-02 {
        New-DrillTarget position PITR
        Confirm-DrillCli (Start-DrillCli plan -Cutoff $report.source.ambiguous) DR-02 same-second 'AMBIGUOUS_SECOND'
        Assert-EmptyTarget
        Invoke-CleanRestore DR-02
    }
    if (!$CoreOnly) { Complete-FailureCases }
    $report.status='PASS'
} catch {
    $report.status='FAIL'
    foreach ($key in @($report.cases.Keys)) {
        if ($report.cases[$key] -eq 'RUNNING') { $report.cases[$key]='FAIL' }
    }
    $report.failureLine=$_.InvocationInfo.ScriptLineNumber
    $report.failureType=$_.Exception.GetType().Name
    if (!$report.Contains('failureReason')) { $report.failureReason="Unhandled $($report.failureType) at line $($report.failureLine)" }
    Save-Evidence
    throw
} finally {
    foreach ($argsForProject in $projects) {
        $name=$argsForProject[2]
        $current = $report.targets | Where-Object { $_.project -eq $name }
        if ($current -and $current.Contains('stopped') -and $current.stopped) { continue }
        # At most one target is active. Preserve filtered HTTP evidence before removing its fixture.
        if ($current -and !$current.Contains('http')) {
            try { Save-DrillRequests } catch { $current.requestLogUnavailable=$true }
        }
        $cleanup = Complete-DrillTool (Start-DrillTool 'docker' ($argsForProject + @('--profile','check','down','--timeout','15')))
        if ($current) { $current.stopped=($cleanup.code -eq 0) }
        if ($cleanup.code -ne 0) { Write-Warning "Check project $name"; $report.status='FAIL' }
    }
    $report.totalMs=$timer.ElapsedMilliseconds
    $report.finishedUtc=[DateTime]::UtcNow.ToString('o')
    Save-Evidence
    Write-Host "$($report.status) $reportFile"
}
if ($report.status -ne 'PASS') { throw 'Check cleanup' }
