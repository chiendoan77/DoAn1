package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

@Service
public class BackupService {
    static final List<String> DATABASES = List.of(
            "doan1_identity",
            "doan1_profile",
            "doan1_catalog",
            "doan1_booking",
            "doan1_notification",
            "doan1_review");

    private static final Logger LOGGER = LoggerFactory.getLogger(BackupService.class);
    private static final Pattern BACKUP_ID = Pattern.compile("doan1-full-\\d{8}T\\d{6}Z");
    private static final Pattern BINLOG_NAME = Pattern.compile("doan1-bin\\.\\d{6}");
    private static final Pattern SOURCE_POSITION = Pattern.compile(
            "CHANGE REPLICATION SOURCE TO SOURCE_LOG_FILE='([^']+)', SOURCE_LOG_POS=(\\d+)");
    private static final Pattern LEGACY_POSITION = Pattern.compile(
            "CHANGE MASTER TO MASTER_LOG_FILE='([^']+)', MASTER_LOG_POS=(\\d+)");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final BackupProperties properties;
    private final BackupStateStore stateStore;
    private final MysqlClient mysql;
    private final R2Storage r2;
    private final ObjectMapper objectMapper;
    private final ExecutorService backupExecutor;
    private final AtomicBoolean jobRunning = new AtomicBoolean();
    private final ReentrantLock operationLock = new ReentrantLock();
    private final Path lockFile;

    public BackupService(
            BackupProperties properties,
            BackupStateStore stateStore,
            MysqlClient mysql,
            R2Storage r2,
            ObjectMapper objectMapper,
            @Qualifier("backupExecutor") ExecutorService backupExecutor) {
        this.properties = properties;
        this.stateStore = stateStore;
        this.mysql = mysql;
        this.r2 = r2;
        this.objectMapper = objectMapper;
        this.backupExecutor = backupExecutor;
        this.lockFile = properties.stateDir().resolve("backup-worker.lock");
    }

    public Map<String, Object> status() {
        try {
            return stateStore.readStatus();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read backup status.", exception);
        }
    }

    public List<BackupMetadata> listBackups() {
        try (S3Client client = r2.openClient(true)) {
            List<BackupMetadata> backups = new ArrayList<>();
            for (S3Object object : r2.list(client, "metadata/")) {
                String key = object.key();
                if (!key.endsWith(".json") || key.endsWith("binlog-manifest.json")) {
                    continue;
                }
                try (InputStream input = client.getObject(request -> request.bucket(r2.bucket()).key(key))) {
                    BackupMetadata metadata = objectMapper.readValue(input, BackupMetadata.class);
                    if (metadata.backupId() == null
                            || !BACKUP_ID.matcher(metadata.backupId()).matches()
                            || metadata.sha256() == null
                            || metadata.sha256().isBlank()
                            || metadata.createdAt() == null
                            || metadata.databases() == null
                            || metadata.binlogStartFile() == null) {
                        throw new IllegalStateException("Invalid backup metadata: " + Path.of(key).getFileName());
                    }
                    backups.add(metadata);
                }
            }
            backups.sort(Comparator.comparing(BackupMetadata::createdAt).reversed());
            return backups;
        } catch (IOException | S3Exception exception) {
            throw new IllegalStateException("Could not list R2 backups.", exception);
        }
    }

    public List<BackupBinlog> listBinlogs() {
        try (S3Client client = r2.openClient(true)) {
            return listBinlogObjects(client);
        } catch (S3Exception exception) {
            throw new IllegalStateException("Could not list archived binlogs.", exception);
        }
    }

    public Map<String, Object> startFullBackup(String actor) {
        return startJob(actor, "full_backup", this::fullBackup);
    }

    public Map<String, Object> startRestore(String actor, String backupId, String targetTime) {
        if (!BACKUP_ID.matcher(backupId).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã backup không hợp lệ.");
        }
        parseOffsetDateTime(targetTime);
        return startJob(actor, "restore_recovery", () -> restoreToRecovery(backupId, targetTime));
    }

