package com.doan1.booking;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.booking.dto.response.PackageDetailsResponse;
import com.doan1.booking.dto.response.ProviderCategoryResponse;
import com.doan1.booking.dto.response.ProviderDetailsResponse;
import com.doan1.booking.entity.Booking;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

@SpringBootTest(
    properties = {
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
class BookingSlotAndQuotaTests extends BookingServiceTestSupport {
  @Test
  void concurrentQuotaAndProviderSlotChecksAreSerialized() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID providerAccountId = UUID.randomUUID();
    UUID providerProfileId = UUID.randomUUID();
    UUID packageId = UUID.randomUUID();
    when(catalog.getApprovedPackage(packageId))
        .thenReturn(
            new PackageDetailsResponse(
                packageId,
                providerProfileId,
                "cleaning",
                "Dọn dẹp",
                new BigDecimal("100000"),
                60,
                "APPROVED"));
    when(profiles.getApprovedProvider("cleaning", providerProfileId))
        .thenReturn(
            new ProviderDetailsResponse(
                providerProfileId,
                providerAccountId,
                "Thợ Giỏi",
                List.of("cleaning"),
                List.of(new ProviderCategoryResponse("cleaning", "Dọn dẹp", "Mô tả")),
                "APPROVED"));

    OffsetDateTime start = OffsetDateTime.now().plusDays(5).withNano(0);
    createBookingStatus(customerId, packageId, start);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      CompletableFuture<Integer> first =
          CompletableFuture.supplyAsync(
              () -> createBookingStatus(customerId, packageId, start.plusHours(2)), executor);
      CompletableFuture<Integer> second =
          CompletableFuture.supplyAsync(
              () -> createBookingStatus(customerId, packageId, start.plusHours(4)), executor);
      List<Integer> results = List.of(first.join(), second.join());
      assertTrue(results.contains(200));
      assertTrue(results.contains(409));
    }

    UUID firstCustomer = UUID.randomUUID();
    UUID secondCustomer = UUID.randomUUID();
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      CompletableFuture<Integer> first =
          CompletableFuture.supplyAsync(
              () -> createBookingStatus(firstCustomer, packageId, start.plusHours(8)), executor);
      CompletableFuture<Integer> second =
          CompletableFuture.supplyAsync(
              () -> createBookingStatus(secondCustomer, packageId, start.plusHours(8)), executor);
      List<Integer> results = List.of(first.join(), second.join());
      assertTrue(results.contains(200));
      assertTrue(results.contains(409));
    }
  }

  @Test
  void dynamicallyCreatedCategoryUsesTheSameQuotaAndSlotOverlapRules() throws Exception {
    String categoryId = "a".repeat(40);
    UUID customerId = UUID.randomUUID();
    UUID providerAccountId = UUID.randomUUID();
    UUID providerProfileId = UUID.randomUUID();
    UUID packageId = UUID.randomUUID();
    when(catalog.getApprovedPackage(packageId))
        .thenReturn(
            new PackageDetailsResponse(
                packageId,
                providerProfileId,
                categoryId,
                "Gói danh mục mới",
                new BigDecimal("100000"),
                60,
                "APPROVED"));
    when(profiles.getApprovedProvider(categoryId, providerProfileId))
        .thenReturn(
            new ProviderDetailsResponse(
                providerProfileId,
                providerAccountId,
                "Provider",
                List.of(categoryId),
                List.of(new ProviderCategoryResponse(categoryId, "Danh mục mới", "Mô tả")),
                "APPROVED"));
    OffsetDateTime start = OffsetDateTime.now().plusDays(3).withNano(0);

    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch 1"}
                                """
                        .formatted(packageId, start)))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Trùng giờ"}
                                """
                        .formatted(packageId, start.plusMinutes(30))))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch 2"}
                                """
                        .formatted(packageId, start.plusHours(2))))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch 3"}
                                """
                        .formatted(packageId, start.plusHours(4))))
        .andExpect(status().isConflict());

    org.junit.jupiter.api.Assertions.assertEquals(
        categoryId, bookings.findAll().get(0).getCategoryId());
  }

  @Test
  void slotOverlapAndCategoryOpenQuotaAreEnforced() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID providerAccountId = UUID.randomUUID();
    UUID providerProfileId = UUID.randomUUID();
    UUID packageId = UUID.randomUUID();

    when(catalog.getApprovedPackage(packageId))
        .thenReturn(
            new PackageDetailsResponse(
                packageId,
                providerProfileId,
                "cleaning",
                "Dọn dẹp nhanh",
                new BigDecimal("100000"),
                60,
                "APPROVED"));
    when(profiles.getApprovedProvider("cleaning", providerProfileId))
        .thenReturn(
            new ProviderDetailsResponse(
                providerProfileId,
                providerAccountId,
                "Thợ Giỏi",
                List.of("cleaning"),
                List.of(new ProviderCategoryResponse("cleaning", "Dọn dẹp", "Mô tả")),
                "APPROVED"));

    OffsetDateTime start = OffsetDateTime.now().plusDays(3).withNano(0);

    // 1. First booking succeeds [start, start + 60m)
    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lần 1"}
                                """
                        .formatted(packageId, start)))
        .andExpect(status().isOk());

    // 2. Overlapping booking for same provider [start + 30m, start + 90m) fails with 409
    UUID anotherCustomer = UUID.randomUUID();
    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(anotherCustomer, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Trùng giờ"}
                                """
                        .formatted(packageId, start.plusMinutes(30))))
        .andExpect(status().isConflict());

    UUID secondCustomer = UUID.randomUUID();
    String pendingBookingId = null;
    for (int bookingIndex = 0; bookingIndex < 2; bookingIndex++) {
      String created =
          mockMvc
              .perform(
                  post("/api/bookings")
                      .header("Authorization", "Bearer " + token(secondCustomer, "CUSTOMER"))
                      .contentType(MediaType.APPLICATION_JSON)
                      .content(
                          """
                                    {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lịch lặp"}
                                    """
                              .formatted(packageId, start.plusHours(8 + bookingIndex * 2))))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      if (bookingIndex == 1) {
        pendingBookingId = created.replaceAll("(?s).*\"id\":\"([^\"]+)\".*", "$1");
      }
    }
    mockMvc
        .perform(
            get("/api/admin/bookings/" + pendingBookingId + "/review-context")
                .header("Authorization", "Bearer " + token(secondCustomer, "CUSTOMER")))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/admin/bookings/" + pendingBookingId + "/review-context")
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pendingBooking.status", is("PENDING_ADMIN_REVIEW")))
        .andExpect(jsonPath("$.previousOpenBooking.status", is("REQUESTED")));
    mockMvc
        .perform(
            patch("/api/admin/bookings/" + pendingBookingId + "/review")
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECT\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("REJECTED")));
    assertReviewEvents(pendingBookingId, "PENDING_ADMIN_REVIEW", "REJECTED");
    Booking rejectedBooking = bookings.findById(UUID.fromString(pendingBookingId)).orElseThrow();
    assertNotNull(rejectedBooking.getAdminReviewedByAccountId());
    assertNotNull(rejectedBooking.getAdminReviewedAt());
    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(secondCustomer, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Quota đã được giải phóng"}
                                """
                        .formatted(packageId, start.plusHours(12))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("PENDING_ADMIN_REVIEW")));

    // 3. Second open booking succeeds, but waits for Admin review.
    String secondBooking =
        mockMvc
            .perform(
                post("/api/bookings")
                    .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lần 2"}
                                """
                            .formatted(packageId, start.plusHours(2))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status", is("PENDING_ADMIN_REVIEW")))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String secondBookingId = secondBooking.replaceAll("(?s).*\"id\":\"([^\"]+)\".*", "$1");

    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(anotherCustomer, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Pending slot conflict"}
                                """
                        .formatted(packageId, start.plusHours(2).plusMinutes(30))))
        .andExpect(status().isConflict());

    // Provider cannot accept it before Admin approval.
    mockMvc
        .perform(
            patch("/api/provider/bookings/" + secondBookingId + "/status")
                .header("Authorization", "Bearer " + token(providerAccountId, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\"}"))
        .andExpect(status().isConflict());

    // Only Admin can approve; approval releases the booking to the provider.
    UUID reviewingAdminId = UUID.randomUUID();
    mockMvc
        .perform(
            patch("/api/admin/bookings/" + secondBookingId + "/review")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            patch("/api/admin/bookings/" + secondBookingId + "/review")
                .header("Authorization", "Bearer " + token(reviewingAdminId, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("REQUESTED")));
    Booking approvedBooking = bookings.findById(UUID.fromString(secondBookingId)).orElseThrow();
    org.junit.jupiter.api.Assertions.assertEquals(
        reviewingAdminId, approvedBooking.getAdminReviewedByAccountId());
    assertNotNull(approvedBooking.getAdminReviewedAt());
    assertReviewEvents(secondBookingId, "PENDING_ADMIN_REVIEW", "REQUESTED");

    // 4. Third open booking in same category for same customer is blocked (quota = 2)
    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Lần 3"}
                                """
                        .formatted(packageId, start.plusHours(4))))
        .andExpect(status().isConflict());
  }

  private void assertReviewEvents(String bookingId, String... expected) throws Exception {
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var statuses = new java.util.ArrayList<String>();
    for (var row : outboxEvents.findAll()) {
      if (!"booking.admin-review".equals(row.getRoutingKey())) continue;
      var event = mapper.readTree(row.getPayload());
      if (!bookingId.equals(event.path("bookingId").asText())) continue;
      org.junit.jupiter.api.Assertions.assertEquals(
          row.getId().toString(), event.path("eventId").asText());
      statuses.add(event.path("status").asText());
    }
    org.junit.jupiter.api.Assertions.assertEquals(
        java.util.Arrays.stream(expected).sorted().toList(), statuses.stream().sorted().toList());
  }
}
