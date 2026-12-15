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
abstract class CatalogServiceTestSupport {
    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        JwtTestKeys.registerPublicKey(registry);
    }

    protected static final String CATEGORY_ID = "cleaning";
    protected static final UUID PROVIDER_A_ACCOUNT = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    protected static final UUID PROVIDER_B_ACCOUNT = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    protected static final UUID PROVIDER_A_ID = UUID.fromString("aaaaaaaa-1111-4111-8111-aaaaaaaaaaaa");
    protected static final UUID PROVIDER_B_ID = UUID.fromString("bbbbbbbb-1111-4111-8111-bbbbbbbbbbbb");
    protected static final UUID ADMIN_ID = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    protected static final UUID CUSTOMER_ID = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ServicePackageRepository packages;

    @Autowired
    protected CategoryRepository categories;

    @Autowired
    protected PackageHistoryRepository history;

    @Autowired
    protected OutboxEventRepository outbox;

    @MockBean
    protected ProviderEligibilityClient eligibility;

    @BeforeEach
    void cleanDatabase() {
        history.deleteAllInBatch();
        outbox.deleteAllInBatch();
        packages.deleteAllInBatch();
        when(eligibility.requireEligibleProvider(eq(PROVIDER_A_ACCOUNT), anyString())).thenReturn(PROVIDER_A_ID);
        when(eligibility.requireEligibleProvider(eq(PROVIDER_B_ACCOUNT), anyString())).thenReturn(PROVIDER_B_ID);
    }









    protected String createDraft() throws Exception {
        String response = mvc.perform(post("/api/provider/packages")
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.providerPhone").value("+84901234567"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getContentAsString();
        return com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(response).get("id").asText();
    }

    protected String createBody(UUID forgedProviderId) {
        String providerField = forgedProviderId == null ? "" : ",\"providerId\":\"" + forgedProviderId + "\"";
        return """
                {
                  "categoryId":"%s",
                  "name":"Kitchen deep clean",
                  "description":"Detailed kitchen cleaning",
                  "price":125,
                  "durationMinutes":90,
                  "providerPhone":"+84901234567"%s
                }
                """.formatted(CATEGORY_ID, providerField);
    }

    protected String updateBody(long expectedVersion) {
        return """
                {
                  "categoryId":"%s",
                  "name":"Kitchen deep clean plus",
                  "description":"Detailed kitchen cleaning and sanitizing",
                  "price":150,
                  "durationMinutes":100,
                  "providerPhone":"+84907654321",
                  "expectedVersion":%d,
                  "providerId":"%s"
                }
                """.formatted(CATEGORY_ID, expectedVersion, PROVIDER_B_ID);
    }

    protected String categoryBody(String id, String name, int displayOrder) {
        return """
                {"id":"%s","name":"%s","description":"Dịch vụ gia đình.",
                 "icon":"wrench","displayOrder":%d}
                """.formatted(id, name, displayOrder);
    }

    protected String versionBody(long expectedVersion) {
        return "{\"expectedVersion\":" + expectedVersion + "}";
    }

    protected String bearer(UUID accountId, String role) {
        return "Bearer " + JwtTestKeys.token(accountId, role, "Test User");
    }
}
