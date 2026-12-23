package com.doan1.backup;

import com.doan1.backup.config.BackupProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(BackupProperties.class)
@org.springframework.context.annotation.Import(com.doan1.time.ClockConfiguration.class)
public class BackupServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(BackupServiceApplication.class, args);
  }
}
