package com.doan1.backup.service;

import com.doan1.backup.service.BackupService.BackupMetadata;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

final class BackupMetadataReader {
  private final R2Storage r2;
  private final ObjectMapper objectMapper;

  BackupMetadataReader(R2Storage r2, ObjectMapper objectMapper) {
    this.r2 = r2;
    this.objectMapper = objectMapper;
  }

  List<BackupMetadata> listBackups() {
    try (S3Client client = r2.openClient(true)) {
      List<BackupMetadata> backups = new ArrayList<>();
      for (S3Object object : r2.list(client, "metadata/")) {
        String key = object.key();
        if (!key.endsWith(".json") || key.equals(ArchiveGuard.MANIFEST)) {
          continue;
        }
        try (InputStream input =
            client.getObject(request -> request.bucket(r2.bucket()).key(key))) {
          BackupMetadata metadata = objectMapper.readValue(input, BackupMetadata.class);
          if (metadata.schemaVersion() != 1
              || metadata.backupId() == null
              || !key.equals("metadata/" + metadata.backupId() + ".json")
              || !BackupService.BACKUP_ID.matcher(metadata.backupId()).matches()
              || metadata.sha256() == null
              || !metadata.sha256().matches("[a-fA-F0-9]{64}")
              || metadata.sizeBytes() <= 0
              || metadata.createdAt() == null
              || metadata.databases() == null
              || metadata.databases().size() != BackupService.DATABASES.size()
              || !metadata.databases().containsAll(BackupService.DATABASES)
              || metadata.binlogStartFile() == null
              || !BackupService.BINLOG_NAME.matcher(metadata.binlogStartFile()).matches()) {
            throw new IllegalStateException("Invalid backup metadata.");
          }
          BackupService.parseOffsetDateTime(metadata.createdAt());
          backups.add(metadata);
        }
      }
      backups.sort(Comparator.comparing(BackupMetadata::createdAt).reversed());
      return backups;
    } catch (IOException | S3Exception exception) {
      throw new IllegalStateException("Could not list R2 backups.", exception);
    }
  }
}
