# The writer runs only before the drill. No object storage service is mounted on the source.
function Get-DrillHash([byte[]]$Bytes) {
    [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($Bytes)).ToLowerInvariant()
}

function Write-DrillDump([string]$Variant, [byte[]]$Sql, $Metadata) {
    $dir = Join-Path $bucket $Variant
    New-Item -ItemType Directory -Force "$dir/full","$dir/metadata" | Out-Null
    $buffer = [IO.MemoryStream]::new()
    $gzip = [IO.Compression.GzipStream]::new($buffer,[IO.Compression.CompressionMode]::Compress)
    try { $gzip.Write($Sql,0,$Sql.Length) } finally { $gzip.Dispose() }
    $body = $buffer.ToArray()
    $buffer.Dispose()
    if ($Variant -eq 'corrupt-gzip') { $body[0] = 0 }
    $copy = $Metadata.Clone()
    $copy.sha256 = Get-DrillHash $body
    $copy.sizeBytes = $body.Length
    [IO.File]::WriteAllBytes("$dir/full/$($copy.backupId).sql.gz",$body)
    $copy | ConvertTo-Json | Set-Content "$dir/metadata/$($copy.backupId).json" -Encoding utf8NoBOM
    return $copy
}

function Invoke-SourceSql([string]$Sql) {
    Invoke-DrillDocker @('exec','-e','MYSQL_PWD',$source,'mysql','-uroot','--protocol=socket','-N','-B','-e',$Sql) $sourceEnv
}

function Get-CommitMicros([byte[]]$Log, [int]$Offset) {
    # The timestamp is the seven-byte field in a MySQL 8 anonymous GTID event.
    Assert-Drill ($Log[$Offset+4] -eq 34) 'Expected anonymous GTID before transaction'
    return ([BitConverter]::ToInt64($Log,$Offset+19+42) -band 0x007fffffffffffffL)
}

