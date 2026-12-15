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
class CatalogOpenApiTests extends CatalogServiceTestSupport {
    @Test
    void exposesOpenApiAndSwaggerUi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/provider/packages']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/packages/{id}/reject']").exists());

        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
