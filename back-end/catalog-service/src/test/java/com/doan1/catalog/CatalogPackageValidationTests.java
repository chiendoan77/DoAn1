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
class CatalogPackageValidationTests extends CatalogServiceTestSupport {
    @Test
    void reportsFieldErrorsForInvalidPackageCreation() throws Exception {
        mvc.perform(post("/api/provider/packages")
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(null).replace("+84901234567", "1234")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Vui lòng kiểm tra lại thông tin gói dịch vụ."))
                .andExpect(jsonPath("$.errors.providerPhone").value(
                        "Số điện thoại cần 8-15 chữ số; chỉ dùng số, dấu +, khoảng trắng, ngoặc, dấu chấm hoặc dấu gạch ngang."));

        org.assertj.core.api.Assertions.assertThat(packages.count()).isZero();
    }

    @Test
    void requiresWholeVndPriceAndProviderPhone() throws Exception {
        mvc.perform(post("/api/provider/packages")
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(null).replace("125", "125.50")))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/provider/packages")
                        .header("Authorization", bearer(PROVIDER_A_ACCOUNT, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(null).replace("\"providerPhone\":\"+84901234567\"", "\"providerPhone\":\"  \"")))
                .andExpect(status().isBadRequest());

        org.assertj.core.api.Assertions.assertThat(packages.count()).isZero();
    }
}
