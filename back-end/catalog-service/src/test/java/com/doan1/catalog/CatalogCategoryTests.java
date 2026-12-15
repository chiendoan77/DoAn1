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
class CatalogCategoryTests extends CatalogServiceTestSupport {
    @Test
    void managesCategoriesOnlyForAdminsAndKeepsDeactivationHistory() throws Exception {
        mvc.perform(get("/api/admin/categories")
                        .header("Authorization", bearer(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/admin/categories")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryBody("Bad_Id", "Điều hòa", 10)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.id").exists());

        mvc.perform(post("/api/admin/categories")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryBody("dieu-hoa", "Điều hòa", 10)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("dieu-hoa"))
                .andExpect(jsonPath("$.active").value(true));

        mvc.perform(post("/api/admin/categories")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryBody("dieu-hoa", "Điều hòa", 10)))
                .andExpect(status().isConflict());

        Category category = categories.findById("dieu-hoa").orElseThrow();
        ServicePackage approvedPackage = new ServicePackage(
                PROVIDER_A_ACCOUNT, PROVIDER_A_ID, category, "Gói lắp đặt", "Mô tả",
                BigDecimal.valueOf(125000), 90, "+84901234567");
        approvedPackage.submit();
        approvedPackage.approve();
        packages.saveAndFlush(approvedPackage);

        String draftResponse = mvc.perform(post("/api/provider/packages")
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(null).replace("\"cleaning\"", "\"dieu-hoa\"")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String draftId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(draftResponse).get("id").asText();

        mvc.perform(put("/api/admin/categories/dieu-hoa")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Điều hòa dân dụng\",\"description\":\"Lắp đặt và sửa chữa.\","
                                + "\"icon\":\"air-vent\",\"displayOrder\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("dieu-hoa"))
                .andExpect(jsonPath("$.name").value("Điều hòa dân dụng"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                        "/api/admin/categories/dieu-hoa/active")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false,\"reason\":\"Tạm dừng dịch vụ.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(get("/api/catalog/packages").param("categoryId", "dieu-hoa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/catalog/packages/{id}", approvedPackage.getId()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/provider/packages")
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(null).replace("\"cleaning\"", "\"dieu-hoa\"")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/provider/packages/{id}/submit", draftId)
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(0)))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/catalog/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == 'dieu-hoa')]").doesNotExist());
        mvc.perform(get("/api/catalog/categories/dieu-hoa"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/internal/categories/dieu-hoa")
                        .header("X-Service-Api-Key", "invalid-profile-catalog-key"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/categories/dieu-hoa")
                        .header("X-Service-Api-Key", "test-profile-catalog-key-1234567890"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("dieu-hoa"))
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/admin/categories/dieu-hoa/history")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.action == 'DEACTIVATED')].reason")
                        .value(hasItem("Tạm dừng dịch vụ.")));
    }

    @Test
    void rejectsDeactivationWithoutReason() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                        "/api/admin/categories/repair/active")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isBadRequest());
    }
}
