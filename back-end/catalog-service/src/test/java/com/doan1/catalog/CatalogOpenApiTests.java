package com.doan1.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:catalog;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=validate",
      "services.profile.url=http://localhost:9999",
      "services.profile.api-key=test-profile-key",
      "service.api-keys.booking=test-catalog-booking-key",
      "service.api-keys.profile=test-profile-catalog-key-1234567890",
      "app.outbox.enabled=false"
    })
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class CatalogOpenApiTests extends CatalogServiceTestSupport {
  @Test
  void exposesOpenApiAndSwaggerUi() throws Exception {
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/provider/packages']").exists())
        .andExpect(jsonPath("$.paths['/api/admin/packages/{id}/reject']").exists());

    mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
  }
}