function New-DrillSource {
    $source = "$run-source"
    $sourceKey = [guid]::NewGuid().ToString('N')
    $sourceEnv = @{MYSQL_ROOT_PASSWORD=$sourceKey; MYSQL_PWD=$sourceKey}
    $dir = "$bucket/objects/binlogs"
    New-Item -ItemType Directory -Force $dir | Out-Null
    $null = Invoke-DrillDocker @('run','-d','--rm','--name',$source,'--network','none',
        '--tmpfs','/var/lib/mysql','-e','MYSQL_ROOT_PASSWORD',$mysqlImage,
        '--server-id=31','--log-bin=doan1-bin','--binlog-format=ROW','--binlog-row-image=FULL') $sourceEnv
    try {
        # Ignore the socket-only temporary MySQL used by the official image during initialization.
        $null = Invoke-DrillDocker @('exec','-e','MYSQL_PWD',$source,'bash','-c',
            'for i in {1..100}; do if [[ $(cat /proc/1/comm) == mysqld ]] && mysql -uroot -e "SELECT 1" >/dev/null 2>&1; then exit 0; fi; sleep 1; done; exit 1') $sourceEnv
        $sql = foreach ($db in $tables.Keys) {
            $table = $tables[$db]
            "CREATE DATABASE doan1_$db; USE doan1_$db;
             CREATE TABLE flyway_schema_history(installed_rank INT PRIMARY KEY,version VARCHAR(20),checksum INT,success TINYINT NOT NULL);
             INSERT INTO flyway_schema_history VALUES(1,'1',12345,1);
             CREATE TABLE $table(id INT PRIMARY KEY,note VARCHAR(64) NOT NULL);
             INSERT INTO $table VALUES(1,'A-$db');"
        }
        $null = Invoke-SourceSql (($sql -join ' ')+' FLUSH BINARY LOGS;')
        $start = (Invoke-SourceSql 'SHOW MASTER STATUS').Split([char]9)
        $id = Invoke-SourceSql "SELECT DATE_FORMAT(UTC_TIMESTAMP(),'doan1-full-%Y%m%dT%H%i%sZ')"
        $databases = @($tables.Keys | ForEach-Object {"doan1_$_"})
        $null = Invoke-DrillDocker (@('exec','-e','MYSQL_PWD',$source,'mysqldump','-uroot','--single-transaction',
            '--source-data=2','--routines','--triggers','--events','--no-tablespaces','--set-gtid-purged=OFF',
            '--result-file=/tmp/snapshot.sql','--databases') + $databases) $sourceEnv
        $null = Invoke-DrillDocker @('cp',"$($source):/tmp/snapshot.sql","$folder/source.sql")
        $raw = [IO.File]::ReadAllBytes("$folder/source.sql")
        $snapshotMicros = [long](Invoke-SourceSql 'SELECT CAST(UNIX_TIMESTAMP(NOW(6))*1000000 AS UNSIGNED)')
        $after = (Invoke-SourceSql 'SHOW MASTER STATUS').Split([char]9)
        Assert-Drill ($start[0] -ceq $after[0] -and $start[1] -eq $after[1]) 'Source changed during snapshot'
        $metadata = @{schemaVersion=1;backupId=$id;createdAt=[DateTime]::UtcNow.ToString('o')
            databases=$databases;binlogStartFile=$start[0];binlogStartPosition=[long]$start[1]}
        $meta = Write-DrillDump 'objects' $raw $metadata
        $null = Write-DrillDump 'corrupt-gzip' $raw $metadata
        # Use the exact same delayed dump for the interrupted attempt and the concurrent retry.
        $slow = [Text.Encoding]::UTF8.GetString($raw).Replace('-- Dump completed on',"DO SLEEP(12);$([char]10)-- Dump completed on")
        $retry = Write-DrillDump slow ([Text.Encoding]::UTF8.GetBytes($slow)) $metadata
        # Three files, including a full middle file. B spans two schemas. Put C immediately after B.
        $changes = @"
USE doan1_review;
ALTER TABLE reviews ADD COLUMN rating INT NULL;
FLUSH BINARY LOGS;
INSERT INTO reviews(id,note) VALUES(2,'before-B');
FLUSH BINARY LOGS;
DO SLEEP(1.05-MICROSECOND(SYSDATE(6))/1000000);
SHOW MASTER STATUS;
START TRANSACTION;
UPDATE reviews SET rating=4 WHERE id=1;
INSERT INTO doan1_identity.accounts(id,note) VALUES(2,'B');
COMMIT;
SHOW MASTER STATUS;
DELETE FROM doan1_identity.accounts WHERE id=1;
SHOW MASTER STATUS;
DO SLEEP(1.1);
INSERT INTO doan1_identity.accounts(id,note) VALUES(3,'D');
SHOW MASTER STATUS;
FLUSH BINARY LOGS;
"@
        $positions = (Invoke-SourceSql $changes).Split([char]10)
        Assert-Drill ($positions.Count -eq 4) 'Missing transaction coordinates'
        $last = $positions[1].Split([char]9)
        $firstNo = [int]$start[0].Split('.')[1]
        $files = @()
        foreach ($n in $firstNo..($firstNo+2)) {
            $file = "doan1-bin.{0:d6}" -f $n
            $null = Invoke-DrillDocker @('exec',$source,'cp',"/var/lib/mysql/$file","/tmp/$file")
            $null = Invoke-DrillDocker @('cp',"$($source):/tmp/$file","$dir/$file")
            $files += @{name=$file;sha256=(Get-FileHash "$dir/$file").Hash.ToLowerInvariant();bytes=(Get-Item "$dir/$file").Length}
        }
        Assert-Drill ($last[0] -eq $files[2].name) 'Unexpected file rotation'
        $log = [IO.File]::ReadAllBytes("$dir/$($last[0])")
        $good = Get-CommitMicros $log ([int]$positions[0].Split([char]9)[1])
        $bad = Get-CommitMicros $log ([int]$last[1])
        $tail = Get-CommitMicros $log ([int]$positions[2].Split([char]9)[1])
        Assert-Drill ($tail -gt $bad -and $good -gt $snapshotMicros) 'Invalid fixture transaction times'
        $second = [long][Math]::Floor($good/1000000)
        Assert-Drill ($second -eq [Math]::Floor($bad/1000000) -and $bad -gt $good) 'B and C must commit in the same second'
        $sourceCheck = Invoke-SourceSql "SELECT GROUP_CONCAT(id ORDER BY id) FROM doan1_identity.accounts"
        Assert-Drill ($sourceCheck -eq '2,3') 'Source did not commit the delete and later insert'
        $report.source = @{backupId=$id;sha256=$meta.sha256;bytes=$meta.sizeBytes;files=$files
            start=("$($start[0]):$($start[1])");stop=("$($last[0]):$($last[1])")
            snapshotObservedMicros=$snapshotMicros;goodMicros=$good;deleteMicros=$bad;lastCommitMicros=$tail
            ambiguous=[DateTimeOffset]::FromUnixTimeSeconds($second).ToString("yyyy-MM-dd'T'HH:mm:ss'Z'")
            beyond=[DateTimeOffset]::FromUnixTimeSeconds($second+3600).ToString("yyyy-MM-dd'T'HH:mm:ss'Z'")
            committedDeleteAndD=$true;delayedDumpSha256=$retry.sha256}
    } finally {
        $null = Invoke-DrillDocker @('stop',$source)
    }
    Assert-Drill (!(Invoke-DrillDocker @('ps','-a','--filter',"name=^/$source$",'--format','{{.Names}}'))) 'Source still exists'
    $report.source.removed=$true
}

function Initialize-DrillBucket {
    $null = Invoke-DrillTool 'javac' @('--release','21','-d',$bucket,"$PSScriptRoot/ReadOnlyBucket.java")
    $null = Invoke-DrillTool 'keytool' @('-genkeypair','-alias','drill','-dname','CN=fixture-r2','-ext',
        'SAN=dns:fixture-r2','-keyalg','RSA','-validity','2','-keystore',"$bucket/server.p12",'-storepass','changeit')
    $null = Invoke-DrillTool 'keytool' @('-exportcert','-alias','drill','-keystore',"$bucket/server.p12",
        '-storepass','changeit','-file',"$folder/server.cer")
    $null = Invoke-DrillTool 'keytool' @('-importcert','-noprompt','-alias','drill','-file',"$folder/server.cer",
        '-storepass','changeit','-keystore',$context.DRILL_TRUST)
    Set-Content "$bucket/scenario" 'normal' -Encoding ascii
}