    @Scheduled(
            fixedDelayString = "#{T(java.lang.Math).max(30, ${backup.schedule.binlog-archive-seconds:60}) * 1000}",
            initialDelay = 0)
    public void scheduledBinlogArchive() {
        try {
            archiveBinlogs();
        } catch (RuntimeException exception) {
            LOGGER.error("Scheduled binlog archive failed", exception);
        }
    }

    @Scheduled(
            fixedDelayString = "#{T(java.lang.Math).max(300, ${backup.schedule.full-backup-seconds:86400}) * 1000}",
            initialDelay = 0)
    public void scheduledFullBackup() {
        try {
            fullBackup();
        } catch (RuntimeException exception) {
            LOGGER.error("Scheduled full backup failed", exception);
        }
    }

    static BinlogStart extractBinlogStart(byte[] headerBytes) {
        String header = new String(headerBytes, StandardCharsets.UTF_8);
        for (Pattern pattern : List.of(SOURCE_POSITION, LEGACY_POSITION)) {
            Matcher matcher = pattern.matcher(header);
            if (matcher.find()) {
                return new BinlogStart(matcher.group(1), Long.parseLong(matcher.group(2)));
            }
        }
        return null;
    }

    static List<String> missingBinlogRanges(List<String> names) {
        List<Integer> suffixes = names.stream()
                .filter(name -> BINLOG_NAME.matcher(name).matches())
                .map(name -> Integer.parseInt(name.substring(name.lastIndexOf('.') + 1)))
                .sorted()
                .distinct()
                .toList();
        List<String> missing = new ArrayList<>();
        for (int index = 1; index < suffixes.size(); index++) {
            int previous = suffixes.get(index - 1);
            int current = suffixes.get(index);
            if (current != previous + 1) {
                missing.add((previous + 1) + ".." + (current - 1));
            }
        }
        return missing;
    }

    private Map<String, Object> startJob(String actor, String action, Callable<Map<String, Object>> operation) {
        if (!jobRunning.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Đang có thao tác backup hoặc restore khác.");
        }
        String jobId = UUID.randomUUID().toString();
        try {
            updateStatus(fields(
                    "operationId", jobId,
                    "operation", action,
                    "operationStatus", "RUNNING",
                    "operationPhase", "QUEUED",
                    "operationStartedAt", Instant.now().toString(),
                    "operationError", null));
            audit(actor, action, "started", Map.of("jobId", jobId));
            backupExecutor.execute(() -> runJob(actor, action, jobId, operation));
            return Map.of("jobId", jobId, "status", "RUNNING");
        } catch (RuntimeException exception) {
            jobRunning.set(false);
            throw exception;
        }
    }

    private void runJob(String actor, String action, String jobId, Callable<Map<String, Object>> operation) {
        try {
            Map<String, Object> result = operation.call();
            audit(actor, action, "success", Map.of("jobId", jobId, "result", result));
            updateStatus(fields(
                    "operationStatus", "SUCCEEDED",
                    "operationPhase", "COMPLETE",
                    "operationCompletedAt", Instant.now().toString(),
                    "operationResult", result,
                    "operationError", null));
        } catch (Exception exception) {
            LOGGER.error("Background operation {} failed", action, exception);
            recordJobFailure(actor, action, jobId, exception);
            try {
                updateStatus(fields(
                        "operationStatus", "FAILED",
                        "operationPhase", "FAILED",
                        "operationCompletedAt", Instant.now().toString(),
                        "operationError", "Thao tác thất bại. Kiểm tra log backup-service để biết chi tiết."));
            } catch (RuntimeException statusFailure) {
                LOGGER.error("Could not persist failed backup job status", statusFailure);
            }
        } finally {
            jobRunning.set(false);
        }
    }

    private void recordJobFailure(String actor, String action, String jobId, Exception exception) {
        try {
            audit(actor, action, "failure", Map.of("jobId", jobId, "error", message(exception)));
        } catch (RuntimeException auditFailure) {
            LOGGER.error("Could not persist failed backup job audit", auditFailure);
        }
    }

    private Map<String, Object> fullBackup() {
        try {
            return withWorkerLock(this::performFullBackup);
        } catch (RuntimeException exception) {
            LOGGER.error("Full backup failed", exception);
            updateStatus(fields("lastFullBackupError", message(exception)));
            auditWorkerFailure("full_backup", exception);
            throw exception;
        }
    }

