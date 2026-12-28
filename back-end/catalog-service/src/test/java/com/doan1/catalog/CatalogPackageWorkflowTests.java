package com.doan1.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.catalog.entity.OutboxEvent;
import com.doan1.catalog.entity.PackageHistory;
import com.doan1.catalog.enums.HistoryAction;
import com.doan1.catalog.service.PackageHistoryService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:catalog;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=validate",
      "services.profile.url=http://localhost:9999",
      "services.profile.api-key=test-profile-key",
      "service.api-keys.booking=" + CatalogPackageWorkflowTests.BOOKING_KEY,
      "service.api-keys.profile=test-profile-catalog-key-1234567890",
      "app.outbox.enabled=false"
    })
@AutoConfigureMockMvc
class CatalogPackageWorkflowTests extends CatalogServiceTestSupport {
  static final String BOOKING_KEY = "test-catalog-booking-key-1234567890";
  @Autowired JdbcTemplate database;
  @MockitoSpyBean PackageHistoryService audit;
  private static final String PROVIDER_PACKAGE = "/api/provider/packages/{id}";
  private static final String ADMIN_PACKAGE = "/api/admin/packages/{id}";
  private static final String BOOKING_PACKAGE = "/internal/catalog/packages/{id}";

  private void submit(String id) throws Exception {
    mvc.perform(
            post(PROVIDER_PACKAGE + "/submit", id)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(0)))
        .andExpect(status().isOk());
  }

  private void moderate(String id, String action, long version) throws Exception {
    boolean reject = action.equals("reject");
    mvc.perform(
            post(ADMIN_PACKAGE + "/" + action, id)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                .header("If-Match", version)
                .contentType(MediaType.APPLICATION_JSON)
                .content(reject ? "{\"reason\":\"Needs corrections\"}" : versionBody(version)))
        .andExpect(status().isOk());
  }

  private org.springframework.test.web.servlet.ResultActions remove(
      String id, UUID actor, String role, long version) throws Exception {
    return mvc.perform(
        delete(PROVIDER_PACKAGE, id)
            .header("Authorization", bearer(actor, role))
            .param("expectedVersion", Long.toString(version)));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void onlyOwnerWithCurrentVersionCanDeleteDraftOrRejected(boolean rejected) throws Exception {
    String id = createDraft();
    UUID key = UUID.fromString(id);
    if (rejected) {
      submit(id);
      moderate(id, "reject", 1);
    }
    long version = rejected ? 2 : 0;
    long original = history.count();
    remove(id, PROVIDER_B_ACCOUNT, "PROVIDER", version).andExpect(status().isNotFound());
    remove(id, ADMIN_ID, "ADMIN", version).andExpect(status().isForbidden());
    remove(id, CUSTOMER_ID, "CUSTOMER", version).andExpect(status().isForbidden());
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", rejected ? 1 : 7).andExpect(status().isConflict());
    mvc.perform(
            delete(PROVIDER_PACKAGE, id)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER")))
        .andExpect(status().isBadRequest());
    assertThat(history.count()).isEqualTo(original);
    assertThat(packages.findById(key).orElseThrow().getVersion()).isEqualTo(version);
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", version).andExpect(status().isNoContent());
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", version).andExpect(status().isNotFound());
    assertThat(history.count()).isEqualTo(original + 1);
    assertThat(history.findAllByPackageIdOrderByCreatedAtAsc(key))
        .filteredOn(item -> item.getAction() == HistoryAction.DELETED)
        .singleElement()
        .satisfies(
            entry -> {
              assertThat(entry.getActorId()).isEqualTo(PROVIDER_A_ACCOUNT);
              assertThat(entry.getPackageId()).isEqualTo(key);
              assertThat(entry.getPackageVersion()).isEqualTo(version + 1);
            });
    var retained =
        database.queryForMap(
            "SELECT owner_account_id, name, status, rejection_reason, version, archived_at FROM service_packages WHERE id=?",
            id);
    assertThat(retained)
        .containsEntry("owner_account_id", PROVIDER_A_ACCOUNT.toString())
        .containsEntry("name", "Kitchen deep clean")
        .containsEntry("status", rejected ? "REJECTED" : "DRAFT")
        .containsEntry("rejection_reason", rejected ? "Needs corrections" : null)
        .containsEntry("version", version + 1);
    assertThat(retained.get("archived_at")).isNotNull();
    mvc.perform(
            get("/api/admin/packages")
                .param("q", "Kitchen")
                .param("status", rejected ? "REJECTED" : "DRAFT")
                .header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));
    mvc.perform(get(ADMIN_PACKAGE, id).header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isNotFound());
    mvc.perform(
            get(ADMIN_PACKAGE + "/history", id).header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value((int) original + 1))
        .andExpect(
            jsonPath("$[?(@.action == 'DELETED')].packageVersion")
                .value(hasItem((int) version + 1)));
    mvc.perform(
            put(PROVIDER_PACKAGE, id)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateBody(version + 1)))
        .andExpect(status().isNotFound());
    mvc.perform(
            post(PROVIDER_PACKAGE + "/submit", id)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(version + 1)))
        .andExpect(status().isNotFound());
    mvc.perform(
            post(ADMIN_PACKAGE + "/approve", id)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(version + 1)))
        .andExpect(status().isNotFound());
    assertThat(history.count()).isEqualTo(original + 1);
    mvc.perform(
            get(PROVIDER_PACKAGE, id)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER")))
        .andExpect(status().isNotFound());
    mvc.perform(
            get("/api/provider/packages/my")
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));
    mvc.perform(get("/api/catalog/packages").param("q", "Kitchen"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));
    mvc.perform(get("/api/catalog/packages/{id}", id)).andExpect(status().isNotFound());
    mvc.perform(get(BOOKING_PACKAGE, id).header("X-Service-Api-Key", BOOKING_KEY))
        .andExpect(status().isNotFound());
  }

  @Test
  void failedDeletionAuditRollsBackThePackageAndVersion() throws Exception {
    String id = createDraft();
    doThrow(new org.springframework.dao.DataIntegrityViolationException("history write failed"))
        .when(audit)
        .record(any(), eq(PROVIDER_A_ACCOUNT), eq(HistoryAction.DELETED), isNull());
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", 0).andExpect(status().isConflict());
    mvc.perform(
            get(PROVIDER_PACKAGE, id)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.version").value(0));
    assertThat(history.findAllByPackageIdOrderByCreatedAtAsc(UUID.fromString(id)))
        .extracting(PackageHistory::getAction)
        .containsExactly(HistoryAction.CREATED);
  }

  @Test
  void ownerCannotDeletePendingApprovedOrInactivePackage() throws Exception {
    String id = createDraft();
    submit(id);
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", 1).andExpect(status().isConflict());
    moderate(id, "approve", 1);
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", 2).andExpect(status().isConflict());
    mvc.perform(get(BOOKING_PACKAGE, id).header("X-Service-Api-Key", BOOKING_KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));
    moderate(id, "deactivate", 2);
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", 3).andExpect(status().isConflict());
    mvc.perform(
            get(PROVIDER_PACKAGE, id)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("INACTIVE"))
        .andExpect(jsonPath("$.version").value(3));
    assertThat(history.findAllByPackageIdOrderByCreatedAtAsc(UUID.fromString(id)))
        .noneMatch(item -> item.getAction() == HistoryAction.DELETED);
  }

  @Test
  void legacyDeletionIsAuditableWithoutRecreatingThePackage() throws Exception {
    var id = UUID.randomUUID();
    history.saveAndFlush(
        new PackageHistory(id, PROVIDER_A_ACCOUNT, HistoryAction.DELETED, null, 2, Instant.now()));
    mvc.perform(
            get(ADMIN_PACKAGE + "/history", id).header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].action").value("DELETED"))
        .andExpect(jsonPath("$[0].actorId").value(PROVIDER_A_ACCOUNT.toString()));
    assertThat(
            database.queryForObject(
                "SELECT COUNT(*) FROM service_packages WHERE id=?", Integer.class, id.toString()))
        .isZero();
  }

  @Test
  void onlyAdminCanReadHistoryAfterDeletion() throws Exception {
    String id = createDraft();
    remove(id, PROVIDER_A_ACCOUNT, "PROVIDER", 0).andExpect(status().isNoContent());
    String endpoint = ADMIN_PACKAGE + "/history";
    mvc.perform(get(endpoint, id).header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER")))
        .andExpect(status().isForbidden());
    mvc.perform(get(endpoint, id).header("Authorization", bearer(CUSTOMER_ID, "CUSTOMER")))
        .andExpect(status().isForbidden());
    mvc.perform(get(endpoint, UUID.randomUUID()).header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isNotFound());
    mvc.perform(get(endpoint, id).header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(
            jsonPath("$[?(@.action == 'DELETED')].actorId")
                .value(hasItem(PROVIDER_A_ACCOUNT.toString())))
        .andExpect(jsonPath("$[1].adminId").value(nullValue()));
  }

  @Test
  void executesStatusFlowAndHidesPackagesUntilApproved() throws Exception {
    String packageId = createDraft();

    mvc.perform(
            post("/api/provider/packages/{id}/submit", packageId)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(0)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
        .andExpect(jsonPath("$.version").value(1));

    mvc.perform(get("/api/catalog/packages/{id}", packageId)).andExpect(status().isNotFound());

    mvc.perform(
            post("/api/admin/packages/{id}/reject", packageId)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .header("If-Match", "1")
                .content("{}"))
        .andExpect(status().isBadRequest());

    mvc.perform(
            post("/api/admin/packages/{id}/reject", packageId)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                .header("If-Match", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Please add package details\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REJECTED"))
        .andExpect(jsonPath("$.rejectionReason").value("Please add package details"));

    mvc.perform(
            put("/api/provider/packages/{id}", packageId)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateBody(2)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.rejectionReason").value(nullValue()));

    mvc.perform(
            post("/api/provider/packages/{id}/submit", packageId)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(3)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));

    mvc.perform(
            get("/api/admin/packages/pending-count")
                .header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").value(1));
    mvc.perform(
            get("/api/admin/packages/pending").header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.totalPages").value(1))
        .andExpect(jsonPath("$.size").value(20))
        .andExpect(jsonPath("$.number").value(0));

    mvc.perform(
            post("/api/admin/packages/{id}/approve", packageId)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(4)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.version").value(5));

    mvc.perform(
            get("/api/admin/packages/pending-count")
                .header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").value(0));

    mvc.perform(get("/api/catalog/packages/{id}", packageId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));
    mvc.perform(get("/api/catalog/packages"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(packageId))
        .andExpect(jsonPath("$.content[0].categoryId").value(CATEGORY_ID))
        .andExpect(jsonPath("$.content[0].providerPhone").value("+84907654321"))
        .andExpect(jsonPath("$.number").value(0));
    mvc.perform(get("/api/catalog/packages").param("providerId", PROVIDER_A_ID.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[0].providerId").value(PROVIDER_A_ID.toString()));
    mvc.perform(get("/api/catalog/packages").param("providerId", PROVIDER_B_ID.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(0));
    mvc.perform(get("/api/catalog/categories"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value("cleaning"))
        .andExpect(jsonPath("$[0].name").value("Dọn dẹp nhà"))
        .andExpect(jsonPath("$[0].icon").value("sparkles"))
        .andExpect(jsonPath("$[0].displayOrder").value(1))
        .andExpect(jsonPath("$[1].id").value("repair"))
        .andExpect(jsonPath("$[1].name").value("Sửa chữa gia đình"));
    mvc.perform(get("/api/services/categories"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value("cleaning"))
        .andExpect(jsonPath("$[1].id").value("repair"));

    mvc.perform(
            post("/api/admin/packages/{id}/approve", packageId)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody(4)))
        .andExpect(status().isConflict());

    mvc.perform(
            put("/api/provider/packages/{id}", packageId)
                .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateBody(5)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
        .andExpect(jsonPath("$.version").value(6));

    mvc.perform(get("/api/catalog/packages/{id}", packageId)).andExpect(status().isNotFound());

    mvc.perform(
            get("/api/admin/packages/{id}/history", packageId)
                .header("Authorization", bearer(ADMIN_ID, "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$[?(@.action == 'APPROVED')].adminId").value(hasItem(ADMIN_ID.toString())))
        .andExpect(
            jsonPath("$[?(@.action == 'REJECTED')].reason")
                .value(hasItem("Please add package details")));

    var eventTypes = outbox.findAll().stream().map(OutboxEvent::getEventType).toList();
    org.assertj.core.api.Assertions.assertThat(eventTypes)
        .contains("PackageSubmitted", "PackageRejected", "PackageResubmitted", "PackageApproved");
    OutboxEvent submitted =
        outbox.findAll().stream()
            .filter(event -> event.getEventType().equals("PackageSubmitted"))
            .findFirst()
            .orElseThrow();
    org.assertj.core.api.Assertions.assertThat(submitted.getExchangeName())
        .isEqualTo("doan1.events");
    org.assertj.core.api.Assertions.assertThat(submitted.getRoutingKey())
        .isEqualTo("catalog.package.submitted");
    org.assertj.core.api.Assertions.assertThat(submitted.getPayload())
        .contains(
            "\"eventId\"",
            "\"eventType\":\"PackageSubmitted\"",
            "\"packageId\"",
            "\"providerId\"",
            "\"adminId\"",
            "\"reason\"",
            "\"occurredAt\"");
    mvc.perform(get("/api/catalog/packages/{id}", packageId)).andExpect(status().isNotFound());
  }
}
