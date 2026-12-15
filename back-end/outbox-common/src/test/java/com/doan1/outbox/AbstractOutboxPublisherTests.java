package com.doan1.outbox;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class AbstractOutboxPublisherTests {
    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final TestEvent event = new TestEvent(UUID.randomUUID());
    private final TestPublisher publisher = new TestPublisher(rabbitTemplate, event);

    @BeforeEach
    void setUp() {
        publisher.saved = false;
    }

    @Test
    void marksEventPublishedOnlyAfterRabbitConfirmsDelivery() {
        doAnswer(invocation -> {
                    CorrelationData correlation = invocation.getArgument(4);
                    publisher.correlation = correlation;
                    return null;
                }).when(rabbitTemplate).convertAndSend(
                        eq("doan1.events"), eq("test.event"), eq("{}"),
                        any(MessagePostProcessor.class), any(CorrelationData.class));

        publisher.publishPending();
        publisher.correlation.getFuture().complete(new CorrelationData.Confirm(true, null));

        assertNotNull(event.publishedAt);
        verify(rabbitTemplate).setMandatory(true);
        org.junit.jupiter.api.Assertions.assertTrue(publisher.saved);
    }

    @Test
    void leavesEventPendingWhenRabbitRejectsDelivery() {
        doAnswer(invocation -> {
                    publisher.correlation = invocation.getArgument(4);
                    return null;
                }).when(rabbitTemplate).convertAndSend(
                        eq("doan1.events"), eq("test.event"), eq("{}"),
                        any(MessagePostProcessor.class), any(CorrelationData.class));

        publisher.publishPending();
        publisher.correlation.getFuture().complete(new CorrelationData.Confirm(false, "rejected"));

        assertNull(event.publishedAt);
        org.junit.jupiter.api.Assertions.assertFalse(publisher.saved);
    }

    private static final class TestEvent {
        private final UUID id;
        private Instant publishedAt;

        private TestEvent(UUID id) {
            this.id = id;
        }
    }

    private static final class TestPublisher extends AbstractOutboxPublisher<TestEvent> {
        private final TestEvent event;
        private CorrelationData correlation;
        private boolean saved;

        private TestPublisher(RabbitTemplate rabbitTemplate, TestEvent event) {
            super(rabbitTemplate, "Test");
            this.event = event;
        }

        @Override
        protected List<TestEvent> findPendingEvents() {
            return List.of(event);
        }

        @Override
        protected UUID eventId(TestEvent event) {
            return event.id;
        }

        @Override
        protected String exchangeName(TestEvent event) {
            return "doan1.events";
        }

        @Override
        protected String routingKey(TestEvent event) {
            return "test.event";
        }

        @Override
        protected String payload(TestEvent event) {
            return "{}";
        }

        @Override
        protected Optional<TestEvent> findById(UUID id) {
            return Optional.of(event);
        }

        @Override
        protected void markPublished(TestEvent event, Instant publishedAt) {
            event.publishedAt = publishedAt;
        }

        @Override
        protected void save(TestEvent event) {
            saved = true;
        }
    }
}
