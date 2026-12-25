package com.doan1.booking;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.booking.entity.Booking;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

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
class BookingAdminTests extends BookingServiceTestSupport {
  @Test
  void adminCanListBookingsWithPaginationAndStatusFilter() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID providerAccountId = UUID.randomUUID();
    UUID providerProfileId = UUID.randomUUID();
    UUID packageId = UUID.randomUUID();

    OffsetDateTime now = OffsetDateTime.now().plusDays(1).withNano(0);
    Booking booking1 =
        new Booking(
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
            "Ghi chú",
            java.time.Instant.now());
    Booking booking2 =
        new Booking(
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
            "Ghi chú",
            java.time.Instant.now());
    booking2.setStatus(com.doan1.booking.enums.BookingStatus.COMPLETED);

    bookings.save(booking1);
    bookings.save(booking2);

    // Non-admin is forbidden
    mockMvc
        .perform(
            get("/api/admin/bookings")
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER")))
        .andExpect(status().isForbidden());

    // Admin can list all bookings
    UUID adminId = UUID.randomUUID();
    String adminToken = "Bearer " + token(adminId, "ADMIN");
    mockMvc
        .perform(
            get("/api/admin/bookings")
                .header("Authorization", adminToken)
                .param("page", "0")
                .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()", is(2)));

    // Admin can filter by status
    mockMvc
        .perform(
            get("/api/admin/bookings")
                .header("Authorization", adminToken)
                .param("status", "REQUESTED")
                .param("page", "0")
                .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()", is(1)))
        .andExpect(jsonPath("$[0].status", is("REQUESTED")));
  }
}
