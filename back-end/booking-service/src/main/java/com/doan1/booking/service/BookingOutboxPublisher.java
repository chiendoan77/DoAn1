package com.doan1.booking.service;

import com.doan1.booking.entity.BookingOutboxEvent;
import com.doan1.booking.repository.BookingOutboxEventRepository;
import com.doan1.outbox.AbstractOutboxPublisher;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class BookingOutboxPublisher extends AbstractOutboxPublisher<BookingOutboxEvent> {
    private final BookingOutboxEventRepository events;

    public BookingOutboxPublisher(BookingOutboxEventRepository events, RabbitTemplate rabbit) {
        super(rabbit, "Booking");
        this.events = events;
    }

    @Override
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPending() {
        super.publishPending();
    }

    @Override
    protected List<BookingOutboxEvent> findPendingEvents() {
        return events.findTop50ByStatusOrderByCreatedAtAsc("PENDING");
    }

    @Override
    protected UUID eventId(BookingOutboxEvent event) {
        return event.getId();
    }

    @Override
    protected String exchangeName(BookingOutboxEvent event) {
        return event.getExchangeName();
    }

    @Override
    protected String routingKey(BookingOutboxEvent event) {
        return event.getRoutingKey();
    }

    @Override
    protected String payload(BookingOutboxEvent event) {
        return event.getPayload();
    }

    @Override
    protected Optional<BookingOutboxEvent> findById(UUID id) {
        return events.findById(id);
    }

    @Override
    protected void markPublished(BookingOutboxEvent event, Instant publishedAt) {
        event.markPublished(publishedAt);
    }

    @Override
    protected void save(BookingOutboxEvent event) {
        events.save(event);
    }
}