    private Map<String, Object> performFullBackup() {
        Path sqlPath = null;
        try {
            updateStatus(Map.of("operationPhase", "DUMPING"));
            String backupId = "doan1-full-" + DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
                    .withZone(ZoneOffset.UTC).format(Instant.now());
            sqlPath = stateStore.workDir().resolve(backupId + ".sql");
            Path gzipPath = stateStore.workDir().resolve(backupId + ".sql.gz");
            mysql.dump(sqlPath);
            byte[] header;
            try (InputStream input = Files.newInputStream(sqlPath)) {
                header = input.readNBytes(512 * 1024);
            }
            BinlogStart start = extractBinlogStart(header);
            if (start == null) {
                throw new IllegalStateException("Could not read the snapshot binlog position from mysqldump.");
            }

            updateStatus(Map.of("operationPhase", "COMPRESSING"));
            try (InputStream input = Files.newInputStream(sqlPath);
                 OutputStream output = new GZIPOutputStream(Files.newOutputStream(gzipPath))) {
                input.transferTo(output);
            }
            Files.deleteIfExists(sqlPath);
            sqlPath = null;

            BackupMetadata metadata = new BackupMetadata(
                    1,
                    backupId,
                    Instant.now().toString(),
                    sha256(gzipPath),
                    Files.size(gzipPath),
                    DATABASES,
                    start.file(),
                    start.position());
            Path metadataPath = stateStore.workDir().resolve(backupId + ".json");
            Path shaPath = stateStore.workDir().resolve(backupId + ".sha256");
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(metadataPath.toFile(), metadata);
            Files.writeString(shaPath, metadata.sha256() + "  " + gzipPath.getFileName() + "\n", StandardCharsets.UTF_8);

            updateStatus(Map.of("operationPhase", "UPLOADING_FULL"));
            try (S3Client client = r2.openClient(false)) {
                String fullKey = "full/" + gzipPath.getFileName();
                String metadataKey = "metadata/" + metadataPath.getFileName();
                String shaKey = "metadata/" + backupId + ".sha256";
                r2.upload(client, fullKey, gzipPath, "application/gzip", Map.of());
                r2.upload(client, shaKey, shaPath, "text/plain", Map.of());
                verifyUploadedObject(client, fullKey, Files.size(gzipPath));
                verifyUploadedObject(client, shaKey, Files.size(shaPath));
                r2.upload(client, metadataKey, metadataPath, "application/json", Map.of());
                verifyUploadedObject(client, metadataKey, Files.size(metadataPath));
            }
            Map<String, Object> metadataMap = objectMapper.convertValue(metadata, MAP_TYPE);
            audit("worker", "full_backup", "success", Map.of("backupId", backupId, "sha256", metadata.sha256()));
            updateStatus(fields(
                    "lastFullBackup", metadataMap,
                    "lastFullBackupError", null,
                    "operationPhase", "COMPLETE"));
            return metadataMap;
        } catch (Exception exception) {
            if (sqlPath != null) {
                deleteAfterFailure(sqlPath);
            }
            throw propagate("Full backup failed.", exception);
        }
    }

    private Map<String, Object> archiveBinlogs() {
        List<String> missing = new ArrayList<>();
        try {
            return withWorkerLock(() -> performBinlogArchive(missing));
        } catch (RuntimeException exception) {
            missing.add(message(exception));
            LOGGER.error("Binary log archive failed", exception);
            updateStatus(fields("lastBinlogArchiveError", message(exception), "missingBinlogs", missing));
            auditWorkerFailure("archive_binlogs", exception);
            throw exception;
        }
    }

