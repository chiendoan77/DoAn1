package com.doan1.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.doan1.booking.entity.BookingOutboxEvent;
import com.doan1.booking.repository.BookingOutboxEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class BookingOutboxPublisherTests {
  @ParameterizedTest
  @CsvSource({"true,false,PUBLISHED", "false,false,PENDING", "true,true,PENDING"})
  void publishesOnlyAfterRoutedAck(boolean ack, boolean returned, String expected) {
    var store = mock(BookingOutboxEventRepository.class);
    var broker = mock(RabbitTemplate.class);
    var event =
        new BookingOutboxEvent(
            UUID.randomUUID(), UUID.randomUUID(), "BookingCompleted", "{}", Instant.now());
    when(store.findTop50ByStatusOrderByCreatedAtAsc("PENDING")).thenReturn(List.of(event));
    when(store.findById(event.getId())).thenReturn(Optional.of(event));

    new BookingOutboxPublisher(store, broker, Clock.systemUTC()).publishPending();

    var correlation = ArgumentCaptor.forClass(CorrelationData.class);
    verify(broker).setMandatory(true);
    verify(broker)
        .convertAndSend(
            eq("doan1.events"),
            eq("booking.completed"),
            eq("{}"),
            any(MessagePostProcessor.class),
            correlation.capture());
    assertEquals("PENDING", event.getStatus());
    verify(store, never()).save(any());

    var sent = correlation.getValue();
    if (returned) sent.setReturned(mock(ReturnedMessage.class));
    sent.getFuture().complete(new CorrelationData.Confirm(ack, null));
    assertEquals(expected, event.getStatus());
    verify(store, times("PUBLISHED".equals(expected) ? 1 : 0)).save(event);
  }
}
