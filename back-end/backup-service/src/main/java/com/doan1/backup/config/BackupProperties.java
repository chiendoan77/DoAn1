package com.doan1.backup.config;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "backup")
public record BackupProperties(
    Path stateDir, Mysql mysql, Recovery recovery, R2 r2, Schedule schedule) {

  public record Mysql(String host, int port, String username, String password) {
    @Override
    public String toString() {
      return "Mysql[redacted]";
    }
  }

  public record Recovery(String mysqlHost, int mysqlPort, String mysqlRootPassword) {
    @Override
    public String toString() {
      return "Recovery[redacted]";
    }
  }

  public record R2(
      String accountId,
      String accessKeyId,
      String secretAccessKey,
      String restoreAccessKeyId,
      String restoreSecretAccessKey,
      String bucket,
      String endpoint,
      String region) {
    @Override
    public String toString() {
      return "R2[redacted]";
    }
  }

  public record Schedule(long fullBackupSeconds, long binlogArchiveSeconds) {}
}