    private Map<String, Object> performBinlogArchive(List<String> missing) {
        try {
            updateStatus(Map.of("archivePhase", "SCANNING"));
            List<Path> closedBinlogs = listClosedBinlogs();
            List<BackupBinlog> newlyArchived = new ArrayList<>();
            try (S3Client client = r2.openClient(false)) {
                for (Path path : closedBinlogs) {
                    String key = "binlogs/" + path.getFileName();
                    String checksum = sha256(path);
                    if (r2.exists(client, key)
                            && checksum.equals(r2.head(client, key).metadata().get("sha256"))) {
                        continue;
                    }
                    r2.upload(client, key, path, "application/octet-stream", Map.of("sha256", checksum));
                    HeadObjectResponse uploaded = r2.head(client, key);
                    if (!checksum.equals(uploaded.metadata().get("sha256"))) {
                        throw new IllegalStateException("Could not verify the SHA256 for " + path.getFileName());
                    }
                    newlyArchived.add(new BackupBinlog(
                            path.getFileName().toString(), checksum, Files.size(path), Instant.now().toString()));
                }

                List<BackupBinlog> archivedEntries = listBinlogObjects(client);
                List<String> allNames = new ArrayList<>();
                archivedEntries.forEach(item -> allNames.add(item.file()));
                closedBinlogs.forEach(path -> allNames.add(path.getFileName().toString()));
                List<String> missingSequences = missingBinlogRanges(allNames.stream().distinct().sorted().toList());
                if (!missingSequences.isEmpty()) {
                    missing.addAll(missingSequences);
                }
                Map<String, Object> manifest = new LinkedHashMap<>();
                manifest.put("createdAt", Instant.now().toString());
                manifest.put("archived", archivedEntries);
                manifest.put("missingSequences", missingSequences);
                Path manifestPath = stateStore.workDir().resolve("binlog-manifest.json");
                objectMapper.writerWithDefaultPrettyPrinter().writeValue(manifestPath.toFile(), manifest);
                r2.upload(client, "metadata/binlog-manifest.json", manifestPath, "application/json", Map.of());
                audit("worker", "archive_binlogs", "success", Map.of("newFiles", newlyArchived.size()));
                updateStatus(fields(
                        "lastBinlogArchive", manifest,
                        "lastBinlogArchiveError", null,
                        "missingBinlogs", missing));
                return manifest;
            }
        } catch (Exception exception) {
            throw propagate("Binary log archive failed.", exception);
        }
    }

