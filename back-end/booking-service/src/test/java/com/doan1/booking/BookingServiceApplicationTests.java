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
class BookingServiceApplicationTests {
    private static final String REVIEW_BOOKING_API_KEY = "internal-review-booking-api-key-for-tests";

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
                        .header("X-Service-Api-Key", REVIEW_BOOKING_API_KEY)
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
                        .header("X-Service-Api-Key", REVIEW_BOOKING_API_KEY)
                        .param("reviewerAccountId", customerId.toString())
                        .param("reviewerRole", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible", is(true)))
                .andExpect(jsonPath("$.targetRole", is("PROVIDER")));
        mockMvc.perform(get("/internal/bookings/" + bookingId + "/review-eligibility")
                        .header("X-Service-Api-Key", REVIEW_BOOKING_API_KEY)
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

        UUID secondCustomer = UUID.randomUUID();
        String pendingBookingId = null;
        for (int bookingIndex = 0; bookingIndex < 2; bookingIndex++) {
            String created = mockMvc.perform(post("/api/bookings")
                            .header("Authorization", "Bearer " + token(secondCustomer, "CUSTOMER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch lặp"}
                                    """.formatted(packageId, start.plusHours(8 + bookingIndex * 2))))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            if (bookingIndex == 1) {
                pendingBookingId = created.replaceAll("(?s).*\"id\":\"([^\"]+)\".*", "$1");
            }
        }
        mockMvc.perform(get("/api/admin/bookings/" + pendingBookingId + "/review-context")
                        .header("Authorization", "Bearer " + token(secondCustomer, "CUSTOMER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/bookings/" + pendingBookingId + "/review-context")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingBooking.status", is("PENDING_ADMIN_REVIEW")))
                .andExpect(jsonPath("$.previousOpenBooking.status", is("REQUESTED")));
        mockMvc.perform(patch("/api/admin/bookings/" + pendingBookingId + "/review")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJECTED")));
        Booking rejectedBooking = bookings.findById(UUID.fromString(pendingBookingId)).orElseThrow();
        assertNotNull(rejectedBooking.getAdminReviewedByAccountId());
        assertNotNull(rejectedBooking.getAdminReviewedAt());
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(secondCustomer, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Quota đã được giải phóng"}
                                """.formatted(packageId, start.plusHours(12))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PENDING_ADMIN_REVIEW")));

        // 3. Second open booking succeeds, but waits for Admin review.
        String secondBooking = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lần 2"}
                                """.formatted(packageId, start.plusHours(2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PENDING_ADMIN_REVIEW")))
                .andReturn().getResponse().getContentAsString();
        String secondBookingId = secondBooking.replaceAll("(?s).*\"id\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(anotherCustomer, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Pending slot conflict"}
                                """.formatted(packageId, start.plusHours(2).plusMinutes(30))))
                .andExpect(status().isConflict());

        // Provider cannot accept it before Admin approval.
        mockMvc.perform(patch("/api/provider/bookings/" + secondBookingId + "/status")
                        .header("Authorization", "Bearer " + token(providerAccountId, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isConflict());

        // Only Admin can approve; approval releases the booking to the provider.
        UUID reviewingAdminId = UUID.randomUUID();
        mockMvc.perform(patch("/api/admin/bookings/" + secondBookingId + "/review")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/bookings/" + secondBookingId + "/review")
                        .header("Authorization", "Bearer " + token(reviewingAdminId, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REQUESTED")));
        Booking approvedBooking = bookings.findById(UUID.fromString(secondBookingId)).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(reviewingAdminId, approvedBooking.getAdminReviewedByAccountId());
        assertNotNull(approvedBooking.getAdminReviewedAt());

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
    void dynamicallyCreatedCategoryUsesTheSameQuotaAndSlotOverlapRules() throws Exception {
        String categoryId = "a".repeat(40);
        UUID customerId = UUID.randomUUID();
        UUID providerAccountId = UUID.randomUUID();
        UUID providerProfileId = UUID.randomUUID();
        UUID packageId = UUID.randomUUID();
        when(catalog.getApprovedPackage(packageId))
                .thenReturn(new PackageDetailsResponse(packageId, providerProfileId, categoryId,
                        "Gói danh mục mới", new BigDecimal("100000"), 60, "APPROVED"));
        when(profiles.getApprovedProvider(categoryId, providerProfileId))
                .thenReturn(new ProviderDetailsResponse(providerProfileId, providerAccountId, "Provider",
                        List.of(categoryId),
                        List.of(new MarketplaceCategoryResponse(categoryId, "Danh mục mới", "Mô tả")),
                        "APPROVED"));
        OffsetDateTime start = OffsetDateTime.now().plusDays(3).withNano(0);

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch 1"}
                                """.formatted(packageId, start)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Trùng giờ"}
                                """.formatted(packageId, start.plusMinutes(30))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch 2"}
                                """.formatted(packageId, start.plusHours(2))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch 3"}
                                """.formatted(packageId, start.plusHours(4))))
                .andExpect(status().isConflict());

        org.junit.jupiter.api.Assertions.assertEquals(categoryId,
                bookings.findAll().get(0).getCategoryId());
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

    @Test
    void concurrentQuotaAndProviderSlotChecksAreSerialized() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID providerAccountId = UUID.randomUUID();
        UUID providerProfileId = UUID.randomUUID();
        UUID packageId = UUID.randomUUID();
        when(catalog.getApprovedPackage(packageId))
                .thenReturn(new PackageDetailsResponse(packageId, providerProfileId, "cleaning", "Dọn dẹp",
                        new BigDecimal("100000"), 60, "APPROVED"));
        when(profiles.getApprovedProvider("cleaning", providerProfileId))
                .thenReturn(new ProviderDetailsResponse(providerProfileId, providerAccountId, "Thợ Giỏi",
                        List.of("cleaning"),
                        List.of(new MarketplaceCategoryResponse("cleaning", "Dọn dẹp", "Mô tả")), "APPROVED"));

        OffsetDateTime start = OffsetDateTime.now().plusDays(5).withNano(0);
        createBookingStatus(customerId, packageId, start);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            CompletableFuture<Integer> first = CompletableFuture.supplyAsync(
                    () -> createBookingStatus(customerId, packageId, start.plusHours(2)), executor);
            CompletableFuture<Integer> second = CompletableFuture.supplyAsync(
                    () -> createBookingStatus(customerId, packageId, start.plusHours(4)), executor);
            List<Integer> results = List.of(first.join(), second.join());
            assertTrue(results.contains(200));
            assertTrue(results.contains(409));
        }

        UUID firstCustomer = UUID.randomUUID();
        UUID secondCustomer = UUID.randomUUID();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            CompletableFuture<Integer> first = CompletableFuture.supplyAsync(
                    () -> createBookingStatus(firstCustomer, packageId, start.plusHours(8)), executor);
            CompletableFuture<Integer> second = CompletableFuture.supplyAsync(
                    () -> createBookingStatus(secondCustomer, packageId, start.plusHours(8)), executor);
            List<Integer> results = List.of(first.join(), second.join());
            assertTrue(results.contains(200));
            assertTrue(results.contains(409));
        }
    }

    private int createBookingStatus(UUID customerId, UUID packageId, OffsetDateTime scheduledAt) {
        try {
            return mockMvc.perform(post("/api/bookings")
                            .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Dọn nhà"}
                                    """.formatted(packageId, scheduledAt)))
                    .andReturn().getResponse().getStatus();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String token(UUID id, String role) {
        return JwtTestKeys.token(id, role, "Test User");
    }
}
