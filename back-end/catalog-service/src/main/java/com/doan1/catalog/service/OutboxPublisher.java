package com.doan1.catalog.service;

import com.doan1.catalog.entity.OutboxEvent;
import com.doan1.catalog.enums.OutboxStatus;
import com.doan1.catalog.repository.OutboxEventRepository;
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
public class OutboxPublisher extends AbstractOutboxPublisher<OutboxEvent> {
    private final OutboxEventRepository outbox;

    public OutboxPublisher(OutboxEventRepository outbox, RabbitTemplate rabbitTemplate) {
        super(rabbitTemplate, "Catalog");
        this.outbox = outbox;
    }

    @Override
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPending() {
        super.publishPending();
    }

    @Override
    protected List<OutboxEvent> findPendingEvents() {
        return outbox.findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
    }

    @Override
    protected UUID eventId(OutboxEvent event) {
        return event.getId();
    }

    @Override
    protected String exchangeName(OutboxEvent event) {
        return event.getExchangeName();
    }

    @Override
    protected String routingKey(OutboxEvent event) {
        return event.getRoutingKey();
    }

    @Override
    protected String payload(OutboxEvent event) {
        return event.getPayload();
    }

    @Override
    protected Optional<OutboxEvent> findById(UUID id) {
        return outbox.findById(id);
    }

    @Override
    protected void markPublished(OutboxEvent event, Instant publishedAt) {
        event.markPublished(publishedAt);
    }

    @Override
    protected void save(OutboxEvent event) {
        outbox.save(event);
    }
}
