package com.doan1.booking.service;

import com.doan1.booking.entity.Booking;
import com.doan1.booking.entity.BookingOutboxEvent;
import com.doan1.booking.repository.BookingOutboxEventRepository;
import com.doan1.events.BookingCancelledEvent;
import com.doan1.events.BookingCompletedEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class BookingEventOutbox {
  private final BookingOutboxEventRepository outbox;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  public BookingEventOutbox(
      BookingOutboxEventRepository outbox, ObjectMapper objectMapper, Clock clock) {
    this.outbox = outbox;
    this.objectMapper = objectMapper;
    this.clock = clock;
  }

  void writeCancelledEvent(Booking booking, String cancelledByRole, String reason) {
    UUID eventId = UUID.randomUUID();
    Instant now = clock.instant();
    try {
      String payload =
          objectMapper.writeValueAsString(
              new BookingCancelledEvent(
                  eventId,
                  "BookingCancelled",
                  booking.getId(),
                  booking.getCustomerAccountId(),
                  booking.getProviderAccountId(),
                  cancelledByRole,
                  reason,
                  now));
      outbox.save(
          new BookingOutboxEvent(
              eventId, booking.getId(), "BookingCancelled", "booking.cancelled", payload, now));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize BookingCancelled event.", exception);
    }
  }

  void writeCompletedEvent(Booking booking) {
    UUID eventId = UUID.randomUUID();
    try {
      String payload =
          objectMapper.writeValueAsString(
              new BookingCompletedEvent(
                  eventId,
                  "BookingCompleted",
                  booking.getId(),
                  booking.getCustomerAccountId(),
                  booking.getProviderAccountId(),
                  booking.getCustomerName(),
                  booking.getProviderName(),
                  booking.getPackageName()));
      outbox.save(
          new BookingOutboxEvent(
              eventId, booking.getId(), "BookingCompleted", payload, clock.instant()));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize BookingCompleted event.", exception);
    }
  }
}
