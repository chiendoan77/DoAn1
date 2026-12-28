package com.doan1.booking;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.booking.dto.response.PackageDetailsResponse;
import com.doan1.booking.dto.response.ProviderCategoryResponse;
import com.doan1.booking.dto.response.ProviderDetailsResponse;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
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
class BookingCancellationTests extends BookingServiceTestSupport {
  @Test
  void customerAndProviderCanCancelBookingAndReleasesQuota() throws Exception {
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

    OffsetDateTime start = OffsetDateTime.now().plusDays(4).withNano(0);

    String result =
        mockMvc
            .perform(
                post("/api/bookings")
                    .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Cần hủy"}
                                """
                            .formatted(packageId, start)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String bookingId = result.replaceAll("(?s).*\"id\":\"([^\"]+)\".*", "$1");

    // Customer cancels booking
    mockMvc
        .perform(
            patch("/api/bookings/" + bookingId + "/cancel")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"reason":"Có việc bận đột xuất"}
                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("CANCELLED")))
        .andExpect(jsonPath("$.cancelReason", is("Có việc bận đột xuất")));

    mockMvc
        .perform(
            patch("/api/bookings/" + bookingId + "/cancel")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"reason":"Hủy lần nữa"}
                                """))
        .andExpect(status().isConflict());

    // Quota is released: customer can now create two more bookings
    mockMvc
        .perform(
            post("/api/bookings")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Mới 1"}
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
                                {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Mới 2"}
                                """
                        .formatted(packageId, start.plusHours(4))))
        .andExpect(status().isOk());
    var pending =
        bookings.findAll().stream()
            .filter(
                b -> b.getStatus() == com.doan1.booking.enums.BookingStatus.PENDING_ADMIN_REVIEW)
            .findFirst()
            .orElseThrow();
    String admin = "Bearer " + token(UUID.randomUUID(), "ADMIN");
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/admin/bookings/pending-count")
                .header("Authorization", admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", is(1)));
    mockMvc
        .perform(
            patch("/api/bookings/" + pending.getId() + "/cancel")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER")))
        .andExpect(status().isOk());
    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/admin/bookings/pending-count")
                .header("Authorization", admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", is(0)));
    var changes =
        outboxEvents.findAll().stream()
            .filter(event -> "booking.admin-review".equals(event.getRoutingKey()))
            .toList();
    org.junit.jupiter.api.Assertions.assertEquals(2, changes.size());
    org.junit.jupiter.api.Assertions.assertTrue(
        changes.stream()
            .anyMatch(
                event ->
                    event.getPayload().contains("BookingAdminReviewClosed")
                        && event.getPayload().contains("CANCELLED")));
  }
}
