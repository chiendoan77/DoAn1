package com.doan1.profile.service;

import com.doan1.outbox.AbstractOutboxPublisher;
import com.doan1.profile.entity.ProfileOutboxEvent;
import com.doan1.profile.enums.ProfileOutboxStatus;
import com.doan1.profile.repository.ProfileOutboxEventRepository;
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
public class ProfileOutboxPublisher extends AbstractOutboxPublisher<ProfileOutboxEvent> {
    private final ProfileOutboxEventRepository events;

    public ProfileOutboxPublisher(ProfileOutboxEventRepository events, RabbitTemplate rabbitTemplate) {
        super(rabbitTemplate, "Profile");
        this.events = events;
    }

    @Override
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPending() {
        super.publishPending();
    }

    @Override
    protected List<ProfileOutboxEvent> findPendingEvents() {
        return events.findTop50ByStatusOrderByCreatedAtAsc(ProfileOutboxStatus.PENDING);
    }

    @Override
    protected UUID eventId(ProfileOutboxEvent event) {
        return event.getId();
    }

    @Override
    protected String exchangeName(ProfileOutboxEvent event) {
        return event.getExchangeName();
    }

    @Override
    protected String routingKey(ProfileOutboxEvent event) {
        return event.getRoutingKey();
    }

    @Override
    protected String payload(ProfileOutboxEvent event) {
        return event.getPayload();
    }

    @Override
    protected Optional<ProfileOutboxEvent> findById(UUID id) {
        return events.findById(id);
    }

    @Override
    protected void markPublished(ProfileOutboxEvent event, Instant publishedAt) {
        event.markPublished(publishedAt);
    }

    @Override
    protected void save(ProfileOutboxEvent event) {
        events.save(event);
    }
}
