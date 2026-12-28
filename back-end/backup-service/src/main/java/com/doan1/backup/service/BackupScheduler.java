package com.doan1.backup.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class BackupScheduler {
  private static final Logger LOGGER = LoggerFactory.getLogger(BackupScheduler.class);
  private final BackupService backups;
  private final BackupMetrics metrics;

  public BackupScheduler(BackupService backups, BackupMetrics metrics) {
    this.backups = backups;
    this.metrics = metrics;
  }

  @Scheduled(
      fixedDelayString =
          "#{T(java.lang.Math).max(30, ${backup.schedule.binlog-archive-seconds:60}) * 1000}",
      initialDelay = 0)
  public void scheduledBinlogArchive() {
    try {
      metrics.measure("archive_binlogs", true, () -> backups.archiveBinlogs(false));
    } catch (RuntimeException exception) {
      LOGGER.error("Scheduled binlog archive failed {}", BackupService.message(exception));
    }
  }

  @Scheduled(
      fixedDelayString =
          "#{T(java.lang.Math).max(300, ${backup.schedule.full-backup-seconds:86400}) * 1000}",
      initialDelay = 0)
  public void scheduledFullBackup() {
    try {
      metrics.measure("full_backup", true, backups::fullBackup);
    } catch (RuntimeException exception) {
      LOGGER.error("Scheduled full backup failed {}", BackupService.message(exception));
    }
  }
}
