package com.doan1.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class CatalogArchiveMigrationTests {
  @Test
  void existingApprovedPackageSurvivesUpgrade() throws Exception {
    String url = "jdbc:h2:mem:catalog-" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE";
    try (var connection = DriverManager.getConnection(url, "sa", "");
        var sql = connection.createStatement()) {
      Flyway.configure().dataSource(url, "sa", "").target("3").load().migrate();
      sql.executeUpdate(
          """
          INSERT INTO service_packages
            (id, provider_id, owner_account_id, category_id, name, description, price,
             duration_minutes, provider_phone, status, version, created_at, updated_at)
          VALUES ('existing', 'provider', 'owner', 'cleaning', 'Sample', 'Sample', 100000,
                  60, '0900000000', 'APPROVED', 7, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
          """);
      Flyway.configure().dataSource(url, "sa", "").load().migrate();
      try (var result =
          sql.executeQuery(
              "SELECT status, version, archived_at FROM service_packages WHERE id='existing'")) {
        assertThat(result.next()).isTrue();
        assertThat(result.getString("status")).isEqualTo("APPROVED");
        assertThat(result.getLong("version")).isEqualTo(7);
        assertThat(result.getTimestamp("archived_at")).isNull();
      }
    }
  }
}
