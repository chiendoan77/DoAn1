package com.doan1.profile.service;

import com.doan1.profile.entity.ProfileOutboxEvent;
import com.doan1.profile.enums.ProfileOutboxStatus;
import com.doan1.profile.repository.ProfileOutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class ProfileOutboxPublisher {
    private static final Logger logger = LoggerFactory.getLogger(ProfileOutboxPublisher.class);
    private final ProfileOutboxEventRepository events;
    private final RabbitTemplate rabbitTemplate;
    private final Map<UUID, Instant> inFlight = new ConcurrentHashMap<>();

    public ProfileOutboxPublisher(ProfileOutboxEventRepository events, RabbitTemplate rabbitTemplate) {
        this.events = events;
        this.rabbitTemplate = rabbitTemplate;
        this.rabbitTemplate.setMandatory(true);
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPending() {
        Instant staleBefore = Instant.now().minusSeconds(30);
        inFlight.entrySet().removeIf(entry -> entry.getValue().isBefore(staleBefore));
        for (ProfileOutboxEvent event : events.findTop50ByStatusOrderByCreatedAtAsc(ProfileOutboxStatus.PENDING)) {
            if (inFlight.putIfAbsent(event.getId(), Instant.now()) == null) {
                publish(event);
            }
        }
    }

    private void publish(ProfileOutboxEvent event) {
        CorrelationData correlation = new CorrelationData(event.getId().toString());
        try {
            rabbitTemplate.convertAndSend(
                    event.getExchangeName(), event.getRoutingKey(), event.getPayload(),
                    message -> {
                        message.getMessageProperties().setContentType(MessageProperties.CONTENT_TYPE_JSON);
                        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return message;
                    }, correlation);
            correlation.getFuture().whenComplete((confirm, failure) -> {
                try {
                    if (failure != null) {
                        logger.error("Profile event {} was not confirmed by RabbitMQ.", event.getId(), failure);
                    } else if (confirm == null || !confirm.isAck()) {
                        logger.error("Profile event {} was rejected by RabbitMQ: {}",
                                event.getId(), confirm == null ? "missing publisher confirmation" : confirm.getReason());
                    } else if (correlation.getReturned() != null) {
                        logger.error("Profile event {} was returned by RabbitMQ: {}",
                                event.getId(), correlation.getReturned().getReplyText());
                    } else {
                        try {
                            events.findById(event.getId()).ifPresent(pending -> {
                                pending.markPublished(Instant.now());
                                events.save(pending);
                            });
                        } catch (RuntimeException exception) {
                            logger.error("Could not mark Profile event {} as published; it will be retried.",
                                    event.getId(), exception);
                        }
                    }
                } finally {
                    inFlight.remove(event.getId());
                }
            });
        } catch (RuntimeException exception) {
            inFlight.remove(event.getId());
            logger.error("Could not publish Profile event {}; it will be retried.", event.getId(), exception);
        }
    }
}
