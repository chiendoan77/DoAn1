package com.doan1.booking;

import com.doan1.booking.client.ProfileClient;
import com.doan1.booking.client.CatalogClient;
import com.doan1.booking.dto.response.MarketplaceCategoryResponse;
import com.doan1.booking.dto.response.PackageDetailsResponse;
import com.doan1.booking.dto.response.ProviderDetailsResponse;
import com.doan1.booking.entity.Booking;
import com.doan1.booking.repository.BookingRepository;
import com.doan1.booking.repository.BookingOutboxEventRepository;
import com.doan1.security.test.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:booking;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=sa",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "app.outbox.enabled=false",
        "service.api-keys.profile=test-booking-profile-key",
        "service.api-keys.review=internal-review-booking-api-key-for-tests"
})
@AutoConfigureMockMvc
class BookingAdminTests extends BookingServiceTestSupport {
    @Test
    void adminCanListBookingsWithPaginationAndStatusFilter() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID providerAccountId = UUID.randomUUID();
        UUID providerProfileId = UUID.randomUUID();
        UUID packageId = UUID.randomUUID();

        OffsetDateTime now = OffsetDateTime.now().plusDays(1).withNano(0);
        Booking booking1 = new Booking(
                customerId,
                providerProfileId,
                providerAccountId,
                "Khách Hàng A",
                "Thợ A",
                "cleaning",
                "Dọn dẹp",
                packageId,
                "Gói A",
                new BigDecimal("100000"),
                60,
                now,
                "Hà Nội",
                "Ghi chú"
        );
        Booking booking2 = new Booking(
                customerId,
                providerProfileId,
                providerAccountId,
                "Khách Hàng A",
                "Thợ A",
                "cleaning",
                "Dọn dẹp",
                packageId,
                "Gói B",
                new BigDecimal("200000"),
                120,
                now.plusDays(1),
                "Hà Nội",
                "Ghi chú"
        );
        booking2.setStatus(com.doan1.booking.enums.BookingStatus.COMPLETED);

        bookings.save(booking1);
        bookings.save(booking2);

        // Non-admin is forbidden
        mockMvc.perform(get("/api/admin/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER")))
                .andExpect(status().isForbidden());

        // Admin can list all bookings
        UUID adminId = UUID.randomUUID();
        String adminToken = "Bearer " + token(adminId, "ADMIN");
        mockMvc.perform(get("/api/admin/bookings")
                        .header("Authorization", adminToken)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(2)));

        // Admin can filter by status
        mockMvc.perform(get("/api/admin/bookings")
                        .header("Authorization", adminToken)
                        .param("status", "REQUESTED")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)))
                .andExpect(jsonPath("$[0].status", is("REQUESTED")));
    }
}
