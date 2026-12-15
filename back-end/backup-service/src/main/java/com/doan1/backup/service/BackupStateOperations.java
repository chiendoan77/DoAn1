package com.doan1.backup.service;

import java.io.IOException;
import java.util.Map;

final class BackupStateOperations {
    private final BackupStateStore stateStore;

    BackupStateOperations(BackupStateStore stateStore) {
        this.stateStore = stateStore;
    }

    void updateStatus(Map<String, ?> updates) {
        try {
            stateStore.updateStatus(updates);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not persist backup status.", exception);
        }
    }

    void audit(String actor, String action, String result, Map<String, ?> details) {
        try {
            stateStore.audit(actor, action, result, details);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not persist backup audit record.", exception);
        }
    }
}
