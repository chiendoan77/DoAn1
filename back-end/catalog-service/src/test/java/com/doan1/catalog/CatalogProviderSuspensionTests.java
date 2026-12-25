package com.doan1.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.catalog.event.ProviderSuspensionConsumer;
import com.doan1.catalog.repository.ProviderSuspensionRepository;
import com.doan1.events.ProviderSuspensionChangedEvent;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class CatalogProviderSuspensionTests extends CatalogServiceTestSupport {
  @Autowired private ProviderSuspensionConsumer consumer;
  @Autowired private ProviderSuspensionRepository suspensions;

  @BeforeEach
  void clearSuspensions() {
    suspensions.deleteAll();
  }

  @Test
  void suspendedProviderPackagesAreHiddenFromPublicCatalogUntilUnsuspended() throws Exception {
    String packageId = approvedPackage();
    Instant start = Instant.now();

    mvc.perform(get("/api/catalog/packages"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(packageId));

    consumer.receive(
        new ProviderSuspensionChangedEvent(
            UUID.randomUUID(), "ProviderSuspended", PROVIDER_A_ID, true, start.plusSeconds(1)));

    mvc.perform(get("/api/catalog/packages"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));
    mvc.perform(get("/api/catalog/packages/{id}", packageId)).andExpect(status().isNotFound());

    consumer.receive(
        new ProviderSuspensionChangedEvent(
            UUID.randomUUID(), "ProviderUnsuspended", PROVIDER_A_ID, false, start.plusSeconds(2)));

    mvc.perform(get("/api/catalog/packages/{id}", packageId)).andExpect(status().isOk());
  }

  @Test
  void olderSuspensionEventDoesNotOverrideNewerState() {
    Instant start = Instant.now();
    consumer.receive(
        new ProviderSuspensionChangedEvent(
            UUID.randomUUID(), "ProviderUnsuspended", PROVIDER_A_ID, false, start.plusSeconds(10)));
    consumer.receive(
        new ProviderSuspensionChangedEvent(
            UUID.randomUUID(), "ProviderSuspended", PROVIDER_A_ID, true, start));

    org.junit.jupiter.api.Assertions.assertFalse(
        suspensions.existsByProviderIdAndSuspendedTrue(PROVIDER_A_ID));
  }

  private String approvedPackage() throws Exception {
    String packageId = createDraft();
    mvc.perform(
            post("/api/provider/packages/{id}/submit", packageId)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(0)))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/admin/packages/{id}/approve", packageId)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(1)))
        .andExpect(status().isOk());
    return packageId;
  }
}
