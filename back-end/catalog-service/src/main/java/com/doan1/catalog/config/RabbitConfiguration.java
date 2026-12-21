package com.doan1.catalog.config;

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
  static final String PROVIDER_SUSPENSION_QUEUE = "catalog.provider-suspension";
  static final String DEAD_LETTER_EXCHANGE = "doan1.events.dlx";
  static final String PROVIDER_SUSPENSION_FAILED_KEY = "catalog.provider-suspension.failed";

  @Bean
  TopicExchange catalogDeadLetterExchange() {
    return new TopicExchange(DEAD_LETTER_EXCHANGE, true, false);
  }

  @Bean
  Queue providerSuspensionQueue() {
    return QueueBuilder.durable(PROVIDER_SUSPENSION_QUEUE)
        .deadLetterExchange(DEAD_LETTER_EXCHANGE)
        .deadLetterRoutingKey(PROVIDER_SUSPENSION_FAILED_KEY)
        .build();
  }

  @Bean
  Queue providerSuspensionDeadLetterQueue() {
    return QueueBuilder.durable("catalog.provider-suspension.dlq").build();
  }

  @Bean
  Binding providerSuspensionBinding(Queue providerSuspensionQueue, TopicExchange eventsExchange) {
    return BindingBuilder.bind(providerSuspensionQueue)
        .to(eventsExchange)
        .with("profile.provider.suspension");
  }

  @Bean
  Binding providerSuspensionDeadLetterBinding(
      Queue providerSuspensionDeadLetterQueue, TopicExchange catalogDeadLetterExchange) {
    return BindingBuilder.bind(providerSuspensionDeadLetterQueue)
        .to(catalogDeadLetterExchange)
        .with(PROVIDER_SUSPENSION_FAILED_KEY);
  }

  // Listener-only converter, deliberately not a MessageConverter bean: the outbox RabbitTemplate
  // sends String payloads and must keep using its default converter.
  @Bean
  SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
      ConnectionFactory connectionFactory) {
    SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
    factory.setConnectionFactory(connectionFactory);
    factory.setMessageConverter(new Jackson2JsonMessageConverter());
    factory.setDefaultRequeueRejected(false);
    factory.setAdviceChain(catalogEventRetryAdvice());
    return factory;
  }

  @Bean
  RetryOperationsInterceptor catalogEventRetryAdvice() {
    return RetryInterceptorBuilder.stateless()
        .maxAttempts(3)
        .backOffOptions(500, 2.0, 5000)
        .recoverer(new RejectAndDontRequeueRecoverer())
        .build();
  }
}
