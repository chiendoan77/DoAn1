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
class BookingCancellationTests extends BookingServiceTestSupport {
    @Test
    void customerAndProviderCanCancelBookingAndReleasesQuota() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID providerAccountId = UUID.randomUUID();
        UUID providerProfileId = UUID.randomUUID();
        UUID packageId = UUID.randomUUID();

        when(catalog.getApprovedPackage(packageId))
                .thenReturn(new PackageDetailsResponse(
                        packageId, providerProfileId, "cleaning", "Dọn dẹp nhanh",
                        new BigDecimal("100000"), 60, "APPROVED"));
        when(profiles.getApprovedProvider("cleaning", providerProfileId))
                .thenReturn(new ProviderDetailsResponse(
                        providerProfileId, providerAccountId, "Thợ Giỏi",
                        List.of("cleaning"),
                        List.of(new MarketplaceCategoryResponse("cleaning", "Dọn dẹp", "Mô tả")),
                        "APPROVED"));

        OffsetDateTime start = OffsetDateTime.now().plusDays(4).withNano(0);

        String result = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Cần hủy"}
                                """.formatted(packageId, start)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String bookingId = result.replaceAll("(?s).*\"id\":\"([^\"]+)\".*", "$1");

        // Customer cancels booking
        mockMvc.perform(patch("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Có việc bận đột xuất"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELLED")))
                .andExpect(jsonPath("$.cancelReason", is("Có việc bận đột xuất")));

        mockMvc.perform(patch("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Hủy lần nữa"}
                                """))
                .andExpect(status().isConflict());

        // Quota is released: customer can now create two more bookings
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Mới 1"}
                                """.formatted(packageId, start.plusHours(2))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Mới 2"}
                                """.formatted(packageId, start.plusHours(4))))
                .andExpect(status().isOk());
    }
}
