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

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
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
        "service.api-keys.marketplace=internal-marketplace-booking-api-key-for-tests"
})
@AutoConfigureMockMvc
class BookingServiceApplicationTests {
    private static final String MARKETPLACE_BOOKING_API_KEY = "internal-marketplace-booking-api-key-for-tests";

    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        JwtTestKeys.registerPublicKey(registry);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private BookingOutboxEventRepository outboxEvents;

    @MockBean
    private ProfileClient profiles;

    @MockBean
    private CatalogClient catalog;

    @BeforeEach
    void resetState() {
        bookings.deleteAll();
        outboxEvents.deleteAll();
    }

    @Test
    void bookingHistoryIsPrivateAndProviderCanOnlyUpdateTheirAssignedBooking() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID providerAccountId = UUID.randomUUID();
        UUID providerProfileId = UUID.randomUUID();
        UUID packageId = UUID.randomUUID();
        when(catalog.getApprovedPackage(packageId))
                .thenReturn(new PackageDetailsResponse(
                        packageId, providerProfileId, "cleaning", "Gói tổng vệ sinh",
                        new BigDecimal("125000"), 90, "APPROVED"));
        when(profiles.getApprovedProvider("cleaning", providerProfileId))
                .thenReturn(new ProviderDetailsResponse(
                        providerProfileId,
                        providerAccountId,
                        "Nhà cung cấp",
                        List.of("cleaning"),
                        List.of(new MarketplaceCategoryResponse("cleaning", "Dọn dẹp nhà", "Dọn dẹp")),
                        "APPROVED"));

        String scheduledAt = OffsetDateTime.now().plusDays(2).withNano(0).toString();
        String result = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "packageId": "%s",
                                  "scheduledAt": "%s",
                                  "address": "Quận 1, TP. Hồ Chí Minh",
                                  "description": "Dọn dẹp căn hộ."
                                }
                                """.formatted(packageId, scheduledAt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REQUESTED")))
                .andExpect(jsonPath("$.providerName", is("Nhà cung cấp")))
                .andExpect(jsonPath("$.packageName", is("Gói tổng vệ sinh")))
                .andExpect(jsonPath("$.packagePrice", is(125000)))
                .andReturn().getResponse().getContentAsString();
        String bookingId = result.replaceAll("(?s).*\"id\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/bookings/mine")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(patch("/api/provider/bookings/" + bookingId + "/status")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACCEPTED"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/provider/bookings/" + bookingId + "/status")
                        .header("Authorization", "Bearer " + token(providerAccountId, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACCEPTED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));
        mockMvc.perform(get("/internal/bookings/" + bookingId + "/review-eligibility")
                        .header("X-Service-Api-Key", MARKETPLACE_BOOKING_API_KEY)
                        .param("reviewerAccountId", customerId.toString())
                        .param("reviewerRole", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible", is(false)));
        mockMvc.perform(patch("/api/provider/bookings/" + bookingId + "/status")
                        .header("Authorization", "Bearer " + token(providerAccountId, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"COMPLETED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")));
        org.junit.jupiter.api.Assertions.assertEquals(1, outboxEvents.count());

        mockMvc.perform(get("/internal/bookings/" + bookingId + "/review-eligibility")
                        .header("X-Service-Api-Key", MARKETPLACE_BOOKING_API_KEY)
                        .param("reviewerAccountId", customerId.toString())
                        .param("reviewerRole", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible", is(true)))
                .andExpect(jsonPath("$.targetRole", is("PROVIDER")));
        mockMvc.perform(get("/internal/bookings/" + bookingId + "/review-eligibility")
                        .header("X-Service-Api-Key", MARKETPLACE_BOOKING_API_KEY)
                        .param("reviewerAccountId", providerAccountId.toString())
                        .param("reviewerRole", "PROVIDER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible", is(true)))
                .andExpect(jsonPath("$.targetRole", is("CUSTOMER")));
    }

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

    @Test
    void slotOverlapAndCategoryOpenQuotaAreEnforced() throws Exception {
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

        OffsetDateTime start = OffsetDateTime.now().plusDays(3).withNano(0);

        // 1. First booking succeeds [start, start + 60m)
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lần 1"}
                                """.formatted(packageId, start)))
                .andExpect(status().isOk());

        // 2. Overlapping booking for same provider [start + 30m, start + 90m) fails with 409
        UUID anotherCustomer = UUID.randomUUID();
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(anotherCustomer, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Trùng giờ"}
                                """.formatted(packageId, start.plusMinutes(30))))
                .andExpect(status().isConflict());

        // 3. Second open booking for customer in same category succeeds (distinct time)
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lần 2"}
                                """.formatted(packageId, start.plusHours(2))))
                .andExpect(status().isOk());

        // 4. Third open booking in same category for same customer is blocked (quota = 2)
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lần 3"}
                                """.formatted(packageId, start.plusHours(4))))
                .andExpect(status().isConflict());
    }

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

    private static String token(UUID id, String role) {
        return JwtTestKeys.token(id, role, "Test User");
    }
}
