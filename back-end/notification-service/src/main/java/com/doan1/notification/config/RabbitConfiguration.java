package com.doan1.notification.config;

import com.doan1.outbox.RabbitEventsConfiguration;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.retry.interceptor.RetryOperationsInterceptor;

@Configuration
@Import(RabbitEventsConfiguration.class)
public class RabbitConfiguration {
  @Bean
  TopicExchange deadLetterExchange() {
    return new TopicExchange("doan1.events.dlx", true, false);
  }

  @Bean
  Queue packageNotificationsQueue() {
    return QueueBuilder.durable("notifications.catalog")
        .deadLetterExchange("doan1.events.dlx")
        .deadLetterRoutingKey("catalog.package.failed")
        .build();
  }

  @Bean
  Queue packageNotificationsDeadLetterQueue() {
    return QueueBuilder.durable("notifications.catalog.dlq").build();
  }

  @Bean
  Queue bookingNotificationsQueue() {
    return QueueBuilder.durable("notifications.booking")
        .deadLetterExchange("doan1.events.dlx")
        .deadLetterRoutingKey("notification.booking.failed")
        .build();
  }

  @Bean
  Queue bookingNotificationsDeadLetterQueue() {
    return QueueBuilder.durable("notifications.booking.dlq").build();
  }

  @Bean
  Queue bookingReviewQueue() {
    return QueueBuilder.durable("notifications.booking.admin-review")
        .deadLetterExchange("doan1.events.dlx")
        .deadLetterRoutingKey("notification.booking.failed")
        .build();
  }

  @Bean
  Binding bookingReviewBinding(Queue bookingReviewQueue, TopicExchange eventsExchange) {
    return BindingBuilder.bind(bookingReviewQueue).to(eventsExchange).with("booking.admin-review");
  }

  @Bean
  Queue bookingCancelledNotificationsQueue() {
    return QueueBuilder.durable("notifications.booking.cancelled")
        .deadLetterExchange("doan1.events.dlx")
        .deadLetterRoutingKey("notification.booking.cancelled.failed")
        .build();
  }

  @Bean
  Queue bookingCancelledNotificationsDeadLetterQueue() {
    return QueueBuilder.durable("notifications.booking.cancelled.dlq").build();
  }

  @Bean
  Queue providerNotificationsQueue() {
    return QueueBuilder.durable("notifications.provider")
        .deadLetterExchange("doan1.events.dlx")
        .deadLetterRoutingKey("notification.provider.failed")
        .build();
  }

  @Bean
  Queue providerNotificationsDeadLetterQueue() {
    return QueueBuilder.durable("notifications.provider.dlq").build();
  }

  @Bean
  Binding packageEventsBinding(Queue packageNotificationsQueue, TopicExchange eventsExchange) {
    return BindingBuilder.bind(packageNotificationsQueue)
        .to(eventsExchange)
        .with("catalog.package.#");
  }

  @Bean
  Binding packageDeadLetterBinding(
      Queue packageNotificationsDeadLetterQueue, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(packageNotificationsDeadLetterQueue)
        .to(deadLetterExchange)
        .with("catalog.package.failed");
  }

  @Bean
  Binding bookingEventsBinding(Queue bookingNotificationsQueue, TopicExchange eventsExchange) {
    return BindingBuilder.bind(bookingNotificationsQueue)
        .to(eventsExchange)
        .with("booking.completed");
  }

  @Bean
  Binding bookingDeadLetterBinding(
      Queue bookingNotificationsDeadLetterQueue, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(bookingNotificationsDeadLetterQueue)
        .to(deadLetterExchange)
        .with("notification.booking.failed");
  }

  @Bean
  Binding bookingCancelledEventsBinding(
      Queue bookingCancelledNotificationsQueue, TopicExchange eventsExchange) {
    return BindingBuilder.bind(bookingCancelledNotificationsQueue)
        .to(eventsExchange)
        .with("booking.cancelled");
  }

  @Bean
  Binding bookingCancelledDeadLetterBinding(
      Queue bookingCancelledNotificationsDeadLetterQueue, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(bookingCancelledNotificationsDeadLetterQueue)
        .to(deadLetterExchange)
        .with("notification.booking.cancelled.failed");
  }

  @Bean
  Binding providerEventsBinding(Queue providerNotificationsQueue, TopicExchange eventsExchange) {
    return BindingBuilder.bind(providerNotificationsQueue)
        .to(eventsExchange)
        .with("profile.provider.#");
  }

  @Bean
  Binding providerDeadLetterBinding(
      Queue providerNotificationsDeadLetterQueue, TopicExchange deadLetterExchange) {
    return BindingBuilder.bind(providerNotificationsDeadLetterQueue)
        .to(deadLetterExchange)
        .with("notification.provider.failed");
  }

  // Listener-only converter. It must NOT be a MessageConverter bean: Spring Boot would then also
  // use it for every RabbitTemplate, which can double-encode String payloads.
  @Bean
  SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
      ConnectionFactory connectionFactory) {
    SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
    factory.setConnectionFactory(connectionFactory);
    factory.setMessageConverter(new Jackson2JsonMessageConverter());
    factory.setDefaultRequeueRejected(false);
    factory.setAdviceChain(retryAdvice());
    return factory;
  }

  @Bean
  RetryOperationsInterceptor retryAdvice() {
    return RetryInterceptorBuilder.stateless()
        .maxAttempts(3)
        .backOffOptions(500, 2.0, 5000)
        .recoverer(new RejectAndDontRequeueRecoverer())
        .build();
  }
}
