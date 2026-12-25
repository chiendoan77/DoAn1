package com.doan1.outbox;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public abstract class AbstractOutboxPublisher<E> {
  private static final Logger logger = LoggerFactory.getLogger(AbstractOutboxPublisher.class);
  private final String publisherName;
  private final RabbitTemplate rabbitTemplate;
  private final Clock clock;
  private final Map<UUID, Instant> inFlight = new ConcurrentHashMap<>();

  protected AbstractOutboxPublisher(
      RabbitTemplate rabbitTemplate, Clock clock, String publisherName) {
    this.rabbitTemplate = rabbitTemplate;
    this.clock = clock;
    this.publisherName = publisherName;
    this.rabbitTemplate.setMandatory(true);
  }

  public void publishPending() {
    Instant staleBefore = clock.instant().minusSeconds(30);
    inFlight.entrySet().removeIf(entry -> entry.getValue().isBefore(staleBefore));
    for (E event : findPendingEvents()) {
      UUID id = eventId(event);
      if (inFlight.putIfAbsent(id, clock.instant()) == null) {
        publish(event, id);
      }
    }
  }

  protected abstract List<E> findPendingEvents();

  protected abstract UUID eventId(E event);

  protected abstract String exchangeName(E event);

  protected abstract String routingKey(E event);

  protected abstract String payload(E event);

  protected abstract Optional<E> findById(UUID id);

  protected abstract void markPublished(E event, Instant publishedAt);

  protected abstract void save(E event);

  private void publish(E event, UUID id) {
    CorrelationData correlation = new CorrelationData(id.toString());
    try {
      rabbitTemplate.convertAndSend(
          exchangeName(event),
          routingKey(event),
          payload(event),
          message -> {
            message.getMessageProperties().setContentType(MessageProperties.CONTENT_TYPE_JSON);
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            return message;
          },
          correlation);
      correlation
          .getFuture()
          .whenComplete(
              (confirm, failure) -> {
                try {
                  if (failure != null) {
                    logger.error(
                        "{} event {} was not confirmed by RabbitMQ; it will be retried.",
                        publisherName,
                        id,
                        failure);
                  } else if (confirm == null || !confirm.isAck()) {
                    logger.error(
                        "{} event {} was rejected by RabbitMQ; it will be retried.",
                        publisherName,
                        id);
                  } else if (correlation.getReturned() != null) {
                    logger.error(
                        "{} event {} was returned by RabbitMQ; it will be retried.",
                        publisherName,
                        id);
                  } else {
                    markDelivered(id);
                  }
                } finally {
                  inFlight.remove(id);
                }
              });
    } catch (RuntimeException exception) {
      inFlight.remove(id);
      logger.error(
          "Could not publish {} event {}; it will be retried.", publisherName, id, exception);
    }
  }

  private void markDelivered(UUID id) {
    try {
      findById(id)
          .ifPresent(
              event -> {
                markPublished(event, clock.instant());
                save(event);
              });
    } catch (RuntimeException exception) {
      logger.error(
          "Could not mark {} event {} as published; it will be retried.",
          publisherName,
          id,
          exception);
    }
  }
}
