package com.doan1.backup.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "backup")
public record BackupProperties(
        Path stateDir,
        Mysql mysql,
        Recovery recovery,
        R2 r2,
        Schedule schedule) {

    public record Mysql(String host, int port, String username, String password) {
    }

    public record Recovery(String mysqlHost, int mysqlPort, String mysqlRootPassword) {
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
    }

    public record Schedule(long fullBackupSeconds, long binlogArchiveSeconds) {
    }
}
