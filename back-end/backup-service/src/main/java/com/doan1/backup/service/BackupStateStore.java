package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class BackupStateStore {
    private static final TypeReference<Map<String, Object>> STATUS_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;
    private final Path stateDir;
    private final Path workDir;
    private final Path statusFile;
    private final Path auditFile;

    public BackupStateStore(ObjectMapper objectMapper, BackupProperties properties) {
        this.objectMapper = objectMapper;
        this.stateDir = properties.stateDir();
        this.workDir = stateDir.resolve("work");
        this.statusFile = stateDir.resolve("status.json");
        this.auditFile = stateDir.resolve("audit.jsonl");
    }

    @PostConstruct
    void initialize() throws IOException {
        Files.createDirectories(workDir);
        Map<String, Object> status = readStatus();
        if ("RUNNING".equals(status.get("operationStatus"))) {
            updateStatus(Map.of(
                    "operationStatus", "FAILED",
                    "operationPhase", "FAILED",
                    "operationError", "Backup service restarted before the previous operation completed."));
        }
    }

    public Path workDir() {
        return workDir;
    }

    public synchronized Map<String, Object> readStatus() throws IOException {
        if (!Files.exists(statusFile)) {
            return new LinkedHashMap<>();
        }
        return objectMapper.readValue(statusFile.toFile(), STATUS_TYPE);
    }

    public synchronized Map<String, Object> updateStatus(Map<String, ?> updates) throws IOException {
        Map<String, Object> status = readStatus();
        updates.forEach(status::put);
        status.put("updatedAt", Instant.now().toString());
        Path temporary = statusFile.resolveSibling("status.tmp");
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), status);
        try {
            Files.move(temporary, statusFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException atomicMoveUnsupported) {
            Files.move(temporary, statusFile, StandardCopyOption.REPLACE_EXISTING);
        }
        return status;
    }

    public synchronized void audit(String actor, String action, String result, Map<String, ?> details)
            throws IOException {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("at", Instant.now().toString());
        entry.put("actor", actor);
        entry.put("action", action);
        entry.put("result", result);
        entry.put("details", details);
        Files.writeString(
                auditFile,
                objectMapper.writeValueAsString(entry) + System.lineSeparator(),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }
}
