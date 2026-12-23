package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.doan1.backup.config.BackupProperties;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class BackupCompareServiceTests {
  @Test
  void masksSensitiveMissingRowAndListsAddedAndChangedColumns() {
    MysqlClient mysql = mock(MysqlClient.class);
    when(mysql.query(anyString()))
        .thenAnswer(
            invocation -> {
              String sql = invocation.getArgument(0);
              if (sql.contains("information_schema.schemata")) return "1";
              if (sql.startsWith("SELECT COUNT(*)")) return "2";
              if (sql.contains("information_schema.columns")) return "id\npassword\nemail";
              if (sql.contains("information_schema.key_column_usage")) return "id";
              if (sql.contains("MD5(GROUP_CONCAT")) return "checksum";
              if (sql.contains("FROM `doan1_identity`.`users`")) {
                return "2\t2\tnew-secret\tchanged@mail.test";
              }
              return "";
            });
    when(mysql.queryRecovery(anyString()))
        .thenAnswer(
            invocation -> {
              String sql = invocation.getArgument(0);
              if (sql.startsWith("SELECT COUNT(*)")) return "2";
              if (sql.contains("MD5(GROUP_CONCAT")) return "checksum-recovery";
              if (sql.contains("FROM `doan1_identity`.`users`")) {
                return "1\t1\tdeleted-secret\tdeleted@mail.test\n2\t2\told-secret\told@mail.test";
              }
              return "";
            });

    BackupCompareService compare =
        new BackupCompareService(
            new BackupProperties(
                Path.of("target"),
                new BackupProperties.Mysql("mysql", 3306, "backup", "password"),
                new BackupProperties.Recovery("mysql-recovery", 3306, "password"),
                new BackupProperties.R2("", "", "", "", "", "", "", "auto"),
                new BackupProperties.Schedule(86400, 60)),
            mysql,
            new BackupLogBuffer(Clock.systemUTC()),
            Clock.systemUTC());

    Map<String, Object> result = compare.compare("doan1_identity", List.of("users"));
    @SuppressWarnings("unchecked")
    Map<String, Object> table = ((List<Map<String, Object>>) result.get("tables")).get(0);
    assertEquals("DIFFERENT", table.get("status"));
    assertEquals(false, table.get("checksumEqual"));
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> missing = (List<Map<String, Object>>) table.get("missingInPrimary");
    assertEquals(1, missing.size());
    @SuppressWarnings("unchecked")
    Map<String, Object> missingRow = (Map<String, Object>) missing.get(0).get("row");
    assertEquals("***", missingRow.get("password"));
  }

  @Test
  void rejectsSqlInjectionTableName() {
    MysqlClient mysql = mock(MysqlClient.class);
    when(mysql.query(anyString())).thenReturn("1");
    BackupCompareService compare =
        new BackupCompareService(
            new BackupProperties(
                Path.of("target"),
                new BackupProperties.Mysql("mysql", 3306, "backup", "password"),
                new BackupProperties.Recovery("mysql-recovery", 3306, "password"),
                new BackupProperties.R2("", "", "", "", "", "", "", "auto"),
                new BackupProperties.Schedule(86400, 60)),
            mysql,
            new BackupLogBuffer(Clock.systemUTC()),
            Clock.systemUTC());

    ResponseStatusException failure =
        assertThrows(
            ResponseStatusException.class,
            () -> compare.compare("doan1_identity", List.of("x`; DROP TABLE a;--")));
    assertTrue(failure.getMessage().contains("ký tự"));
  }

  @Test
  void appliesSensitiveNameAndValueLimits() {
    assertTrue(BackupCompareService.isSensitiveColumn("API_KEY"));
    assertTrue(BackupCompareService.isSensitiveColumn("refreshToken"));
    assertEquals("***", BackupCompareService.sanitizeValue("password", "visible"));
    assertEquals("[binary 3 bytes]", BackupCompareService.sanitizeValue("avatar", "blob:abc"));
  }
}