    private List<Path> listClosedBinlogs() throws IOException {
        String status = mysql.query("SHOW MASTER STATUS");
        String currentBinlog = status.isBlank() ? "" : status.split("\\t", 2)[0];
        try (var files = Files.list(Path.of("/var/lib/mysql"))) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> BINLOG_NAME.matcher(path.getFileName().toString()).matches())
                    .filter(path -> !path.getFileName().toString().equals(currentBinlog))
                    .sorted()
                    .toList();
        }
    }

    private List<BackupBinlog> listBinlogObjects(S3Client client) {
        List<BackupBinlog> entries = new ArrayList<>();
        for (S3Object object : r2.list(client, "binlogs/")) {
            String file = Path.of(object.key()).getFileName().toString();
            if (!BINLOG_NAME.matcher(file).matches()) {
                throw new IllegalStateException("R2 contains an invalid binlog name.");
            }
            String checksum = r2.head(client, object.key()).metadata().get("sha256");
            if (checksum == null || checksum.isBlank() || object.size() <= 0) {
                throw new IllegalStateException("Archived binlog is missing integrity metadata: " + file);
            }
            entries.add(new BackupBinlog(file, checksum, object.size(), object.lastModified().toString()));
        }
        entries.sort(Comparator.comparing(BackupBinlog::file));
        return entries;
    }

    private Map<String, Object> restoreToRecovery(String backupId, String targetTime) {
        try {
            mysql.executePrimarySql("FLUSH BINARY LOGS");
            archiveBinlogs();
            return withWorkerLock(() -> performRestore(backupId, targetTime));
        } catch (RuntimeException exception) {
            LOGGER.error("PITR restore failed", exception);
            updateStatus(fields("lastRestoreError", message(exception)));
            auditWorkerFailure("restore_recovery", exception);
            throw exception;
        }
    }

    private Map<String, Object> performRestore(String backupId, String targetTime) {
        Path sqlPath = stateStore.workDir().resolve(backupId + "-restore.sql");
        Path replayPath = stateStore.workDir().resolve(backupId + "-replay.sql");
        try {
            OffsetDateTime target = parseOffsetDateTime(targetTime);
            updateStatus(Map.of("operationPhase", "DOWNLOADING_BACKUP"));
            BackupDownload backup = downloadFullBackup(backupId);
            OffsetDateTime createdAt = parseOffsetDateTime(backup.metadata().createdAt());
            if (target.isBefore(createdAt)) {
                throw new IllegalArgumentException("Thời điểm PITR phải bằng hoặc sau thời điểm Full Backup.");
            }
            String targetUtc = target.withOffsetSameInstant(ZoneOffset.UTC)
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            updateStatus(Map.of("operationPhase", "VERIFYING_BACKUP"));
            try (InputStream input = new GZIPInputStream(Files.newInputStream(backup.archive()));
                 OutputStream output = Files.newOutputStream(sqlPath)) {
                input.transferTo(output);
            }

            List<BackupBinlog> binlogEntries;
            Map<String, Object> result = new LinkedHashMap<>();
            try (S3Client client = r2.openClient(true)) {
                updateStatus(Map.of("operationPhase", "VERIFYING_BINLOGS"));
                binlogEntries = listBinlogObjects(client);
                if (binlogEntries.isEmpty()) {
                    throw new IllegalStateException("Không có Binlog đã archive để phục hồi.");
                }
                OffsetDateTime latestArchiveTime = parseOffsetDateTime(
                        binlogEntries.get(binlogEntries.size() - 1).lastModified());
                if (target.isAfter(latestArchiveTime)) {
                    throw new IllegalArgumentException("Thời điểm cần khôi phục vượt quá dữ liệu Binlog đã archive.");
                }

                List<String> names = binlogEntries.stream().map(BackupBinlog::file).toList();
                int startIndex = names.indexOf(backup.metadata().binlogStartFile());
                if (startIndex < 0) {
                    throw new IllegalStateException("Thiếu binlog bắt đầu: " + backup.metadata().binlogStartFile());
                }
                List<BackupBinlog> relevant = binlogEntries.subList(startIndex, names.size());
                List<String> gaps = missingBinlogRanges(relevant.stream().map(BackupBinlog::file).toList());
                if (!gaps.isEmpty()) {
                    throw new IllegalStateException("Thiếu Binlog sequence: " + String.join(", ", gaps));
                }

                Map<String, String> checksums = new HashMap<>();
                relevant.forEach(item -> checksums.put(item.file(), item.sha256()));
                List<Path> downloaded = new ArrayList<>();
                for (BackupBinlog item : relevant) {
                    Path path = stateStore.workDir().resolve(item.file());
                    r2.download(client, "binlogs/" + item.file(), path);
                    if (!sha256(path).equals(checksums.get(item.file()))) {
                        throw new IllegalStateException("SHA256 Binlog không khớp: " + item.file());
                    }
                    downloaded.add(path);
                }
                if (downloaded.isEmpty()) {
                    throw new IllegalStateException("Không tìm thấy binlog cần thiết.");
                }

                updateStatus(Map.of("operationPhase", "PREPARING_RECOVERY"));
                String resetSql = DATABASES.stream()
                        .map(database -> "DROP DATABASE IF EXISTS `" + database + "`")
                        .collect(java.util.stream.Collectors.joining("; ")) + ";";
                mysql.resetRecoveryDatabases(resetSql);
                updateStatus(Map.of("operationPhase", "IMPORTING_FULL_BACKUP"));
                mysql.importRecoverySql(sqlPath);

                updateStatus(Map.of("operationPhase", "REPLAYING_BINLOGS"));
                mysql.replayBinlogs(targetUtc, backup.metadata().binlogStartPosition(), downloaded, replayPath);
                mysql.applyRecoveryReplay(replayPath);
                result.put("backupId", backupId);
                result.put("targetTime", targetTime);
                result.put("recoveryHost", properties.recovery().mysqlHost());
                result.put("binlogFilesConsidered", downloaded.stream()
                        .map(path -> path.getFileName().toString())
                        .toList());
            }
            updateStatus(fields("lastRestore", result, "lastRestoreError", null));
            return result;
        } catch (Exception exception) {
            throw propagate("PITR restore failed.", exception);
        } finally {
            deleteAfterFailure(sqlPath);
            deleteAfterFailure(replayPath);
        }
    }

    private BackupDownload downloadFullBackup(String backupId) {
        if (!BACKUP_ID.matcher(backupId).matches()) {
            throw new IllegalArgumentException("Mã backup không hợp lệ.");
        }
        Path metadataPath = stateStore.workDir().resolve(backupId + ".json");
        Path archivePath = stateStore.workDir().resolve(backupId + ".sql.gz");
        try (S3Client client = r2.openClient(true)) {
            r2.download(client, "metadata/" + backupId + ".json", metadataPath);
            BackupMetadata metadata = objectMapper.readValue(metadataPath.toFile(), BackupMetadata.class);
            if (!backupId.equals(metadata.backupId())
                    || metadata.sha256() == null
                    || !metadata.sha256().matches("[a-fA-F0-9]{64}")
                    || metadata.binlogStartPosition() < 4
                    || metadata.binlogStartFile() == null
                    || !BINLOG_NAME.matcher(metadata.binlogStartFile()).matches()) {
                throw new IllegalStateException("Metadata full backup không hợp lệ.");
            }
            r2.download(client, "full/" + backupId + ".sql.gz", archivePath);
            if (!sha256(archivePath).equalsIgnoreCase(metadata.sha256())) {
                throw new IllegalStateException("SHA256 full backup không khớp.");
            }
            return new BackupDownload(metadata, archivePath);
        } catch (IOException | S3Exception exception) {
            throw new IllegalStateException("Could not download the full backup.", exception);
        }
    }

    private void verifyUploadedObject(S3Client client, String key, long expectedSize) {
        if (r2.head(client, key).contentLength() != expectedSize) {
            throw new IllegalStateException("Upload object không đầy đủ: " + key);
        }
    }

    private String sha256(Path path) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(path)) {
                byte[] buffer = new byte[1024 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, count);
                }
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not calculate SHA256.", exception);
        }
    }

    private <T> T withWorkerLock(Callable<T> action) {
        operationLock.lock();
        try {
            Files.createDirectories(lockFile.getParent());
            try (FileChannel channel = FileChannel.open(
                    lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                return action.call();
            }
        } catch (Exception exception) {
            throw propagate("Could not acquire the backup worker lock.", exception);
        } finally {
            operationLock.unlock();
        }
    }

    private void updateStatus(Map<String, ?> updates) {
        try {
            stateStore.updateStatus(updates);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not persist backup status.", exception);
        }
    }

    private void audit(String actor, String action, String result, Map<String, ?> details) {
        try {
            stateStore.audit(actor, action, result, details);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not persist backup audit record.", exception);
        }
    }

    private void auditWorkerFailure(String action, Exception exception) {
        try {
            stateStore.audit("worker", action, "failure", Map.of("error", message(exception)));
        } catch (IOException auditFailure) {
            LOGGER.error("Could not persist backup failure audit", auditFailure);
        }
    }

    private void deleteAfterFailure(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            LOGGER.warn("Could not remove temporary backup file {}", path.getFileName(), exception);
        }
    }

    private static OffsetDateTime parseOffsetDateTime(String value) {
        try {
            return OffsetDateTime.parse(value);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Thời điểm cần múi giờ rõ ràng.", exception);
        }
    }

    private static RuntimeException propagate(String message, Exception exception) {
        if (exception instanceof RuntimeException runtimeException) {
            return runtimeException;
        }
        return new IllegalStateException(message, exception);
    }

    private static String message(Exception exception) {
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    private static Map<String, Object> fields(Object... pairs) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            fields.put((String) pairs[index], pairs[index + 1]);
        }
        return fields;
    }

    record BinlogStart(String file, long position) {
    }

    record BackupMetadata(
            int schemaVersion,
            String backupId,
            String createdAt,
            String sha256,
            long sizeBytes,
            List<String> databases,
            String binlogStartFile,
            long binlogStartPosition) {
    }

    record BackupBinlog(String file, String sha256, long sizeBytes, String lastModified) {
    }

    private record BackupDownload(BackupMetadata metadata, Path archive) {
    }
}
