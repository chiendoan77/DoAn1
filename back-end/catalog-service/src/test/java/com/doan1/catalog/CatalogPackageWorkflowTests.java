package com.doan1.catalog;

import com.doan1.catalog.client.ProviderEligibilityClient;
import com.doan1.catalog.entity.Category;
import com.doan1.catalog.entity.OutboxEvent;
import com.doan1.catalog.entity.ServicePackage;
import com.doan1.catalog.repository.CategoryRepository;
import com.doan1.catalog.repository.OutboxEventRepository;
import com.doan1.catalog.repository.PackageHistoryRepository;
import com.doan1.catalog.repository.ServicePackageRepository;
import com.doan1.security.test.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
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
class CatalogPackageWorkflowTests extends CatalogServiceTestSupport {
    @Test
    void executesStatusFlowAndHidesPackagesUntilApproved() throws Exception {
        String packageId = createDraft();

        mvc.perform(post("/api/provider/packages/{id}/submit", packageId)
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.version").value(1));

        mvc.perform(get("/api/catalog/packages/{id}", packageId))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/admin/packages/{id}/reject", packageId)
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("If-Match", "1")
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/admin/packages/{id}/reject", packageId)
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .header("If-Match", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Please add package details\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Please add package details"));

        mvc.perform(put("/api/provider/packages/{id}", packageId)
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody(2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.rejectionReason").value(nullValue()));

        mvc.perform(post("/api/provider/packages/{id}/submit", packageId)
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));

        mvc.perform(get("/api/admin/packages/pending")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.number").value(0));

        mvc.perform(post("/api/admin/packages/{id}/approve", packageId)
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(4)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.version").value(5));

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

        mvc.perform(post("/api/admin/packages/{id}/approve", packageId)
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(4)))
                .andExpect(status().isConflict());

        mvc.perform(put("/api/provider/packages/{id}", packageId)
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody(5)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.version").value(6));

        mvc.perform(get("/api/catalog/packages/{id}", packageId))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/admin/packages/{id}/history", packageId)
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.action == 'APPROVED')].adminId").value(hasItem(ADMIN_ID.toString())))
                .andExpect(jsonPath("$[?(@.action == 'REJECTED')].reason")
                        .value(hasItem("Please add package details")));

        var eventTypes = outbox.findAll().stream().map(OutboxEvent::getEventType).toList();
        org.assertj.core.api.Assertions.assertThat(eventTypes)
                .contains("PackageSubmitted", "PackageRejected", "PackageResubmitted", "PackageApproved");
        OutboxEvent submitted = outbox.findAll().stream()
                .filter(event -> event.getEventType().equals("PackageSubmitted"))
                .findFirst().orElseThrow();
        org.assertj.core.api.Assertions.assertThat(submitted.getExchangeName()).isEqualTo("doan1.events");
        org.assertj.core.api.Assertions.assertThat(submitted.getRoutingKey())
                .isEqualTo("catalog.package.submitted");
        org.assertj.core.api.Assertions.assertThat(submitted.getPayload())
                .contains("\"eventId\"", "\"eventType\":\"PackageSubmitted\"", "\"packageId\"", "\"providerId\"",
                        "\"adminId\"", "\"reason\"", "\"occurredAt\"");
        mvc.perform(get("/api/catalog/packages/{id}", packageId))
                .andExpect(status().isNotFound());
    }
}
