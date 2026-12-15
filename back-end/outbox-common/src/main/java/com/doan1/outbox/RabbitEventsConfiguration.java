package com.doan1.outbox;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RabbitEventsConfiguration {
    @Bean
    TopicExchange eventsExchange() {
        return new TopicExchange("doan1.events", true, false);
    }
}
