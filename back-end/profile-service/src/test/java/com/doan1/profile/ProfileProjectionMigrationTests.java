package com.doan1.profile;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class ProfileProjectionMigrationTests {
  @Test
  void upgradesExistingRows() throws Exception {
    try (var connection =
            DriverManager.getConnection("jdbc:h2:mem:profile_upgrade;MODE=MySQL", "sa", "");
        var sql = connection.createStatement()) {
      sql.execute("CREATE TABLE provider_rating_reviews (rating INT)");
      sql.executeUpdate("INSERT INTO provider_rating_reviews VALUES ('5')");
      ScriptUtils.executeSqlScript(
          connection, new ClassPathResource("db/migration/V10__track_rating_visibility.sql"));

      try (var result =
          sql.executeQuery(
              "SELECT rating FROM provider_rating_reviews WHERE hidden = FALSE AND last_event_at IS NULL")) {
        assertTrue(result.next());
      }
    }
  }
}
