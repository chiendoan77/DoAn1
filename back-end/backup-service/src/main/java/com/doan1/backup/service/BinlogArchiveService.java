package com.doan1.backup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

final class BinlogArchiveService {
  private final BackupStateStore stateStore;
  private final MysqlClient mysql;
  private final R2Storage r2;
  private final ObjectMapper objectMapper;
  private final BackupStateOperations state;
  private final BackupLogBuffer logs;

  BinlogArchiveService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state) {
    this(stateStore, mysql, r2, objectMapper, state, new BackupLogBuffer());
  }

  BinlogArchiveService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state,
      BackupLogBuffer logs) {
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.objectMapper = objectMapper;
    this.state = state;
    this.logs = logs;
  }

  List<BackupService.BackupBinlog> listBinlogs() {
    try (S3Client client = r2.openClient(true)) {
      return listBinlogObjects(client);
    } catch (S3Exception exception) {
      throw new IllegalStateException("Could not list archived binlogs.", exception);
    }
  }

  Map<String, Object> performBinlogArchive(List<String> missing) {
    try {
      state.updateStatus(Map.of("archivePhase", "SCANNING"));
      List<Path> closedBinlogs = listClosedBinlogs();
      List<BackupService.BackupBinlog> newlyArchived = new ArrayList<>();
      try (S3Client client = r2.openClient(false)) {
        for (Path path : closedBinlogs) {
          String key = "binlogs/" + path.getFileName();
          String checksum = BackupService.sha256(path);
          if (r2.exists(client, key)
              && checksum.equals(r2.head(client, key).metadata().get("sha256"))) {
            continue;
          }
          r2.upload(client, key, path, "application/octet-stream", Map.of("sha256", checksum));
          HeadObjectResponse uploaded = r2.head(client, key);
          if (!checksum.equals(uploaded.metadata().get("sha256"))) {
            throw new IllegalStateException(
                "Could not verify the SHA256 for " + path.getFileName());
          }
          newlyArchived.add(
              new BackupService.BackupBinlog(
                  path.getFileName().toString(),
                  checksum,
                  Files.size(path),
                  Instant.now().toString()));
          logs.append(
              BackupLogBuffer.Source.BINLOG,
              BackupLogBuffer.Level.OK,
              "Đã archive Binlog " + path.getFileName());
        }

        List<BackupService.BackupBinlog> archivedEntries = listBinlogObjects(client);
        List<String> allNames = new ArrayList<>();
        archivedEntries.forEach(item -> allNames.add(item.file()));
        closedBinlogs.forEach(path -> allNames.add(path.getFileName().toString()));
        List<String> missingSequences =
            BackupService.missingBinlogRanges(allNames.stream().distinct().sorted().toList());
        if (!missingSequences.isEmpty()) {
          missing.addAll(missingSequences);
        }
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("createdAt", Instant.now().toString());
        manifest.put("archived", archivedEntries);
        manifest.put("missingSequences", missingSequences);
        Path manifestPath = stateStore.workDir().resolve("binlog-manifest.json");
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(manifestPath.toFile(), manifest);
        r2.upload(
            client, "metadata/binlog-manifest.json", manifestPath, "application/json", Map.of());
        state.audit(
            "worker", "archive_binlogs", "success", Map.of("newFiles", newlyArchived.size()));
        state.updateStatus(
            BackupService.fields(
                "lastBinlogArchive", manifest,
                "lastBinlogArchiveError", null,
                "missingBinlogs", missing));
        return manifest;
      }
    } catch (Exception exception) {
      logs.append(
          BackupLogBuffer.Source.BINLOG,
          BackupLogBuffer.Level.FAIL,
          "Archive Binlog thất bại: "
              + (exception.getMessage() == null
                  ? exception.getClass().getSimpleName()
                  : exception.getMessage().replaceAll("[\\r\\n]+", " ")));
      throw BackupService.propagate("Binary log archive failed.", exception);
    }
  }

  private List<Path> listClosedBinlogs() throws IOException {
    String status = mysql.query("SHOW MASTER STATUS");
    String currentBinlog = status.isBlank() ? "" : status.split("\\t", 2)[0];
    try (var files = Files.list(Path.of("/var/lib/mysql"))) {
      return files
          .filter(Files::isRegularFile)
          .filter(
              path -> BackupService.BINLOG_NAME.matcher(path.getFileName().toString()).matches())
          .filter(path -> !path.getFileName().toString().equals(currentBinlog))
          .sorted()
          .toList();
    }
  }

  List<BackupService.BackupBinlog> listBinlogObjects(S3Client client) {
    List<BackupService.BackupBinlog> entries = new ArrayList<>();
    for (S3Object object : r2.list(client, "binlogs/")) {
      String file = Path.of(object.key()).getFileName().toString();
      if (!BackupService.BINLOG_NAME.matcher(file).matches()) {
        throw new IllegalStateException("R2 contains an invalid binlog name.");
      }
      String checksum = r2.head(client, object.key()).metadata().get("sha256");
      if (checksum == null || checksum.isBlank() || object.size() <= 0) {
        throw new IllegalStateException("Archived binlog is missing integrity metadata: " + file);
      }
      entries.add(
          new BackupService.BackupBinlog(
              file, checksum, object.size(), object.lastModified().toString()));
    }
    entries.sort(Comparator.comparing(BackupService.BackupBinlog::file));
    return entries;
  }
}
