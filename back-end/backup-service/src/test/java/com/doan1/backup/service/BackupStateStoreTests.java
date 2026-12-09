package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BackupStateStoreTests {
    @TempDir
    Path directory;

    @Test
    void readsAndUpdatesExistingWorkerStatusWithoutDroppingFields() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        Path statusFile = directory.resolve("status.json");
        mapper.writeValue(statusFile.toFile(), Map.of(
                "lastFullBackup", Map.of("backupId", "doan1-full-20261209T120000Z"),
                "operationStatus", "SUCCEEDED"));

        BackupStateStore stateStore = new BackupStateStore(mapper, properties());
        stateStore.initialize();
        stateStore.updateStatus(Map.of("lastBinlogArchiveError", "temporary"));
        Map<String, Object> status = stateStore.readStatus();

        assertEquals(Map.of("backupId", "doan1-full-20261209T120000Z"), status.get("lastFullBackup"));
        assertEquals("SUCCEEDED", status.get("operationStatus"));
        assertEquals("temporary", status.get("lastBinlogArchiveError"));
        assertEquals(true, Files.exists(directory.resolve("work")));
    }

    @Test
    void marksInterruptedWorkerJobFailedWhilePreservingBackupData() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        Path statusFile = directory.resolve("status.json");
        mapper.writeValue(statusFile.toFile(), Map.of(
                "lastFullBackup", Map.of("backupId", "doan1-full-20261209T120000Z"),
                "operationStatus", "RUNNING"));

        BackupStateStore stateStore = new BackupStateStore(mapper, properties());
        stateStore.initialize();
        Map<String, Object> status = stateStore.readStatus();

        assertEquals("FAILED", status.get("operationStatus"));
        assertEquals("FAILED", status.get("operationPhase"));
        assertEquals(Map.of("backupId", "doan1-full-20261209T120000Z"), status.get("lastFullBackup"));
    }

    private BackupProperties properties() {
        return new BackupProperties(
                directory,
                new BackupProperties.Mysql("mysql", 3306, "backup", "password"),
                new BackupProperties.Recovery("mysql-recovery", 3306, "recovery-password"),
                new BackupProperties.R2("", "", "", "", "", "", "", "auto"),
                new BackupProperties.Schedule(86400, 60));
    }
}
