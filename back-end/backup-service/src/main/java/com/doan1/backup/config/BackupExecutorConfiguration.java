package com.doan1.backup.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class BackupExecutorConfiguration {
    @Bean(name = "backupExecutor", destroyMethod = "shutdown")
    ExecutorService backupExecutor() {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "backup-job");
            thread.setDaemon(true);
            return thread;
        });
    }
}
