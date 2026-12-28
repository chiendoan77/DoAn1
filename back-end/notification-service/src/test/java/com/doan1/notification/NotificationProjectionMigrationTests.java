package com.doan1.notification;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class NotificationProjectionMigrationTests {
  @Test
  void upgradesExistingRows() throws Exception {
    try (var connection =
            DriverManager.getConnection("jdbc:h2:mem:notification_upgrade;MODE=MySQL", "sa", "");
        var sql = connection.createStatement()) {
      sql.execute("CREATE TABLE notifications (related_type VARCHAR(16))");
      sql.executeUpdate("INSERT INTO notifications VALUES ('PROFILE')");
      ScriptUtils.executeSqlScript(
          connection,
          new ClassPathResource("db/migration/V3__widen_notification_related_type.sql"));
      sql.executeUpdate("INSERT INTO notifications VALUES ('PROVIDER_CATEGORY')");
      try (var result =
          sql.executeQuery(
              "SELECT related_type FROM notifications WHERE related_type='PROVIDER_CATEGORY'")) {
        assertTrue(result.next());
      }
    }
  }
}
