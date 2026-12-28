package com.doan1.backup;

import com.doan1.backup.config.BackupProperties;
import com.doan1.backup.recovery.RecoveryCli;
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
    if (System.getenv("BACKUP_RECOVERY_ONLY") != null
        || (args.length > 0 && "recovery".equals(args[0]))) {
      System.exit(RecoveryCli.run(args));
      return;
    }
    SpringApplication.run(BackupServiceApplication.class, args);
  }
}
